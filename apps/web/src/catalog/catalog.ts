import type { components, operations } from "@devquest/api-contracts";
import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { api, ApiError, unwrap } from "../api.ts";
import type { IconName } from "../ui/Icon.tsx";

export type PathSummary = components["schemas"]["PathSummary"];
export type EnrollmentState = components["schemas"]["EnrollmentState"];
export type Level = PathSummary["difficulty"];
export type PathFilters = NonNullable<operations["listPaths"]["parameters"]["query"]>;

export const CATALOG_KEY = "catalog";

export const LEVEL_NAMES: Record<Level, string> = {
  BEGINNER: "Iniciante",
  BASIC: "Básico",
  INTERMEDIATE: "Intermediário",
  ADVANCED: "Avançado",
};

/** As trilhas-piloto têm ícone próprio, achado pelo endereço; as outras usam o ícone geral. */
const PATH_ICONS: Partial<Record<string, IconName>> = {
  logica: "logic",
  git: "git",
  web: "web",
  sql: "sql",
  java: "java",
};

export function pathIcon(slug: string): IconName {
  return PATH_ICONS[slug] ?? "trail";
}

/** A cor de cada trilha-piloto. O Tailwind só gera as classes que aparecem inteiras no código. */
const PATH_COLORS: Partial<Record<string, string>> = {
  logica: "bg-trail-logic",
  git: "bg-trail-git",
  web: "bg-trail-web",
  sql: "bg-trail-sql",
  java: "bg-trail-java",
};

/** Fundo e texto da trilha: o texto é sempre escuro, porque as cores são claras nos dois temas. */
export function pathColor(slug: string): string {
  return `${PATH_COLORS[slug] ?? "bg-trail-other"} text-on-brand`;
}

export function useAreas() {
  return useQuery({
    queryKey: [CATALOG_KEY, "areas"],
    queryFn: ({ signal }) => unwrap(api.GET("/learning-areas", { signal })),
  });
}

export function usePaths(filters: PathFilters) {
  return useQuery({
    queryKey: [CATALOG_KEY, "paths", filters],
    queryFn: ({ signal }) => unwrap(api.GET("/learning-paths", { params: { query: filters }, signal })),
    placeholderData: keepPreviousData,
  });
}

export function usePath(slug: string) {
  return useQuery({
    queryKey: [CATALOG_KEY, "path", slug],
    queryFn: ({ signal }) => unwrap(api.GET("/learning-paths/{slug}", { params: { path: { slug } }, signal })),
  });
}

export function useJourneys() {
  return useQuery({
    queryKey: [CATALOG_KEY, "journeys"],
    queryFn: ({ signal }) => unwrap(api.GET("/journeys", { signal })),
  });
}

export function useJourney(slug: string) {
  return useQuery({
    queryKey: [CATALOG_KEY, "journey", slug],
    queryFn: ({ signal }) => unwrap(api.GET("/journeys/{slug}", { params: { path: { slug } }, signal })),
  });
}

export function isNotFound(error: Error | null): boolean {
  return error instanceof ApiError && error.code === "NOT_FOUND";
}

export function count(amount: number, one: string, many: string): string {
  return `${amount} ${amount === 1 ? one : many}`;
}

/** Sem nenhuma lição no ar, não há duração para mostrar. */
export function pathSize(path: PathSummary): string {
  if (path.lessonCount === 0) return "Lições em breve";
  return `${count(path.lessonCount, "lição", "lições")}, ${duration(path.estimatedMinutes)}`;
}

/** Quanto da trilha já foi. A dispensada também conta para terminar, mas não é a mesma coisa que concluir. */
export function pathProgress({ completedLessons, skippedLessons }: EnrollmentState, lessonCount: number): string {
  const done = `${completedLessons} de ${count(lessonCount, "lição concluída", "lições concluídas")}`;
  return skippedLessons > 0 ? `${done}, ${count(skippedLessons, "dispensada", "dispensadas")}` : done;
}

export function duration(minutes: number): string {
  if (minutes < 60) return `${minutes} min`;
  const rest = minutes % 60;
  return rest === 0 ? `${minutes / 60} h` : `${Math.floor(minutes / 60)} h ${rest} min`;
}
