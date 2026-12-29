import { useEffect } from "react";
import { Mascot } from "./Mascot.tsx";
import { useSession } from "./session/session.ts";
import { SystemStatus } from "./status/SystemStatus.tsx";
import { ButtonLink, TextLink } from "./ui/Button.tsx";
import { Icon, type IconName } from "./ui/Icon.tsx";
import { Logo } from "./ui/Logo.tsx";

const TRAILS: { icon: IconName; name: string }[] = [
  { icon: "logic", name: "Lógica de programação" },
  { icon: "git", name: "Git e GitHub" },
  { icon: "web", name: "Fundamentos da web" },
  { icon: "sql", name: "SQL e PostgreSQL" },
  { icon: "java", name: "Java e POO" },
];

export function HomePage() {
  const { data: session } = useSession();

  useEffect(() => {
    document.title = "DevQuest";
  }, []);

  return (
    <div className="min-h-dvh">
      <div className="bg-brand text-on-brand">
        <div className="mx-auto max-w-6xl px-6">
          <header className="py-6">
            <Logo />
          </header>
          <div className="grid items-center gap-10 pt-6 pb-14 md:grid-cols-2">
            <div className="space-y-6">
              <h1 className="text-4xl leading-tight font-extrabold tracking-tight text-balance sm:text-5xl lg:text-6xl">
                Programar se aprende fazendo. Bora?
              </h1>
              <p className="max-w-md text-lg font-medium">
                Aprenda programação e Engenharia de Software por trilhas curtas, ligadas ao que você vê na graduação.
              </p>
              <nav aria-label="Conta" className="flex flex-wrap gap-3">
                {session?.user ? (
                  <ButtonLink to="/inicio" variant="onBrand">
                    Continuar
                  </ButtonLink>
                ) : (
                  <>
                    <ButtonLink to="/cadastro" variant="onBrand">
                      Criar conta
                    </ButtonLink>
                    <ButtonLink to="/entrar" variant="onBrandOutline">
                      Entrar
                    </ButtonLink>
                  </>
                )}
              </nav>
            </div>
            <Mascot />
          </div>
        </div>
      </div>
      <main className="mx-auto grid max-w-6xl items-start gap-10 px-6 py-12 md:grid-cols-2">
        <section aria-labelledby="trails-title">
          <h2 id="trails-title" className="text-2xl font-extrabold tracking-tight">
            As cinco primeiras trilhas
          </h2>
          <p className="mt-1 text-muted">As lições ainda estão em construção.</p>
          <ul className="mt-5 space-y-4">
            {TRAILS.map(({ icon, name }) => (
              <li key={icon} className="flex items-center gap-3 text-lg font-bold">
                <Icon name={icon} className="size-8" />
                {name}
              </li>
            ))}
          </ul>
          <p className="mt-6">
            <TextLink to="/trilhas">Ver as trilhas</TextLink>
          </p>
        </section>
        <SystemStatus />
      </main>
    </div>
  );
}
