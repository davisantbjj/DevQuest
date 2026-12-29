import type { components } from "@devquest/api-contracts";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, ApiError, unwrap } from "../api.ts";
import { isNotFound } from "../catalog/catalog.ts";
import { useRefreshProgress } from "./study.ts";

type Schemas = components["schemas"];
export type AssessmentStart = Schemas["AssessmentStart"];
export type AssessmentAnswer = Schemas["AssessmentAnswer"];
export type AssessmentAcceptance = Schemas["AssessmentAcceptance"];
export type AssessmentState = Schemas["AssessmentState"];
export type AssessmentResult = Schemas["AssessmentResult"];
export type PathLevel = Schemas["PathLevel"];
export type PlacementTest = Schemas["PlacementTest"];
export type PlacementAnswer = Schemas["PlacementAnswer"];
export type PlacementResult = Schemas["PlacementResult"];

const ASSESSMENT_KEY = ["study", "assessment"];

/** O nivelamento mais recente, aberto ou terminado. null: ainda não fez nenhum. */
export function useAssessment() {
  return useQuery({
    queryKey: ASSESSMENT_KEY,
    queryFn: async ({ signal }): Promise<AssessmentState | null> => {
      try {
        return await unwrap(api.GET("/me/level-assessments/latest", { signal }));
      } catch (error) {
        if (error instanceof Error && isNotFound(error)) return null;
        throw error;
      }
    },
  });
}

/** Cada passo devolve a situação inteira, que entra no lugar da anterior. */
function useAssessmentStep<T>(send: (input: T) => Promise<AssessmentState>) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: send,
    onSuccess: async (state) => {
      // Uma busca que já estava no caminho traria a pergunta anterior de volta.
      await client.cancelQueries({ queryKey: ASSESSMENT_KEY });
      client.setQueryData<AssessmentState | null>(ASSESSMENT_KEY, state);
    },
    onError: async (error) => {
      // Outra aba ou aparelho seguiu adiante: a tela busca a situação atual.
      if (error instanceof ApiError && ["NOT_CURRENT_QUESTION", "ASSESSMENT_FINISHED"].includes(error.code)) {
        await client.invalidateQueries({ queryKey: ASSESSMENT_KEY });
      }
    },
  });
}

export function useStartAssessment() {
  return useAssessmentStep((body: AssessmentStart) => unwrap(api.POST("/me/level-assessments", { body })));
}

export function useAnswerAssessment(assessmentId: string) {
  const params = { path: { assessmentId } };
  return useAssessmentStep((body: AssessmentAnswer) =>
    unwrap(api.POST("/level-assessments/{assessmentId}/answers", { params, body })),
  );
}

export function useFinishAssessment(assessmentId: string) {
  const params = { path: { assessmentId } };
  return useAssessmentStep(() => unwrap(api.POST("/level-assessments/{assessmentId}/finish", { params })));
}

export function useAcceptAssessment(assessmentId: string) {
  const client = useQueryClient();
  const refresh = useRefreshProgress();
  return useMutation({
    mutationFn: (body: AssessmentAcceptance) =>
      unwrap(api.POST("/level-assessments/{assessmentId}/acceptance", { params: { path: { assessmentId } }, body })),
    onSuccess: () => Promise.all([refresh(), client.invalidateQueries({ queryKey: ASSESSMENT_KEY })]),
    onError: async (error) => {
      if (error instanceof ApiError && error.code === "ALREADY_ACCEPTED") {
        await client.invalidateQueries({ queryKey: ASSESSMENT_KEY });
      }
    },
  });
}

/** Abre o teste do módulo ou retoma o que estava aberto. Repetir o pedido não cria outro. */
export function usePlacementTest(moduleId: string) {
  return useQuery({
    queryKey: ["study", "placement", moduleId],
    queryFn: ({ signal }) =>
      unwrap(api.POST("/modules/{moduleId}/placement-tests", { params: { path: { moduleId } }, signal })),
    // Enquanto a pessoa responde, vale o que está na tela.
    staleTime: Infinity,
    gcTime: 0,
  });
}

export function useSubmitTest(testId: string) {
  const refresh = useRefreshProgress();
  return useMutation({
    mutationFn: (answers: PlacementAnswer[]) =>
      unwrap(api.POST("/placement-tests/{testId}/submission", { params: { path: { testId } }, body: { answers } })),
    // Sem esperar: o resultado aparece na hora.
    onSuccess: () => void refresh(),
  });
}
