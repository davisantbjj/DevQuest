import { type ReactNode, useEffect } from "react";
import { Link } from "react-router";

/** Moldura das páginas: marca no topo, ações à direita e um título, que também vai para a aba. */
export function Page({ title, actions, children }: { title: string; actions?: ReactNode; children: ReactNode }) {
  useEffect(() => {
    document.title = `${title} | DevQuest`;
  }, [title]);

  return (
    <div className="mx-auto min-h-dvh max-w-xl px-6 text-slate-900">
      <header className="flex min-h-16 flex-wrap items-center justify-between gap-x-4 gap-y-2 py-3">
        <Link
          to="/"
          className="rounded text-xl font-bold tracking-tight text-teal-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700"
        >
          DevQuest
        </Link>
        {actions}
      </header>
      <main className="space-y-6 py-8">
        <h1 className="text-3xl font-bold tracking-tight">{title}</h1>
        {children}
      </main>
    </div>
  );
}
