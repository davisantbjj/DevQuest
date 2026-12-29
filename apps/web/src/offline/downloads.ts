import { type QueryClient, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect } from "react";
import { ApiError } from "../api.ts";
import { SESSION_KEY, type Session, useSession } from "../session/session.ts";
import { lessonKey, type LessonSession, type OpenLesson } from "../study/study.ts";
import { sendPending } from "./pending.ts";
import { changeLesson, findLesson, removeLesson, savedLessons, saveLesson } from "./store.ts";
import { siteSaved } from "./worker.ts";

const DOWNLOADS_KEY = ["downloads"];
const RETRY_EVERY = 30_000;

const currentUser = (client: QueryClient) => client.getQueryData<Session>(SESSION_KEY)?.user ?? null;

export function useDownloads() {
  // Aberto sem internet, não dá para saber quem é: valem as lições que estão no aparelho.
  const userId = useSession().data?.user?.id;
  return useQuery({
    queryKey: [...DOWNLOADS_KEY, userId],
    queryFn: async () =>
      (await savedLessons())
        .filter((saved) => !userId || saved.userId === userId)
        .map(({ lessonId, session, pending }) => ({
          lessonId,
          title: session.title,
          pathTitle: session.pathTitle,
          pending: pending.length,
        }))
        .sort((a, b) => a.pathTitle.localeCompare(b.pathTitle, "pt-BR") || a.title.localeCompare(b.title, "pt-BR")),
  });
}

/** Guarda a lição aberta, com as imagens. */
async function download(client: QueryClient, session: LessonSession) {
  const user = currentUser(client);
  if (!user) return;
  const urls = session.content.flatMap((block) => (block.type === "IMAGE" && block.url ? [block.url] : []));
  const images = Object.fromEntries(await Promise.all(urls.map(async (url) => [url, await fetchImage(url)] as const)));
  // Quem saiu da conta enquanto baixava não deixa nada para trás.
  if (currentUser(client)?.id !== user.id) return;
  // A pessoa pode ter respondido algo nesse meio-tempo.
  const latest = client.getQueryData<OpenLesson>(lessonKey(session.lessonId));
  await saveLesson({
    lessonId: session.lessonId,
    userId: user.id,
    session: latest?.id === session.id ? official(latest) : session,
    images,
    pending: [],
  });
}

/** Só o que veio da API, sem o que a tela acrescenta. */
function official(lesson: OpenLesson): LessonSession {
  const session: Partial<OpenLesson> = { ...lesson };
  delete session.pending;
  delete session.offline;
  return session as LessonSession;
}

async function fetchImage(url: string): Promise<string> {
  let response: Response;
  try {
    response = await fetch(new Request(new URL(url, location.origin)));
  } catch {
    throw new ApiError("OFFLINE", "A conexão caiu enquanto a lição era baixada. Tente de novo.");
  }
  if (!response.ok) throw new ApiError("UNAVAILABLE", "Uma imagem da lição não pôde ser baixada. Tente de novo.");
  const file = await response.blob();
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result as string);
    reader.onerror = () => reject(reader.error ?? new Error("Imagem ilegível"));
    reader.readAsDataURL(file);
  });
}

export function useDownload(session: OpenLesson) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      await siteSaved();
      await download(client, official(session));
      // Pede ao navegador para não apagar as lições quando faltar espaço. Se ele negar, elas ficam mesmo assim.
      void navigator.storage?.persist?.().catch(() => false);
    },
    onSuccess: () => client.invalidateQueries({ queryKey: DOWNLOADS_KEY }),
  });
}

export function useRemoveDownload() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: removeLesson,
    onSuccess: () => client.invalidateQueries({ queryKey: DOWNLOADS_KEY }),
  });
}

/** Mantém a cópia baixada igual ao que a API acabou de mandar, inclusive quando a lição ganha outra versão. */
export function useKeepDownload(session: OpenLesson) {
  const client = useQueryClient();
  useEffect(() => {
    if (session.offline) return;
    const update = async () => {
      const saved = await findLesson(session.lessonId);
      if (!saved || saved.userId !== currentUser(client)?.id || saved.pending.length > 0) return;
      if (saved.session.id !== session.id) return download(client, official(session));
      await changeLesson(session.lessonId, (current) =>
        current.pending.length > 0 ? null : { ...current, session: official(session) },
      );
    };
    // Se falhar, a cópia anterior continua servindo.
    update().catch(() => undefined);
  }, [client, session]);
}

/** Envia as respostas guardadas quando a pessoa entra, quando a conexão volta e, por garantia, de tempos em tempos. */
export function useSendPending() {
  const client = useQueryClient();
  const userId = useSession().data?.user?.id;
  useEffect(() => {
    if (!userId) return;
    const send = async () => {
      if (!navigator.onLine) return;
      try {
        const corrected = await sendPending(userId);
        if (corrected.length === 0) return;
        for (const lessonId of corrected) void client.invalidateQueries({ queryKey: lessonKey(lessonId) });
        void client.invalidateQueries({ queryKey: DOWNLOADS_KEY });
      } catch (error) {
        // O login venceu: a tela pede para entrar de novo, e a fila continua guardada.
        if (error instanceof ApiError && error.code === "UNAUTHENTICATED") {
          void client.invalidateQueries({ queryKey: SESSION_KEY });
        }
      }
    };
    const start = () => void send();
    start();
    window.addEventListener("online", start);
    const timer = setInterval(start, RETRY_EVERY);
    return () => {
      window.removeEventListener("online", start);
      clearInterval(timer);
    };
  }, [client, userId]);
}

/** O texto do erro de baixar uma lição. */
export function downloadProblem(error: Error): string {
  return error instanceof ApiError
    ? error.message
    : "O navegador não conseguiu guardar a lição. Confira se há espaço livre no aparelho e tente de novo.";
}
