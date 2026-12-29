import type { ReactNode } from "react";
import { pathProgress, useJourneys } from "./catalog/catalog.ts";
import { InstallCard } from "./offline/InstallCard.tsx";
import { LogoutButton } from "./session/LogoutButton.tsx";
import { type Profile, STAFF, useSession } from "./session/session.ts";
import { JourneyBar } from "./study/JourneyProgress.tsx";
import { NextLessonLink } from "./study/NextLessonLink.tsx";
import { StudyStats } from "./study/StudyStats.tsx";
import { Missions, ReviewCard } from "./study/TodayPlan.tsx";
import { type Dashboard, type Enrollment, type LessonNode, useDashboard } from "./study/study.ts";
import { XpTotal } from "./study/XpTotal.tsx";
import { ButtonLink, TextLink } from "./ui/Button.tsx";
import { Loaded } from "./ui/Loaded.tsx";
import { LogoMark } from "./ui/Logo.tsx";
import { Page } from "./ui/Page.tsx";
import { ProgressBar } from "./ui/ProgressBar.tsx";

/** Início do aluno: um próximo passo só, o dia de hoje e o que está em andamento. */
export function StartPage() {
  const user = useSession().data?.user;
  const dashboard = useDashboard();
  if (!user) return null;
  return (
    <Page
      title={`Olá, ${user.name.split(" ")[0]}!`}
      actions={
        <div className="flex items-center gap-3">
          <XpTotal />
          <LogoutButton />
        </div>
      }
    >
      <Loaded query={dashboard}>
        {(today) => (
          <>
            <NextStep today={today} startingPoint={user.profile?.startingPoint ?? "CHOOSE_PATHS"} />
            <StudyStats stats={today.stats} />
            <ReviewCard due={today.reviewsDue} />
            <Missions missions={today.missions} />
            {today.journey && (
              <section aria-labelledby="journey-title" className="space-y-4">
                <h2 id="journey-title" className="text-xl font-bold break-words">
                  Sua jornada: <TextLink to={`/jornadas/${today.journey.journey.slug}`}>{today.journey.journey.title}</TextLink>
                </h2>
                <JourneyBar journey={today.journey} />
              </section>
            )}
            {today.enrollments.length > 0 && <MyPaths enrollments={today.enrollments} />}
          </>
        )}
      </Loaded>
      <InstallCard />
      <nav aria-label="Mais">
        <ul className="space-y-4">
          <li>
            <TextLink to="/trilhas">Ver as trilhas</TextLink>
          </li>
          <li>
            <TextLink to="/baixadas">Ver lições baixadas</TextLink>
          </li>
          <li>
            <TextLink to="/desempenho">Ver meu desempenho</TextLink>
          </li>
          <li>
            <TextLink to="/nivelamento">Descobrir meu nível</TextLink>
          </li>
          <li>
            <TextLink to="/conquistas">Ver minhas conquistas</TextLink>
          </li>
          <li>
            <TextLink to="/historico">Ver meu histórico</TextLink>
          </li>
          <li>
            <TextLink to="/perfil">Ver ou mudar meu perfil</TextLink>
          </li>
          {user.roles.some((role) => STAFF.includes(role)) && (
            <li>
              <TextLink to="/painel">Abrir o painel</TextLink>
            </li>
          )}
        </ul>
      </nav>
    </Page>
  );
}

type Step = { lesson: LessonNode; pathTitle: string; pathSlug: string };

/** Primeiro a jornada; sem ela, a trilha começada por último que tem uma lição para abrir. */
function nextStep({ journey, enrollments }: Dashboard): Step | null {
  if (journey?.currentPath && journey.nextLesson) {
    return { lesson: journey.nextLesson, pathTitle: journey.currentPath.title, pathSlug: journey.currentPath.slug };
  }
  const pending = enrollments.flatMap(({ path, nextLesson }) =>
    nextLesson ? [{ lesson: nextLesson, pathTitle: path.title, pathSlug: path.slug }] : [],
  );
  return pending.find(({ lesson }) => lesson.state !== "LOCKED") ?? pending[0] ?? null;
}

function NextStep({ today, startingPoint }: { today: Dashboard; startingPoint: Profile["startingPoint"] }) {
  const next = nextStep(today);
  if (next) {
    return (
      <StepCard title="Seu próximo passo">
        <p className="break-words">
          <strong>{next.lesson.title}</strong>, em {next.pathTitle}
        </p>
        <NextLessonLink lesson={next.lesson} pathSlug={next.pathSlug} variant="onBrand" />
      </StepCard>
    );
  }
  if (today.enrollments.length > 0) {
    return (
      <StepCard title="Você terminou o que começou!">
        <p>Que tal escolher a próxima trilha?</p>
        <ButtonLink to="/trilhas" variant="onBrand">
          Escolher uma trilha
        </ButtonLink>
      </StepCard>
    );
  }
  return <FirstStep startingPoint={startingPoint} />;
}

/** Para quem ainda não começou nada, conforme o que escolheu na configuração inicial. */
function FirstStep({ startingPoint }: { startingPoint: Profile["startingPoint"] }) {
  const journey = useJourneys().data?.[0];
  if (startingPoint === "LEVEL_ASSESSMENT") {
    return (
      <StepCard title="Descubra seu nível">
        <p>Um teste curto mostra o que você já sabe e por onde começar.</p>
        <ButtonLink to="/nivelamento" variant="onBrand">
          Fazer o nivelamento
        </ButtonLink>
      </StepCard>
    );
  }
  if (startingPoint === "FROM_SCRATCH" && journey) {
    return (
      <StepCard title="Vamos começar do zero">
        <p className="break-words">
          A jornada <strong>{journey.title}</strong> já traz as trilhas na ordem certa.
        </p>
        <ButtonLink to={`/jornadas/${journey.slug}`} variant="onBrand">
          Ver a jornada
        </ButtonLink>
      </StepCard>
    );
  }
  return (
    <StepCard title="Escolha sua primeira trilha">
      <p>Comece pela que mais interessa. Dá para fazer mais de uma.</p>
      <ButtonLink to="/trilhas" variant="onBrand">
        Escolher uma trilha
      </ButtonLink>
    </StepCard>
  );
}

function StepCard({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section aria-labelledby="next-title" className="space-y-4 rounded-lg bg-brand p-6 text-on-brand">
      <div className="flex items-center gap-4">
        <LogoMark className="size-14" />
        <h2 id="next-title" className="min-w-0 text-xl font-extrabold tracking-tight">
          {title}
        </h2>
      </div>
      {children}
    </section>
  );
}

function MyPaths({ enrollments }: { enrollments: Enrollment[] }) {
  return (
    <section aria-labelledby="paths-title" className="space-y-4">
      <h2 id="paths-title" className="text-xl font-bold">
        Suas trilhas
      </h2>
      <ul aria-labelledby="paths-title" className="space-y-3">
        {enrollments.map(({ path }) => (
          <li key={path.id} className="space-y-3 rounded-lg border border-line p-4">
            <h3 className="font-bold break-words">
              <TextLink to={`/trilhas/${path.slug}`}>{path.title}</TextLink>
            </h3>
            {path.enrollment && (
              <>
                <div className="flex">
                  <ProgressBar
                    label={`Progresso de ${path.title}`}
                    value={path.enrollment.progressPercent}
                    max={100}
                    text={`${path.enrollment.progressPercent}%`}
                  />
                </div>
                <p className="text-sm text-muted">{pathProgress(path.enrollment, path.lessonCount)}</p>
              </>
            )}
          </li>
        ))}
      </ul>
    </section>
  );
}
