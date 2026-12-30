import type { components } from "@devquest/api-contracts";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, ApiError, unwrap } from "../api.ts";
import { isOffline, sendPending } from "../offline/pending.ts";
import { clearLessons } from "../offline/store.ts";

export type Me = components["schemas"]["Me"];
export type Profile = components["schemas"]["Profile"];
export type Role = Me["roles"][number];

/** expired: havia alguém conectado e a sessão acabou sem a pessoa pedir para sair. */
export type Session = { user: Me | null; expired: boolean };

export const SESSION_KEY = ["session"] as const;
export const ADMIN: readonly Role[] = ["ADMIN"];
export const STAFF: readonly Role[] = ["CONTENT_EDITOR", "CONTENT_REVIEWER", "ADMIN"];

/**
 * retryOnMount: false só lê o que já se sabe. É para a moldura das páginas, que também aparece em volta do erro da
 * própria sessão: consultar de novo ali apagaria o erro, tiraria a moldura da tela e recomeçaria sem parar.
 */
export function useSession({ retryOnMount = true }: { retryOnMount?: boolean } = {}) {
  const client = useQueryClient();
  return useQuery<Session>({
    queryKey: SESSION_KEY,
    retryOnMount,
    // O aparelho pode ter rede e a API não responder: nenhum evento avisa quando ela volta.
    refetchInterval: ({ state }) => (isOffline(state.error) ? 30_000 : false),
    queryFn: async ({ signal }) => {
      try {
        return { user: await unwrap(api.GET("/me", { signal })), expired: false };
      } catch (error) {
        if (!(error instanceof ApiError) || error.code !== "UNAUTHENTICATED") throw error;
        const before = client.getQueryData<Session>(SESSION_KEY);
        return { user: null, expired: before !== undefined && (before.user !== null || before.expired) };
      }
    },
  });
}

export function useLogin() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (body: components["schemas"]["LoginRequest"]) => unwrap(api.POST("/auth/login", { body })),
    onSuccess: async (user) => {
      await client.cancelQueries({ queryKey: SESSION_KEY });
      client.setQueryData<Session>(SESSION_KEY, { user, expired: false });
    },
  });
}

/** Atualiza na tela o que a API acabou de salvar, sem consultar /me de novo. */
export function useUpdateUser() {
  const client = useQueryClient();
  return (changes: Partial<Me>) =>
    client.setQueryData<Session>(SESSION_KEY, (session) =>
      session?.user ? { ...session, user: { ...session.user, ...changes } } : session,
    );
}

/** Para quando a API já encerrou a sessão. Nada do que a pessoa viu ou baixou fica no aparelho para quem usar depois. */
export function useForgetSession() {
  const client = useQueryClient();
  return async () => {
    await client.cancelQueries();
    client.removeQueries({ predicate: (query) => query.queryKey[0] !== SESSION_KEY[0] });
    client.setQueryData<Session>(SESSION_KEY, { user: null, expired: false });
    // Se o navegador não der acesso ao armazenamento, não há lição baixada.
    await clearLessons().catch(() => undefined);
  };
}

export function useLogout(path: "/auth/logout" | "/auth/logout-all" = "/auth/logout") {
  const client = useQueryClient();
  const forgetSession = useForgetSession();
  return useMutation({
    mutationFn: async () => {
      const user = client.getQueryData<Session>(SESSION_KEY)?.user;
      // Última chance: sair apaga as respostas que ainda não foram enviadas.
      if (user) await sendPending(user.id).catch(() => undefined);
      try {
        await unwrap(api.POST(path));
      } catch (error) {
        // Se a sessão já tinha vencido, a pessoa já está fora.
        if (!(error instanceof ApiError) || error.code !== "UNAUTHENTICATED") throw error;
      }
    },
    onSuccess: forgetSession,
  });
}
