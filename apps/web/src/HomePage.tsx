import { useEffect } from "react";
import { useSession } from "./session/session.ts";
import { SystemStatus } from "./status/SystemStatus.tsx";
import { ButtonLink } from "./ui/Button.tsx";

export function HomePage() {
  const { data: session } = useSession();

  useEffect(() => {
    document.title = "DevQuest";
  }, []);

  return (
    <main className="mx-auto flex min-h-dvh max-w-xl flex-col justify-center gap-8 px-6 py-12 text-slate-900">
      <header className="space-y-3">
        <h1 className="text-4xl font-bold tracking-tight text-teal-800">DevQuest</h1>
        <p className="text-lg text-slate-700">Aprenda programação e Engenharia de Software por trilhas curtas.</p>
      </header>
      <nav aria-label="Conta" className="flex flex-wrap gap-3">
        {session?.user ? (
          <ButtonLink to="/inicio">Continuar</ButtonLink>
        ) : (
          <>
            <ButtonLink to="/cadastro">Criar conta</ButtonLink>
            <ButtonLink to="/entrar" variant="secondary">
              Entrar
            </ButtonLink>
          </>
        )}
      </nav>
      <SystemStatus />
    </main>
  );
}
