import { type ReactNode, useEffect, useState } from "react";
import { Link, NavLink, useLocation } from "react-router";
import { type Me, STAFF, useLogout, useSession } from "../session/session.ts";
import { StatChips } from "../study/StatChips.tsx";
import { ButtonLink } from "../ui/Button.tsx";
import { Icon, type IconName } from "../ui/Icon.tsx";
import { Logo } from "../ui/Logo.tsx";
import { LogoutButton } from "../session/LogoutButton.tsx";

type Item = { to: string; label: string; icon: IconName; end?: boolean };

/** main fica sempre à vista no celular; more abre pelo botão "Mais". No computador, tudo fica no menu lateral. */
export type Menu = { label: string; main: Item[]; more: Item[] };

const STUDENT_MENU: Menu = {
  label: "Menu",
  main: [
    { to: "/inicio", label: "Início", icon: "home" },
    { to: "/trilhas", label: "Trilhas", icon: "trail" },
    { to: "/revisao", label: "Revisão", icon: "review" },
    { to: "/perfil", label: "Perfil", icon: "profile" },
  ],
  more: [
    { to: "/conquistas", label: "Conquistas", icon: "achievement" },
    { to: "/desempenho", label: "Desempenho", icon: "chart" },
    { to: "/historico", label: "Histórico", icon: "history" },
    { to: "/nivelamento", label: "Descobrir meu nível", icon: "level" },
    { to: "/baixadas", label: "Lições baixadas", icon: "download" },
  ],
};
const PANEL_ITEM: Item = { to: "/painel", label: "Abrir o painel", icon: "panel" };

const FOCUS = "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus";

/** Em volta das páginas de dentro. Quem ainda não entrou vê só a marca e a porta de entrada. */
export function Shell({ menu = STUDENT_MENU, children }: { menu?: Menu; children: ReactNode }) {
  const { data: session } = useSession({ retryOnMount: false });
  const user = session?.user;
  if (!user || user.pendingConsents.length > 0) {
    return (
      <PublicFrame
        actions={
          user ? (
            <LogoutButton />
          ) : (
            session && (
              <ButtonLink to="/entrar" variant="secondary">
                Entrar
              </ButtonLink>
            )
          )
        }
      >
        {children}
      </PublicFrame>
    );
  }
  return (
    <div className="lg:grid lg:grid-cols-[17rem_minmax(0,1fr)]">
      <SkipLink />
      <Sidebar menu={menu} user={user} />
      <div
        className={`relative mx-auto w-full px-5 ${menu === STUDENT_MENU ? "max-w-6xl" : "max-w-7xl"} pb-28 sm:px-8 lg:pb-16`}
      >
        <header className="flex min-h-16 items-center justify-between gap-4 py-2 lg:absolute lg:top-4 lg:right-8 lg:z-10">
          <HomeLink to="/inicio" compact={menu === STUDENT_MENU} className="lg:hidden" />
          {menu === STUDENT_MENU && <StatChips />}
        </header>
        <main id="conteudo" tabIndex={-1} className="pt-4 outline-none lg:pt-7">
          {children}
        </main>
      </div>
    </div>
  );
}

function PublicFrame({ actions, children }: { actions: ReactNode; children: ReactNode }) {
  return (
    <div className="mx-auto max-w-6xl px-5 pb-16 sm:px-8">
      <SkipLink />
      <header className="flex min-h-20 flex-wrap items-center justify-between gap-x-4 gap-y-2 py-3">
        <HomeLink to="/" />
        {actions}
      </header>
      <main id="conteudo" tabIndex={-1} className="pt-6 outline-none">
        {children}
      </main>
    </div>
  );
}

function HomeLink({ to, compact, className = "" }: { to: string; compact?: boolean; className?: string }) {
  return (
    <Link to={to} className={`rounded-lg ${FOCUS} ${className}`}>
      <Logo compact={compact} />
    </Link>
  );
}

/** O primeiro Tab da página pula o menu. */
function SkipLink() {
  return (
    <a
      href="#conteudo"
      className="sr-only rounded-lg bg-on-brand px-4 py-3 font-bold text-brand focus:not-sr-only focus:fixed focus:top-3 focus:left-3 focus:z-30"
    >
      Pular para o conteúdo
    </a>
  );
}

/** Uma lista só para os dois tamanhos: menu lateral no computador e barra embaixo no celular. */
function Sidebar({ menu, user }: { menu: Menu; user: Me }) {
  const { pathname } = useLocation();
  // Guardar onde o "Mais" foi aberto o fecha sozinho quando a página muda.
  const [openedAt, setOpenedAt] = useState<string | null>(null);
  const open = openedAt === pathname;
  const staff = menu === STUDENT_MENU && user.roles.some((role) => STAFF.includes(role));
  const more = staff ? [...menu.more, PANEL_ITEM] : menu.more;

  useEffect(() => {
    if (!open) return;
    const close = (event: KeyboardEvent) => {
      if (event.key !== "Escape") return;
      setOpenedAt(null);
      document.getElementById("menu-more-button")?.focus();
    };
    window.addEventListener("keydown", close);
    return () => window.removeEventListener("keydown", close);
  }, [open]);

  return (
    <nav
      aria-label={menu.label}
      className="z-20 bg-page max-lg:fixed max-lg:inset-x-0 max-lg:bottom-0 max-lg:border-t max-lg:border-line max-lg:pb-[env(safe-area-inset-bottom)] lg:sticky lg:top-0 lg:flex lg:h-dvh lg:flex-col lg:gap-1 lg:overflow-y-auto lg:border-r lg:border-line lg:px-4 lg:pb-5"
    >
      <HomeLink to="/inicio" className="mx-2 mt-6 mb-7 w-fit max-lg:hidden" />
      <div className="max-lg:mx-auto max-lg:flex max-lg:max-w-lg">
        <ul className="max-lg:grid max-lg:flex-1 max-lg:grid-cols-4 lg:space-y-1">
          {menu.main.map((item) => (
            <li key={item.to}>
              <NavLink to={item.to} end={item.end} className={MAIN_ITEM}>
                <Icon name={item.icon} />
                {item.label}
              </NavLink>
            </li>
          ))}
        </ul>
        <button
          id="menu-more-button"
          type="button"
          aria-expanded={open}
          aria-controls="menu-more"
          onClick={() => setOpenedAt(open ? null : pathname)}
          className={`${MAIN_ITEM} max-lg:w-1/5 lg:hidden aria-expanded:bg-surface`}
        >
          <Icon name="more" />
          Mais
        </button>
      </div>
      <div
        id="menu-more"
        className={`max-lg:absolute max-lg:inset-x-0 max-lg:bottom-full max-lg:max-h-[70dvh] max-lg:overflow-y-auto max-lg:rounded-t-2xl max-lg:border-t max-lg:border-line max-lg:bg-page max-lg:p-4 max-lg:shadow-[0_-12px_32px_rgb(0_0_0/0.18)] lg:mt-3 lg:flex lg:flex-1 lg:flex-col lg:border-t lg:border-line lg:pt-4 ${open ? "" : "max-lg:hidden"}`}
      >
        <ul className="space-y-1">
          {more.map((item) => (
            <li key={item.to}>
              <NavLink to={item.to} end={item.end} className={MORE_ITEM}>
                <Icon name={item.icon} />
                {item.label}
              </NavLink>
            </li>
          ))}
        </ul>
        <div className="mt-3 border-t border-line pt-3 lg:mt-auto">
          <Logout />
        </div>
      </div>
    </nav>
  );
}

const ITEM = `rounded-xl font-semibold text-muted transition-colors hover:bg-surface hover:text-ink aria-[current=page]:bg-brand aria-[current=page]:text-on-brand ${FOCUS}`;
const MORE_ITEM = `flex min-h-11 items-center gap-3 px-3 ${ITEM}`;
const MAIN_ITEM = `${ITEM} flex items-center max-lg:m-1 max-lg:min-h-14 max-lg:flex-col max-lg:justify-center max-lg:gap-0.5 max-lg:text-xs lg:min-h-12 lg:gap-3 lg:px-3`;

function Logout() {
  const { mutate, error, isPending } = useLogout();
  return (
    <>
      {error && (
        <p role="alert" className="px-3 pb-2 text-sm text-danger">
          Não deu para sair. Tente de novo.
        </p>
      )}
      <button
        type="button"
        aria-disabled={isPending}
        onClick={() => {
          if (!isPending) mutate();
        }}
        className={`w-full aria-disabled:opacity-70 ${MORE_ITEM}`}
      >
        <Icon name="logout" />
        Sair
      </button>
    </>
  );
}
