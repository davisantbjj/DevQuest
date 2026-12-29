import { api, ApiError, unwrap } from "../api.ts";
import type { AttemptRequest, LessonSession } from "../study/study.ts";
import { changeLesson, findLesson, removeLesson, type SavedLesson, savedLessons } from "./store.ts";

/** A API nunca vai aceitar estas respostas, então não adianta guardá-las. Qualquer outro erro mantém a fila. */
const REFUSED = new Set([
  "QUESTION_ALREADY_RESOLVED",
  "SESSION_COMPLETED",
  "ANSWER_SHAPE_INVALID",
  "VALIDATION_FAILED",
  "NOT_FOUND",
]);

export function isOffline(error: unknown): boolean {
  return error instanceof ApiError && error.code === "OFFLINE";
}

/** Guarda a resposta para enviar depois. Falso se a lição não foi baixada: aí não há onde guardar. */
export async function keepAnswer(session: LessonSession, attempt: AttemptRequest): Promise<boolean> {
  try {
    return await changeLesson(session.lessonId, (saved) =>
      saved.session.id === session.id ? { ...saved, pending: [...saved.pending, attempt] } : null,
    );
  } catch {
    return false;
  }
}

let sending: Promise<string[]> | null = null;

/** Envia o que ficou guardado e devolve as lições corrigidas. Para no primeiro erro de conexão ou de login. */
export function sendPending(userId: string): Promise<string[]> {
  sending ??= send(userId).finally(() => (sending = null));
  return sending;
}

async function send(userId: string): Promise<string[]> {
  const corrected: string[] = [];
  for (const saved of await savedLessons()) {
    // O login venceu e outra pessoa entrou neste aparelho.
    if (saved.userId !== userId) await removeLesson(saved.lessonId);
    else if (saved.pending.length > 0) {
      await sendLesson(saved);
      corrected.push(saved.lessonId);
    }
  }
  return corrected;
}

async function sendLesson({ lessonId, session, pending }: SavedLesson) {
  const params = { path: { sessionId: session.id } };
  for (const body of pending) {
    try {
      await unwrap(api.POST("/lesson-sessions/{sessionId}/attempts", { params, body }));
    } catch (error) {
      if (!(error instanceof ApiError && REFUSED.has(error.code))) throw error;
    }
  }
  // A fila só esvazia junto com o estado oficial. Se cair no meio, tudo é reenviado com os mesmos códigos, e a API
  // devolve as mesmas correções.
  try {
    const official = await unwrap(api.GET("/lesson-sessions/{sessionId}", { params }));
    const sent = new Set(pending.map((attempt) => attempt.clientAttemptId));
    await changeLesson(lessonId, (saved) =>
      saved.session.id === official.id
        ? { ...saved, session: official, pending: saved.pending.filter((left) => !sent.has(left.clientAttemptId)) }
        : null,
    );
  } catch (error) {
    if (!(error instanceof ApiError && error.code === "NOT_FOUND")) throw error;
    await removeLesson(lessonId);
  }
}

/** A lição guardada, com as imagens do aparelho. Sem internet pode não haver userId, porque não dá para saber quem é. */
export async function openSaved(lessonId: string, userId: string | undefined) {
  const saved = await findLesson(lessonId);
  if (!saved || (userId && saved.userId !== userId)) return null;
  const content = saved.session.content.map((block) =>
    block.type === "IMAGE" && block.url ? { ...block, url: saved.images[block.url] ?? block.url } : block,
  );
  return { ...saved.session, content, pending: saved.pending };
}
