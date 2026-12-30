import { useSearchParams } from "react-router";
import type { Role } from "../session/session.ts";
import { Button, TextLink } from "../ui/Button.tsx";
import { SelectField } from "../ui/fields.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { pageFrom, Pages } from "../ui/Pages.tsx";
import { PanelFrame } from "./PanelFrame.tsx";
import { type AuditEntry, roleList, useAuditLogs } from "./users.ts";

const DATE = new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeStyle: "short" });

const TARGET_NAMES: Record<string, string> = {
  USER: "Contas",
  AREA: "Áreas",
  LEARNING_PATH: "Trilhas",
  MODULE: "Módulos",
  UNIT: "Unidades",
  LESSON: "Lições",
  LESSON_VERSION: "Versões de lição",
  JOURNEY: "Jornadas",
  SKILL: "Habilidades",
};

const ACTION_NAMES: Record<string, string> = {
  USER_ROLES_CHANGED: "mudou os papéis de",
  USER_BLOCKED: "bloqueou a conta de",
  USER_UNBLOCKED: "desbloqueou a conta de",
  USER_DELETED: "excluiu a própria conta",
  AREA_CREATED: "criou a área",
  AREA_UPDATED: "mudou a área",
  PATH_CREATED: "criou a trilha",
  PATH_UPDATED: "mudou a trilha",
  PATH_STATUS_CHANGED: "mudou a situação da trilha",
  PATH_REORDERED: "mudou a ordem da trilha",
  MODULE_CREATED: "criou o módulo",
  MODULE_RENAMED: "renomeou o módulo",
  MODULE_DELETED: "apagou o módulo",
  UNIT_CREATED: "criou a unidade",
  UNIT_RENAMED: "renomeou a unidade",
  UNIT_DELETED: "apagou a unidade",
  LESSON_CREATED: "criou a lição",
  LESSON_DELETED: "apagou a lição",
  LESSON_ARCHIVED: "arquivou a lição",
  LESSON_IMAGE_ADDED: "pôs uma imagem em uma lição",
  LESSON_PREREQUISITES_CHANGED: "mudou os pré-requisitos da lição",
  LESSON_VERSION_CREATED: "criou uma versão da lição",
  LESSON_DRAFT_SAVED: "salvou o rascunho da lição",
  LESSON_SUBMITTED: "enviou para revisão a lição",
  LESSON_REVIEW_APPROVED: "aprovou a revisão da lição",
  LESSON_CHANGES_REQUESTED: "devolveu a lição",
  LESSON_PUBLISHED: "publicou a lição",
  JOURNEY_CREATED: "criou a jornada",
  JOURNEY_UPDATED: "mudou a jornada",
  SKILL_CREATED: "criou a habilidade",
  SKILL_UPDATED: "mudou a habilidade",
};

/** Os filtros ficam no endereço: a página de uma conta abre a auditoria já filtrada. */
export function AuditPage() {
  const [params, setParams] = useSearchParams();
  const actorId = params.get("autor");
  const targetId = params.get("conta");
  const type = params.get("tipo") ?? "";
  const page = pageFrom(params);
  const logs = useAuditLogs(
    { ...(actorId && { actorId }), ...(targetId && { targetId }), ...(type && { targetType: type }) },
    page,
  );
  return (
    <PanelFrame title="Auditoria">
      {actorId || targetId ? (
        <p>
          {actorId ? "Só o que uma pessoa fez." : "Só as mudanças em uma conta."}{" "}
          <TextLink to="/painel/auditoria">Ver tudo</TextLink>
        </p>
      ) : (
        <p>Quem mudou o quê no painel, do mais novo para o mais antigo.</p>
      )}
      {!targetId && (
        <form
          key={type}
          className="grid items-end gap-4 md:max-w-xl md:grid-cols-[1fr_auto]"
          onSubmit={(event) => {
            event.preventDefault();
            const chosen = String(new FormData(event.currentTarget).get("tipo"));
            setParams({ ...(actorId && { autor: actorId }), ...(chosen && { tipo: chosen }) });
          }}
        >
          <SelectField
            label="Mostrar"
            name="tipo"
            defaultValue={type}
            options={[
              { value: "", label: "Tudo" },
              ...Object.entries(TARGET_NAMES).map(([value, label]) => ({ value, label })),
            ]}
          />
          <Button type="submit">Filtrar</Button>
        </form>
      )}
      <Loaded query={logs}>
        {({ items, page: info }) => (
          <>
            {info.totalItems === 0 && <p>Nenhum registro.</p>}
            <ul aria-label="Registros" className="divide-y divide-line">
              {items.map((entry) => (
                <Entry key={entry.id} entry={entry} />
              ))}
            </ul>
            <Pages
              page={page}
              totalPages={info.totalPages}
              onChange={(target) => {
                const next = new URLSearchParams(params);
                next.set("pagina", String(target));
                setParams(next);
              }}
            />
          </>
        )}
      </Loaded>
    </PanelFrame>
  );
}

function Entry({ entry }: { entry: AuditEntry }) {
  const detail = details(entry);
  return (
    <li className="space-y-1 py-4 break-words">
      <p>
        <strong>{entry.actorName ?? "Sistema"}</strong> {ACTION_NAMES[entry.action] ?? entry.action}
        {entry.targetName && entry.action !== "USER_DELETED" && (
          <>
            {" "}
            <strong>{entry.targetName}</strong>
          </>
        )}
      </p>
      {detail && <p className="text-sm">{detail}</p>}
      <p className="text-sm text-muted">
        <time dateTime={entry.createdAt}>{DATE.format(new Date(entry.createdAt))}</time>
      </p>
    </li>
  );
}

function details({ action, metadata }: AuditEntry): string | null {
  if (action === "USER_ROLES_CHANGED") {
    return `De ${roleList(metadata.before as Role[])} para ${roleList(metadata.after as Role[])}`;
  }
  return typeof metadata.reason === "string" && metadata.reason ? `Motivo: ${metadata.reason}` : null;
}
