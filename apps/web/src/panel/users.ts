import type { components } from "@devquest/api-contracts";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, unwrap } from "../api.ts";
import type { Role } from "../session/session.ts";
import { PANEL_KEY } from "./panel.ts";

export type AdminUser = components["schemas"]["AdminUser"];
export type AuditEntry = components["schemas"]["AuditLog"];
export type AuditFilter = { actorId?: string; targetType?: string; targetId?: string };

export const ROLE_NAMES: Record<Role, string> = {
  STUDENT: "Aluno",
  CONTENT_EDITOR: "Editor",
  CONTENT_REVIEWER: "Revisor",
  ADMIN: "Administrador",
};

export const ACCOUNT_STATUS_NAMES: Record<AdminUser["status"], string> = {
  PENDING_VERIFICATION: "E-mail não confirmado",
  ACTIVE: "Ativa",
  BLOCKED: "Bloqueada",
  DELETED: "Excluída",
};

/** "Editor e Revisor", ou "Aluno" para quem não é da equipe. */
export function roleList(roles: readonly Role[]): string {
  const staff = roles.filter((role) => role !== "STUDENT").map((role) => ROLE_NAMES[role]);
  return staff.length === 0 ? ROLE_NAMES.STUDENT : new Intl.ListFormat("pt-BR").format(staff);
}

export function useUsers(q: string, page: number) {
  return useQuery({
    queryKey: [PANEL_KEY, "users", q, page],
    queryFn: ({ signal }) =>
      unwrap(api.GET("/admin/users", { params: { query: { ...(q && { q }), page: page - 1 } }, signal })),
    placeholderData: keepPreviousData,
  });
}

const userKey = (id: string) => [PANEL_KEY, "user", id] as const;

export function useUser(id: string) {
  return useQuery({
    queryKey: userKey(id),
    queryFn: ({ signal }) => unwrap(api.GET("/admin/users/{id}", { params: { path: { id } }, signal })),
  });
}

/** A resposta já é a conta como ficou. A lista e a auditoria são consultadas de novo. */
function useAfterChange(id: string) {
  const client = useQueryClient();
  return async (user: AdminUser) => {
    client.setQueryData(userKey(id), user);
    await Promise.all([
      client.invalidateQueries({ queryKey: [PANEL_KEY, "users"] }),
      client.invalidateQueries({ queryKey: [PANEL_KEY, "audit"] }),
    ]);
  };
}

export function useSetRoles(id: string) {
  const onSuccess = useAfterChange(id);
  return useMutation({
    mutationFn: (roles: Role[]) =>
      unwrap(api.PUT("/admin/users/{id}/roles", { params: { path: { id } }, body: { roles } })),
    onSuccess,
  });
}

export function useSetBlocked(id: string) {
  const onSuccess = useAfterChange(id);
  return useMutation({
    mutationFn: (body: components["schemas"]["BlockRequest"]) =>
      unwrap(api.PUT("/admin/users/{id}/block", { params: { path: { id } }, body })),
    onSuccess,
  });
}

export function useAuditLogs(filter: AuditFilter, page: number) {
  return useQuery({
    queryKey: [PANEL_KEY, "audit", filter, page],
    queryFn: ({ signal }) =>
      unwrap(api.GET("/admin/audit-logs", { params: { query: { ...filter, page: page - 1 } }, signal })),
    placeholderData: keepPreviousData,
  });
}
