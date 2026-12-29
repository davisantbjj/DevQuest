import type { components } from "@devquest/api-contracts";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, unwrap } from "../api.ts";
import { PANEL_KEY, useRefreshCatalog } from "./panel.ts";

type Schemas = components["schemas"];
export type AdminVersion = Schemas["AdminVersion"];
export type VersionInput = Schemas["VersionInput"];
export type Asset = Schemas["Asset"];
type ReviewInput = Schemas["ReviewInput"];

const versionKey = (id: string) => [PANEL_KEY, "version", id] as const;

export function useVersion(id: string) {
  return useQuery({
    queryKey: versionKey(id),
    queryFn: ({ signal }) => unwrap(api.GET("/admin/lesson-versions/{id}", { params: { path: { id } }, signal })),
  });
}

export function useReviewQueue() {
  return useQuery({
    queryKey: [PANEL_KEY, "review-queue"],
    queryFn: ({ signal }) => unwrap(api.GET("/admin/review-queue", { signal })),
  });
}

/** Uma ação que devolve a versão: a resposta já vai para a tela, e o resto do painel é consultado de novo. */
export function useVersionAction<T>(action: (input: T) => Promise<AdminVersion>) {
  const client = useQueryClient();
  const refresh = useRefreshCatalog();
  return useMutation({
    mutationFn: action,
    onSuccess: (version) => {
      client.setQueryData(versionKey(version.id), version);
      void refresh();
    },
  });
}

const params = (id: string) => ({ params: { path: { id } } });

export const saveVersion = (id: string, body: VersionInput) =>
  unwrap(api.PUT("/admin/lesson-versions/{id}", { ...params(id), body }));

export const submitVersion = (id: string) => unwrap(api.POST("/admin/lesson-versions/{id}/submission", params(id)));

export const reviewVersion = (id: string, body: ReviewInput) =>
  unwrap(api.POST("/admin/lesson-versions/{id}/reviews", { ...params(id), body }));

export const publishVersion = (id: string) => unwrap(api.POST("/admin/lesson-versions/{id}/publication", params(id)));

export const createVersion = (lessonId: string) => unwrap(api.POST("/admin/lessons/{id}/versions", params(lessonId)));

export function useLessonChange<T>(change: (input: T) => Promise<unknown>) {
  const refresh = useRefreshCatalog();
  return useMutation({ mutationFn: change, onSuccess: refresh });
}

export const archiveLesson = (id: string) => unwrap(api.POST("/admin/lessons/{id}/archive", params(id)));

export const setPrerequisites = (id: string, prerequisiteLessonIds: string[]) =>
  unwrap(api.PUT("/admin/lessons/{id}/prerequisites", { ...params(id), body: { prerequisiteLessonIds } }));

export function useUploadImage(lessonId: string) {
  return useMutation({
    mutationFn: (image: { file: File; altText: string; credit: string }) => {
      const form = new FormData();
      form.set("file", image.file);
      form.set("altText", image.altText);
      form.set("credit", image.credit);
      return unwrap(
        api.POST("/admin/lessons/{id}/assets", {
          ...params(lessonId),
          // O tipo gerado não conhece File; quem vai no pedido é o formulário.
          body: { file: image.file.name, altText: image.altText, credit: image.credit },
          bodySerializer: () => form,
        }),
      );
    },
  });
}
