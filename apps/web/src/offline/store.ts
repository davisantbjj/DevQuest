import { type DBSchema, type IDBPDatabase, openDB } from "idb";
import type { AttemptRequest, LessonSession } from "../study/study.ts";

/**
 * O que fica guardado neste aparelho: só as lições que a pessoa mandou baixar, sem gabarito nem explicação, e as
 * respostas dela que ainda não foram enviadas. Sair da conta apaga tudo.
 */
export type SavedLesson = {
  lessonId: string;
  userId: string;
  session: LessonSession;
  /** Cada imagem da lição, pelo endereço dela, como data URL. */
  images: Record<string, string>;
  /** As respostas que esperam a conexão, na ordem em que foram dadas. */
  pending: AttemptRequest[];
};

interface Schema extends DBSchema {
  lessons: { key: string; value: SavedLesson };
}

let database: Promise<IDBPDatabase<Schema>> | undefined;

async function open(): Promise<IDBPDatabase<Schema>> {
  database ??= openDB<Schema>("devquest", 1, {
    upgrade: (created) => void created.createObjectStore("lessons", { keyPath: "lessonId" }),
    // O navegador fechou o banco por conta própria: o próximo uso abre de novo.
    terminated: () => (database = undefined),
  });
  try {
    return await database;
  } catch (error) {
    database = undefined;
    throw error;
  }
}

/** Tira a solução e a explicação das questões já respondidas: elas só existem com internet. */
function withoutAnswerKey(session: LessonSession): LessonSession {
  return {
    ...session,
    questions: session.questions.map((question) =>
      question.lastAttempt
        ? {
            ...question,
            lastAttempt: {
              ...question.lastAttempt,
              result: { ...question.lastAttempt.result, explanation: null, solution: null },
            },
          }
        : question,
    ),
  };
}

export async function saveLesson(lesson: SavedLesson) {
  await (await open()).put("lessons", { ...lesson, session: withoutAnswerKey(lesson.session) });
}

export async function savedLessons(): Promise<SavedLesson[]> {
  return (await open()).getAll("lessons");
}

/** Sem acesso ao armazenamento, como em uma janela anônima, é o mesmo que não ter baixado. */
export async function findLesson(lessonId: string): Promise<SavedLesson | undefined> {
  try {
    return await (await open()).get("lessons", lessonId);
  } catch {
    return undefined;
  }
}

/** Muda uma lição guardada, sem que outra aba se misture. Diz se mudou; uma lição já apagada não volta. */
export async function changeLesson(
  lessonId: string,
  change: (lesson: SavedLesson) => SavedLesson | null,
): Promise<boolean> {
  const transaction = (await open()).transaction("lessons", "readwrite");
  const lesson = await transaction.store.get(lessonId);
  const changed = lesson && change(lesson);
  if (changed) await transaction.store.put({ ...changed, session: withoutAnswerKey(changed.session) });
  await transaction.done;
  return Boolean(changed);
}

export async function removeLesson(lessonId: string) {
  await (await open()).delete("lessons", lessonId);
}

export async function clearLessons() {
  await (await open()).clear("lessons");
}
