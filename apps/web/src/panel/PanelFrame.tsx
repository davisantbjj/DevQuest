import type { ReactNode } from "react";
import { NavLink } from "react-router";
import { LogoutButton } from "../session/LogoutButton.tsx";
import { TextLink } from "../ui/Button.tsx";
import { Page } from "../ui/Page.tsx";
import { usePermissions, VERSION_STATUS_NAMES, type VersionStatus } from "./panel.ts";

const MENU = [
  { to: "/painel", label: "Trilhas", end: true },
  { to: "/painel/revisao", label: "Revisão" },
  { to: "/painel/areas", label: "Áreas" },
  { to: "/painel/habilidades", label: "Habilidades" },
  { to: "/painel/jornadas", label: "Jornadas" },
];

const ADMIN_MENU = [
  { to: "/painel/usuarios", label: "Usuários" },
  { to: "/painel/auditoria", label: "Auditoria" },
];

export function PanelFrame({ title, children }: { title: string; children: ReactNode }) {
  const { canManageUsers } = usePermissions();
  const menu: { to: string; label: string; end?: boolean }[] = canManageUsers ? [...MENU, ...ADMIN_MENU] : MENU;
  return (
    <Page title={title} wide actions={<LogoutButton />}>
      <nav aria-label="Painel" className="flex flex-wrap items-center gap-2 border-b border-line pb-4">
        {menu.map((item) => (
          <NavLink
            key={item.to}
            to={item.to}
            end={item.end}
            className="inline-flex min-h-11 items-center rounded-lg px-4 font-semibold hover:bg-surface focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus aria-[current=page]:bg-surface aria-[current=page]:underline aria-[current=page]:underline-offset-4"
          >
            {item.label}
          </NavLink>
        ))}
        <span className="px-4">
          <TextLink to="/inicio">Voltar ao início</TextLink>
        </span>
      </nav>
      {children}
    </Page>
  );
}

export function StatusBadge({ status }: { status: VersionStatus }) {
  const tone = status === "PUBLISHED" ? "border-success bg-success-soft text-success" : "border-line text-muted";
  return (
    <span className={`inline-block rounded border px-2 py-0.5 text-sm font-semibold ${tone}`}>
      {VERSION_STATUS_NAMES[status]}
    </span>
  );
}

type ItemRowProps = { to: string; title: string; status?: VersionStatus; detail: string };

/** Uma linha das listas do painel: o título abre o item. */
export function ItemRow({ to, title, status, detail }: ItemRowProps) {
  return (
    <li className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1 py-4">
      <span className="min-w-0 break-words">
        <TextLink to={to}>{title}</TextLink>
        <span className="block text-sm text-muted">{detail}</span>
      </span>
      {status && <StatusBadge status={status} />}
    </li>
  );
}
