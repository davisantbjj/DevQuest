import type { ReactNode } from "react";
import { Link } from "react-router";
import type { Menu } from "../shell/Shell.tsx";
import { CARD } from "../ui/Card.tsx";
import { Icon } from "../ui/Icon.tsx";
import { Page } from "../ui/Page.tsx";
import { usePermissions, VERSION_STATUS_NAMES, type VersionStatus } from "./panel.ts";

const BACK = { to: "/inicio", label: "Voltar ao início", icon: "back" } as const;
const JOURNEYS = { to: "/painel/jornadas", label: "Jornadas", icon: "journey" } as const;
const MENU: Menu = {
  label: "Painel",
  main: [
    { to: "/painel", label: "Trilhas", icon: "trail", end: true },
    { to: "/painel/revisao", label: "Revisão", icon: "review" },
    { to: "/painel/areas", label: "Áreas", icon: "area" },
    { to: "/painel/habilidades", label: "Habilidades", icon: "skill" },
  ],
  more: [JOURNEYS, BACK],
};
const ADMIN_MENU: Menu = {
  ...MENU,
  more: [
    JOURNEYS,
    { to: "/painel/usuarios", label: "Usuários", icon: "users" },
    { to: "/painel/auditoria", label: "Auditoria", icon: "audit" },
    BACK,
  ],
};

type PanelFrameProps = {
  title: string;
  back?: { to: string; label: string };
  lead?: ReactNode;
  actions?: ReactNode;
  children: ReactNode;
};

export function PanelFrame(props: PanelFrameProps) {
  const { canManageUsers } = usePermissions();
  return <Page {...props} menu={canManageUsers ? ADMIN_MENU : MENU} />;
}

/** A lista de uma página do painel, em um cartão só. */
export function ItemList({ children, label }: { children: ReactNode; label?: string }) {
  return (
    <ul aria-label={label} className={`divide-y divide-line overflow-hidden ${CARD}`}>
      {children}
    </ul>
  );
}

export function StatusBadge({ status }: { status: VersionStatus }) {
  const tone = status === "PUBLISHED" ? "border-success bg-success-soft text-success" : "border-line text-muted";
  return (
    <span className={`inline-block rounded-full border px-3 py-0.5 text-sm font-semibold ${tone}`}>
      {VERSION_STATUS_NAMES[status]}
    </span>
  );
}

type ItemRowProps = { to: string; title: string; status?: VersionStatus; detail: string; leading?: ReactNode };

/** Uma linha das listas do painel: clicar em qualquer ponto dela abre o item. */
export function ItemRow({ to, title, status, detail, leading }: ItemRowProps) {
  return (
    <li className="relative flex items-center gap-4 px-4 py-4 hover:bg-surface sm:px-6">
      {leading}
      <span className="flex min-w-0 flex-1 flex-wrap items-center justify-between gap-x-4 gap-y-1.5">
        <span className="min-w-0 break-words">
          <Link
            to={to}
            className="font-bold after:absolute after:inset-0 focus-visible:outline-none focus-visible:after:outline-2 focus-visible:after:-outline-offset-2 focus-visible:after:outline-focus"
          >
            {title}
          </Link>
          <span className="block text-sm text-muted">{detail}</span>
        </span>
        {status && <StatusBadge status={status} />}
      </span>
      <Icon name="next" className="size-5 text-muted" />
    </li>
  );
}
