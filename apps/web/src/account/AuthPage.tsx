import { type ReactNode, useEffect } from "react";
import { Link } from "react-router";
import { Mascot } from "../Mascot.tsx";
import { CARD } from "../ui/Card.tsx";
import { Logo } from "../ui/Logo.tsx";

type AuthPageProps = { title: string; actions?: ReactNode; children: ReactNode };

/** Entrar, criar conta e o que vem antes da primeira lição. No computador, a Chavinha faz companhia ao formulário. */
export function AuthPage({ title, actions, children }: AuthPageProps) {
  useEffect(() => {
    document.title = `${title} | DevQuest`;
  }, [title]);

  return (
    <div className="min-h-dvh lg:grid lg:grid-cols-[minmax(0,5fr)_minmax(0,7fr)]">
      <aside className="bg-brand text-on-brand max-lg:hidden">
        <div className="sticky top-0 flex h-dvh flex-col justify-center gap-8 p-12">
          <Mascot decorative className="mx-auto w-full max-w-sm" />
          <p className="text-center text-3xl leading-tight font-extrabold tracking-tight text-balance">
            Um pouco por dia. Uma lição de cada vez.
          </p>
        </div>
      </aside>
      <div className="mx-auto flex w-full max-w-xl flex-col px-5 pb-12 sm:px-8">
        <header className="flex min-h-20 flex-wrap items-center justify-between gap-x-4 gap-y-2 py-3">
          <Link
            to="/"
            className="rounded-lg focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
          >
            <Logo />
          </Link>
          {actions}
        </header>
        <main className={`my-auto space-y-6 p-6 sm:p-8 [&_button[type=submit]]:w-full ${CARD}`}>
          <h1 className="text-3xl font-extrabold tracking-tight text-balance">{title}</h1>
          {children}
        </main>
      </div>
    </div>
  );
}
