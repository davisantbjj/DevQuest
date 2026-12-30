import type { components } from "@devquest/api-contracts";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, unwrap } from "../api.ts";
import { CATALOG_KEY } from "../catalog/catalog.ts";
import { useSession } from "../session/session.ts";

type Schemas = components["schemas"];
export type AdminArea = Schemas["AdminArea"];
export type AdminJourney = Schemas["AdminJourney"];
export type AdminPath = Schemas["AdminPath"];
export type AdminLesson = Schemas["AdminLesson"];
export type Skill = Schemas["Skill"];
export type Status = AdminPath["status"];
export type VersionStatus = Schemas["VersionSummary"]["status"];

export const PANEL_KEY = "panel";
export const pathKey = (id: string) => [PANEL_KEY, "path", id] as const;

export const STATUS_NAMES: Record<Status, string> = {
  DRAFT: "Rascunho",
  PUBLISHED: "Publicada",
  ARCHIVED: "Arquivada",
};
export const STATUS_OPTIONS = Object.entries(STATUS_NAMES).map(([value, label]) => ({ value, label }));

export const VERSION_STATUS_NAMES: Record<VersionStatus, string> = {
  ...STATUS_NAMES,
  TECHNICAL_REVIEW: "Em revisão técnica",
  PEDAGOGICAL_REVIEW: "Em revisão pedagógica",
  APPROVED: "Aprovada",
};

/** É só conforto: quem barra a mudança de verdade é a API. */
export function usePermissions() {
  const roles = useSession().data?.user?.roles ?? [];
  const isAdmin = roles.includes("ADMIN");
  return {
    canEdit: isAdmin || roles.includes("CONTENT_EDITOR"),
    canReview: isAdmin || roles.includes("CONTENT_REVIEWER"),
    canPublish: isAdmin,
    canManageUsers: isAdmin,
  };
}

export function useAdminAreas() {
  return useQuery({
    queryKey: [PANEL_KEY, "areas"],
    queryFn: ({ signal }) => unwrap(api.GET("/admin/areas", { signal })),
  });
}

export function useSkills() {
  return useQuery({
    queryKey: [PANEL_KEY, "skills"],
    queryFn: ({ signal }) => unwrap(api.GET("/admin/skills", { signal })),
  });
}

export function useAdminJourneys() {
  return useQuery({
    queryKey: [PANEL_KEY, "journeys"],
    queryFn: ({ signal }) => unwrap(api.GET("/admin/journeys", { signal })),
  });
}

export function useAdminPaths() {
  return useQuery({
    queryKey: [PANEL_KEY, "paths"],
    queryFn: ({ signal }) => unwrap(api.GET("/admin/learning-paths", { signal })),
  });
}

export function useAdminPath(id: string) {
  return useQuery({
    queryKey: pathKey(id),
    queryFn: ({ signal }) => unwrap(api.GET("/admin/learning-paths/{id}", { params: { path: { id } }, signal })),
  });
}

/** Depois de uma mudança, o painel e o catálogo público são consultados de novo. */
export function useRefreshCatalog() {
  const client = useQueryClient();
  return () =>
    Promise.all([
      client.invalidateQueries({ queryKey: [PANEL_KEY] }),
      client.invalidateQueries({ queryKey: [CATALOG_KEY] }),
    ]);
}

export function useSaveArea(id: string | undefined) {
  const refresh = useRefreshCatalog();
  return useMutation({
    mutationFn: (body: Schemas["AreaInput"]) =>
      unwrap(
        id ? api.PUT("/admin/areas/{id}", { params: { path: { id } }, body }) : api.POST("/admin/areas", { body }),
      ),
    onSuccess: refresh,
  });
}

export function useSaveSkill(id: string | undefined) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (body: Schemas["SkillInput"]) =>
      unwrap(
        id ? api.PUT("/admin/skills/{id}", { params: { path: { id } }, body }) : api.POST("/admin/skills", { body }),
      ),
    onSuccess: () => client.invalidateQueries({ queryKey: [PANEL_KEY, "skills"] }),
  });
}

export function useSaveJourney(id: string | undefined) {
  const refresh = useRefreshCatalog();
  return useMutation({
    mutationFn: (body: Schemas["JourneyInput"]) =>
      unwrap(
        id
          ? api.PUT("/admin/journeys/{id}", { params: { path: { id } }, body })
          : api.POST("/admin/journeys", { body }),
      ),
    onSuccess: refresh,
  });
}

export function useSavePath(id: string | undefined) {
  const refresh = useRefreshCatalog();
  return useMutation({
    mutationFn: (body: Schemas["PathInput"]) =>
      unwrap(
        id
          ? api.PUT("/admin/learning-paths/{id}", { params: { path: { id } }, body })
          : api.POST("/admin/learning-paths", { body }),
      ),
    onSuccess: refresh,
  });
}

export function useSetPathStatus(id: string) {
  const refresh = useRefreshCatalog();
  return useMutation({
    mutationFn: (status: Status) =>
      unwrap(api.PUT("/admin/learning-paths/{id}/status", { params: { path: { id } }, body: { status } })),
    onSuccess: refresh,
  });
}
