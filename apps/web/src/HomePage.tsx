import { useEffect } from "react";
import { Link } from "react-router";
import { PathTile } from "./catalog/PathCard.tsx";
import { Mascot } from "./Mascot.tsx";
import { useSession } from "./session/session.ts";
import { SystemStatus } from "./status/SystemStatus.tsx";
import { ButtonLink, TextLink } from "./ui/Button.tsx";
import { CARD } from "./ui/Card.tsx";
import { Icon, type IconName } from "./ui/Icon.tsx";
import { Logo } from "./ui/Logo.tsx";

const TRAILS = [
  { slug: "logica", name: "Lógica de programação", about: "Variáveis, decisões e repetições: a base de tudo." },
  { slug: "git", name: "Git e GitHub", about: "Guardar versões do código e trabalhar em equipe." },
  { slug: "web", name: "Fundamentos da web", about: "O que acontece entre o clique e a página." },
  { slug: "sql", name: "SQL e PostgreSQL", about: "Perguntar aos dados e receber a resposta certa." },
  { slug: "java", name: "Java e POO", about: "Classes, objetos e código que cresce sem quebrar." },
];

const STEPS: { icon: IconName; title: string; text: string }[] = [
  { icon: "lesson", title: "Leia um pouco", text: "Cada lição explica uma ideia só, com exemplo de código." },
  { icon: "correct", title: "Responda na hora", text: "A correção sai no mesmo instante e diz o porquê." },
  { icon: "review", title: "Reveja o que errou", text: "A questão volta nos dias seguintes, até você fixar." },
];

export function HomePage() {
  const { data: session } = useSession();

  useEffect(() => {
    document.title = "DevQuest";
  }, []);

  return (
    <div className="min-h-dvh">
      <div className="overflow-hidden bg-brand text-on-brand">
        <div className="mx-auto max-w-6xl px-5 sm:px-8">
          <header className="py-6">
            <Logo />
          </header>
          <div className="grid items-center gap-10 pt-6 pb-16 md:grid-cols-2 lg:pt-10 lg:pb-24">
            <div className="space-y-6">
              <h1 className="text-4xl leading-[1.05] font-extrabold tracking-tight text-balance sm:text-5xl lg:text-6xl xl:text-7xl">
                Programar se aprende fazendo. Bora?
              </h1>
              <p className="max-w-md text-lg font-medium lg:text-xl">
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
            <Mascot className="mx-auto w-full max-w-sm lg:max-w-lg" />
          </div>
        </div>
      </div>
      <main className="mx-auto max-w-6xl space-y-16 px-5 py-14 sm:px-8 lg:space-y-24 lg:py-20">
        <section aria-labelledby="how-title" className="grid items-center gap-10 lg:grid-cols-2 lg:gap-16">
          <div className="space-y-8">
            <h2 id="how-title" className="text-3xl font-extrabold tracking-tight text-balance lg:text-4xl">
              Uma lição cabe no intervalo da aula
            </h2>
            <ul className="space-y-6">
              {STEPS.map(({ icon, title, text }) => (
                <li key={icon} className="flex gap-4">
                  <span className="inline-flex size-12 shrink-0 items-center justify-center rounded-xl bg-brand text-on-brand">
                    <Icon name={icon} />
                  </span>
                  <div>
                    <h3 className="text-lg font-bold">{title}</h3>
                    <p className="text-muted">{text}</p>
                  </div>
                </li>
              ))}
            </ul>
          </div>
          <SampleQuestion />
        </section>
        <section aria-labelledby="trails-title" className="space-y-6">
          <div>
            <h2 id="trails-title" className="text-3xl font-extrabold tracking-tight text-balance lg:text-4xl">
              As cinco primeiras trilhas
            </h2>
            <p className="mt-2 text-lg text-muted">
              As lições ainda estão em construção. <TextLink to="/trilhas">Ver as trilhas</TextLink>
            </p>
          </div>
          <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-6">
            {TRAILS.map(({ slug, name, about }, index) => (
              <li key={slug} className={`space-y-4 p-6 ${index < 2 ? "lg:col-span-3" : "lg:col-span-2"} ${CARD}`}>
                <PathTile slug={slug} />
                <div className="space-y-1">
                  <h3 className="text-xl font-bold">{name}</h3>
                  <p className="text-muted">{about}</p>
                </div>
              </li>
            ))}
          </ul>
        </section>
        <SystemStatus />
      </main>
      <footer className="border-t border-line">
        <nav aria-label="Rodapé" className="mx-auto flex max-w-6xl flex-wrap gap-x-6 gap-y-2 px-5 py-6 text-sm sm:px-8">
          <FooterLink to="/termos">Termos de uso</FooterLink>
          <FooterLink to="/privacidade">Política de privacidade</FooterLink>
        </nav>
      </footer>
    </div>
  );
}

function FooterLink({ to, children }: { to: string; children: string }) {
  return (
    <Link
      to={to}
      className="inline-flex min-h-11 items-center rounded font-semibold text-muted underline-offset-4 hover:text-ink hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
    >
      {children}
    </Link>
  );
}

/** Uma amostra de questão respondida. É só um desenho: o leitor de tela recebe a descrição. */
function SampleQuestion() {
  return (
    <div role="img" aria-label="Exemplo de questão respondida e corrigida na hora">
      <div aria-hidden="true" className={`space-y-4 p-6 sm:p-8 lg:rotate-1 ${CARD}`}>
        <p className="font-bold">O que este código mostra?</p>
        <pre className="overflow-hidden rounded-xl bg-code p-5 font-mono text-[0.95rem] leading-relaxed text-on-code">
          {"int idade = 20;\nidade = idade + 1;\nSystem.out.println(idade);"}
        </pre>
        <div className="grid grid-cols-3 gap-3 text-center font-mono font-semibold">
          <span className="rounded-xl border-2 border-line py-3">20</span>
          <span className="rounded-xl border-2 border-success bg-success-soft py-3">21</span>
          <span className="rounded-xl border-2 border-line py-3">201</span>
        </div>
        <p className="flex items-center gap-3 rounded-xl bg-success-soft p-4 font-bold">
          <Icon name="correct" className="size-7 text-success" />
          Isso aí, você acertou!
        </p>
      </div>
    </div>
  );
}
