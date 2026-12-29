import type { components } from "@devquest/api-contracts";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, ApiError, unwrap } from "../api.ts";

export type Me = components["schemas"]["Me"];
export type Role = Me["roles"][number];

/** expired: havia alguém conectado e a sessão acabou sem a pessoa pedir para sair. */
export type Session = { user: Me | null; expired: boolean };

export const SESSION_KEY = ["session"] as const;
export const STAFF: readonly Role[] = ["CONTENT_EDITOR", "CONTENT_REVIEWER", "ADMIN"];

export function useSession() {
  const client = useQueryClient();
  return useQuery({
    queryKey: SESSION_KEY,
    queryFn: async ({ signal }): Promise<Session> => {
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

export function useLogout() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      try {
        await unwrap(api.POST("/auth/logout"));
      } catch (error) {
        // Se a sessão já tinha vencido, a pessoa já está fora.
        if (!(error instanceof ApiError) || error.code !== "UNAUTHENTICATED") throw error;
      }
    },
    onSuccess: async () => {
      await client.cancelQueries();
      // Nada do que a pessoa viu fica na memória para quem usar o aparelho depois.
      client.removeQueries({ predicate: (query) => query.queryKey[0] !== SESSION_KEY[0] });
      client.setQueryData<Session>(SESSION_KEY, { user: null, expired: false });
    },
  });
}
