import { type ReactNode, useEffect } from "react";
import { Link } from "react-router";
import { Logo } from "./Logo.tsx";

type PageProps = {
  title: string;
  actions?: ReactNode;
  /** Para telas com tabelas ou várias colunas. */
  wide?: boolean;
  children: ReactNode;
};

/** Moldura das páginas: marca no topo, ações à direita e um título, que também vai para a aba. */
export function Page({ title, actions, wide = false, children }: PageProps) {
  useEffect(() => {
    document.title = `${title} | DevQuest`;
  }, [title]);

  return (
    <div className={`mx-auto min-h-dvh px-6 ${wide ? "max-w-6xl" : "max-w-xl"}`}>
      <header className="flex min-h-16 flex-wrap items-center justify-between gap-x-4 gap-y-2 py-3">
        <Link
          to="/"
          className="rounded focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
        >
          <Logo />
        </Link>
        {actions}
      </header>
      <main className="space-y-6 py-8">
        <h1 className="text-3xl font-extrabold tracking-tight text-balance">{title}</h1>
        {children}
      </main>
    </div>
  );
}
