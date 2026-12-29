import type { components } from "@devquest/api-contracts";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, ApiError, unwrap } from "../api.ts";
import { CATALOG_KEY } from "../catalog/catalog.ts";
import { useSession } from "../session/session.ts";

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

const STUDY_KEY = "study";

export function useEnrollments() {
  return useQuery({
    queryKey: [STUDY_KEY, "enrollments"],
    queryFn: ({ signal }) => unwrap(api.GET("/me/enrollments", { signal })),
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

/** page começa em 1. */
export function useHistory(page: number) {
  return useQuery({
    queryKey: [STUDY_KEY, "history", page],
    queryFn: ({ signal }) => unwrap(api.GET("/me/history", { params: { query: { page: page - 1 } }, signal })),
    placeholderData: keepPreviousData,
  });
}

/** O estado das lições aparece no catálogo e no estudo; depois de uma mudança, os dois buscam de novo. */
function useRefreshProgress() {
  const client = useQueryClient();
  return () =>
    Promise.all([
      client.invalidateQueries({ queryKey: [CATALOG_KEY] }),
      client.invalidateQueries({ queryKey: [STUDY_KEY, "enrollments"] }),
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

const lessonKey = (lessonId: string) => [STUDY_KEY, "lesson", lessonId];

/** Abre a lição ou retoma a que estava aberta. Repetir o pedido não cria outra passagem. */
export function useLesson(lessonId: string) {
  return useQuery({
    queryKey: lessonKey(lessonId),
    queryFn: ({ signal }) => unwrap(api.POST("/lessons/{lessonId}/sessions", { params: { path: { lessonId } }, signal })),
    // Enquanto a pessoa responde, o que vale é o que está na tela. Ao voltar à lição, busca de novo.
    staleTime: Infinity,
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
    mutationFn: (body: AttemptRequest) =>
      unwrap(api.POST("/lesson-sessions/{sessionId}/attempts", { params: { path: { sessionId: session.id } }, body })),
    onSuccess: (result, { questionId, answer }) =>
      client.setQueryData<LessonSession>(
        key,
        (current) =>
          current && {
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
          },
      ),
    onError: async (error) => {
      // Outra aba ou aparelho já resolveu a questão: a tela busca a situação atual.
      if (error instanceof ApiError && error.code === "QUESTION_ALREADY_RESOLVED") {
        await client.invalidateQueries({ queryKey: key });
      }
    },
  });
}
