import type { components } from "@devquest/api-contracts";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, ApiError, unwrap } from "../api.ts";
import { CATALOG_KEY } from "../catalog/catalog.ts";
import { isOffline, keepAnswer, openSaved, sendPending } from "../offline/pending.ts";
import { findLesson } from "../offline/store.ts";
import { type Session, SESSION_KEY, useSession } from "../session/session.ts";

type Schemas = components["schemas"];
export type LessonNode = Schemas["LessonNode"];
export type LessonSession = Schemas["LessonSession"];
export type StudentQuestion = Schemas["StudentQuestion"];
export type AttemptRequest = Schemas["AttemptRequest"];
export type AttemptResult = Schemas["AttemptResult"];
export type MyJourney = Schemas["MyJourney"];
export type CompletionResult = Schemas["CompletionResult"];
export type Stats = Schemas["Stats"];
export type Achievement = Schemas["Achievement"];
export type Dashboard = Schemas["Dashboard"];
export type Enrollment = Schemas["Enrollment"];
export type SkillProgress = Schemas["SkillProgress"];
export type Mission = Schemas["Mission"];
export type ReviewQueue = Schemas["ReviewQueue"];
export type ReviewAttemptRequest = Schemas["ReviewAttemptRequest"];
export type ReviewResult = Schemas["ReviewResult"];

const STUDY_KEY = "study";

const DASHBOARD_KEY = [STUDY_KEY, "dashboard"];

/** Tudo o que o início mostra. */
export function useDashboard() {
  return useQuery({
    queryKey: DASHBOARD_KEY,
    queryFn: ({ signal }) => unwrap(api.GET("/me/dashboard", { signal })),
  });
}

export function useSkills() {
  return useQuery({
    queryKey: [STUDY_KEY, "skills"],
    queryFn: ({ signal }) => unwrap(api.GET("/me/skills", { signal })),
  });
}

/** null: não segue nenhuma jornada. Só pergunta à API se houver alguém conectado. */
export function useMyJourney() {
  const signedIn = Boolean(useSession().data?.user);
  return useQuery({
    queryKey: [STUDY_KEY, "journey"],
    enabled: signedIn,
    queryFn: async ({ signal }): Promise<MyJourney | null> => {
      try {
        return await unwrap(api.GET("/me/journey", { signal }));
      } catch (error) {
        if (error instanceof ApiError && error.code === "NO_ACTIVE_JOURNEY") return null;
        throw error;
      }
    },
  });
}

const STATS_KEY = [STUDY_KEY, "stats"];

/** Só pergunta à API se houver alguém conectado. */
export function useStats() {
  const signedIn = Boolean(useSession().data?.user);
  return useQuery({
    queryKey: STATS_KEY,
    enabled: signedIn,
    queryFn: ({ signal }) => unwrap(api.GET("/me/gamification", { signal })),
  });
}

export function useAchievements() {
  return useQuery({
    queryKey: [STUDY_KEY, "achievements"],
    queryFn: ({ signal }) => unwrap(api.GET("/me/achievements", { signal })),
  });
}

/** Uma rodada de revisão. Enquanto a pessoa responde, a lista fica parada; buscar de novo começa outra rodada. */
export function useReviewRound() {
  return useQuery({
    queryKey: [STUDY_KEY, "review-round"],
    queryFn: ({ signal }) => unwrap(api.GET("/me/reviews", { signal })),
    staleTime: Infinity,
    gcTime: 0,
  });
}

export function useAnswerReview() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (body: ReviewAttemptRequest) => unwrap(api.POST("/me/reviews/attempts", { body })),
    onSuccess: () => {
      for (const queryKey of [STATS_KEY, DASHBOARD_KEY, [STUDY_KEY, "achievements"]]) {
        void client.invalidateQueries({ queryKey });
      }
    },
  });
}

/** page começa em 1. */
export function useHistory(page: number) {
  return useQuery({
    queryKey: [STUDY_KEY, "history", page],
    queryFn: ({ signal }) => unwrap(api.GET("/me/history", { params: { query: { page: page - 1 } }, signal })),
    placeholderData: keepPreviousData,
  });
}

/** O estado das lições aparece no catálogo e no estudo; depois de uma mudança, os dois buscam de novo. */
export function useRefreshProgress() {
  const client = useQueryClient();
  return () =>
    Promise.all([
      client.invalidateQueries({ queryKey: [CATALOG_KEY] }),
      client.invalidateQueries({ queryKey: DASHBOARD_KEY }),
      client.invalidateQueries({ queryKey: [STUDY_KEY, "journey"] }),
    ]);
}

export function useEnroll() {
  const refresh = useRefreshProgress();
  return useMutation({
    mutationFn: (pathId: string) => unwrap(api.PUT("/me/enrollments/{pathId}", { params: { path: { pathId } } })),
    onSuccess: refresh,
  });
}

export function useChooseJourney() {
  const refresh = useRefreshProgress();
  return useMutation({
    mutationFn: (journeyId: string) => unwrap(api.PUT("/me/journey", { body: { journeyId } })),
    onSuccess: refresh,
  });
}

export function useLeaveJourney() {
  const refresh = useRefreshProgress();
  return useMutation({ mutationFn: () => unwrap(api.DELETE("/me/journey")), onSuccess: refresh });
}

/**
 * A lição na tela. pending: respostas guardadas no aparelho, à espera da conexão. offline: veio do aparelho ou tem
 * respostas pendentes, então vale buscar de novo assim que der.
 */
export type OpenLesson = LessonSession & { pending: AttemptRequest[]; offline: boolean };

export const lessonKey = (lessonId: string) => [STUDY_KEY, "lesson", lessonId];

/** Abre a lição ou retoma a que estava aberta. Repetir o pedido não cria outra passagem. */
export function useLesson(lessonId: string) {
  const client = useQueryClient();
  return useQuery({
    queryKey: lessonKey(lessonId),
    queryFn: async ({ signal }): Promise<OpenLesson> => {
      const user = client.getQueryData<Session>(SESSION_KEY)?.user;
      // Antes de tudo, as respostas guardadas: a lição já chega com elas corrigidas.
      if (user) await sendPending(user.id).catch(() => undefined);
      try {
        const params = { path: { lessonId } };
        const session = await unwrap(api.POST("/lessons/{lessonId}/sessions", { params, signal }));
        const saved = await findLesson(lessonId);
        const pending = saved?.session.id === session.id ? saved.pending : [];
        return { ...session, pending, offline: pending.length > 0 };
      } catch (error) {
        const saved = isOffline(error) ? await openSaved(lessonId, user?.id) : null;
        if (!saved) throw error;
        return { ...saved, offline: true };
      }
    },
    // Enquanto a pessoa responde, o que vale é o que está na tela. Ao voltar à lição, busca de novo.
    staleTime: ({ state }) => (state.data?.offline ? 0 : Infinity),
    gcTime: 0,
  });
}

/** Repetir o pedido, ou concluir o que outro aparelho já concluiu, devolve o mesmo resultado e não paga de novo. */
export function useComplete(session: LessonSession) {
  const client = useQueryClient();
  const refresh = useRefreshProgress();
  return useMutation({
    mutationFn: () =>
      unwrap(api.POST("/lesson-sessions/{sessionId}/completion", { params: { path: { sessionId: session.id } } })),
    onSuccess: ({ stats }) => {
      client.setQueryData<Stats>(STATS_KEY, stats);
      // Marca como terminada, também na cópia baixada (useKeepDownload). offline: false evita buscar de novo, o que
      // abriria outra passagem.
      client.setQueryData<OpenLesson>(
        lessonKey(session.lessonId),
        (current) => current && { ...current, offline: false, completedAt: new Date().toISOString() },
      );
      // Sem esperar: o resultado aparece na hora.
      void client.invalidateQueries({ queryKey: [STUDY_KEY, "history"] });
      void client.invalidateQueries({ queryKey: [STUDY_KEY, "achievements"] });
      void refresh();
    },
  });
}

export function useAnswer(session: LessonSession) {
  const client = useQueryClient();
  const key = lessonKey(session.lessonId);
  return useMutation({
    /** null: sem conexão, a resposta de uma lição baixada ficou guardada para depois. */
    mutationFn: async (body: AttemptRequest): Promise<AttemptResult | null> => {
      try {
        const params = { path: { sessionId: session.id } };
        return await unwrap(api.POST("/lesson-sessions/{sessionId}/attempts", { params, body }));
      } catch (error) {
        if (isOffline(error) && (await keepAnswer(session, body))) return null;
        throw error;
      }
    },
    onSuccess: (result, body) => {
      const { questionId, answer } = body;
      client.setQueryData<OpenLesson>(key, (current) => {
        if (!current) return current;
        if (!result) return { ...current, offline: true, pending: [...current.pending, body] };
        return {
          ...current,
          questions: current.questions.map((question) =>
            question.id === questionId
              ? {
                  ...question,
                  resolved: result.correct,
                  attempts: result.attemptNumber,
                  lastAttempt: { answer, result },
                }
              : question,
          ),
        };
      });
    },
    onError: async (error) => {
      // Outra aba ou aparelho já resolveu a questão: a tela busca a situação atual.
      if (error instanceof ApiError && error.code === "QUESTION_ALREADY_RESOLVED") {
        await client.invalidateQueries({ queryKey: key });
      }
    },
  });
}
