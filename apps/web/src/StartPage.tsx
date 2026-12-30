import type { ReactNode } from "react";
import { Link } from "react-router";
import { pathProgress, useJourneys } from "./catalog/catalog.ts";
import { PathTile } from "./catalog/PathCard.tsx";
import { Mascot } from "./Mascot.tsx";
import { InstallCard } from "./offline/InstallCard.tsx";
import { type Profile, useSession } from "./session/session.ts";
import { JourneyBar } from "./study/JourneyProgress.tsx";
import { NextLessonLink } from "./study/NextLessonLink.tsx";
import { StudyStats } from "./study/StudyStats.tsx";
import { Missions, ReviewCard } from "./study/TodayPlan.tsx";
import { type Dashboard, type Enrollment, type LessonNode, useDashboard } from "./study/study.ts";
import { ButtonLink, TextLink } from "./ui/Button.tsx";
import { CARD, CARD_LINK } from "./ui/Card.tsx";
import { Loaded } from "./ui/Loaded.tsx";
import { Page } from "./ui/Page.tsx";
import { ProgressBar } from "./ui/ProgressBar.tsx";

/** Início do aluno: um próximo passo só, o dia de hoje ao lado e o que está em andamento embaixo. */
export function StartPage() {
  const user = useSession().data?.user;
  const dashboard = useDashboard();
  if (!user) return null;
  return (
    <Page title={`Olá, ${user.name.split(" ")[0]}!`}>
      <Loaded query={dashboard}>
        {(today) => (
          <div className="rise grid items-start gap-6 xl:grid-cols-[minmax(0,1fr)_21rem] xl:grid-rows-[auto_1fr] xl:gap-8">
            <NextStep today={today} startingPoint={user.profile?.startingPoint ?? "CHOOSE_PATHS"} />
            <div className="grid min-w-0 items-start gap-6 md:grid-cols-2 xl:col-start-2 xl:grid-cols-1 xl:row-span-2 xl:row-start-1">
              <StudyStats stats={today.stats} />
              <ReviewCard due={today.reviewsDue} />
              <Missions missions={today.missions} />
            </div>
            <div className="min-w-0 space-y-6 lg:space-y-8">
              {today.enrollments.length > 0 && <MyPaths enrollments={today.enrollments} />}
              {today.journey && (
                <section aria-labelledby="journey-title" className={`space-y-4 p-5 sm:p-6 ${CARD}`}>
                  <h2 id="journey-title" className="text-xl font-bold break-words">
                    Sua jornada:{" "}
                    <TextLink to={`/jornadas/${today.journey.journey.slug}`}>{today.journey.journey.title}</TextLink>
                  </h2>
                  <JourneyBar journey={today.journey} />
                </section>
              )}
              <InstallCard />
            </div>
          </div>
        )}
      </Loaded>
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
        <p className="flex-1 text-lg break-words">
          <strong className="text-3xl leading-tight font-extrabold tracking-tight text-balance">
            {next.lesson.title}
          </strong>
          <span className="sr-only">,</span> <span className="block pt-1">em {next.pathTitle}</span>
        </p>
        <NextLessonLink lesson={next.lesson} pathSlug={next.pathSlug} variant="onBrand" />
      </StepCard>
    );
  }
  if (today.enrollments.length > 0) {
    return (
      <StepCard title="Você terminou o que começou!">
        <p className="flex-1 text-xl font-semibold text-balance">Que tal escolher a próxima trilha?</p>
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
        <p className="flex-1 text-xl font-semibold text-balance">
          Um teste curto mostra o que você já sabe e por onde começar.
        </p>
        <ButtonLink to="/nivelamento" variant="onBrand">
          Fazer o nivelamento
        </ButtonLink>
      </StepCard>
    );
  }
  if (startingPoint === "FROM_SCRATCH" && journey) {
    return (
      <StepCard title="Vamos começar do zero">
        <p className="flex-1 text-xl break-words">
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
      <p className="flex-1 text-xl font-semibold text-balance">
        Comece pela que mais interessa. Dá para fazer mais de uma.
      </p>
      <ButtonLink to="/trilhas" variant="onBrand">
        Escolher uma trilha
      </ButtonLink>
    </StepCard>
  );
}

/** O destaque da página. A Chavinha só aparece onde sobra largura para ela. */
function StepCard({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section
      aria-labelledby="next-title"
      className="relative overflow-hidden rounded-3xl bg-brand text-on-brand sm:min-h-64 sm:pr-56 xl:pr-72"
    >
      <Mascot decorative className="absolute right-4 -bottom-5 w-52 max-sm:hidden xl:right-8 xl:w-60" />
      <div className="flex h-full flex-col items-start gap-4 p-6 sm:p-8">
        <h2 id="next-title" className="text-lg font-bold">
          {title}
        </h2>
        {children}
      </div>
    </section>
  );
}

function MyPaths({ enrollments }: { enrollments: Enrollment[] }) {
  return (
    <section aria-labelledby="paths-title" className="space-y-4">
      <div className="flex flex-wrap items-baseline justify-between gap-x-4">
        <h2 id="paths-title" className="text-xl font-bold">
          Suas trilhas
        </h2>
        <TextLink to="/trilhas">Ver todas</TextLink>
      </div>
      <ul aria-labelledby="paths-title" className="grid gap-4 md:grid-cols-2">
        {enrollments.map(({ path }) => (
          <li key={path.id} className={`relative space-y-4 p-5 ${CARD_LINK}`}>
            <div className="flex items-center gap-4">
              <PathTile slug={path.slug} className="size-12 rounded-xl" />
              <h3 className="min-w-0 text-lg leading-snug font-bold break-words">
                <Link
                  to={`/trilhas/${path.slug}`}
                  className="after:absolute after:inset-0 after:rounded-2xl focus-visible:outline-none focus-visible:after:outline-2 focus-visible:after:outline-offset-2 focus-visible:after:outline-focus"
                >
                  {path.title}
                </Link>
              </h3>
            </div>
            {path.enrollment && (
              <>
                <div className="flex items-center gap-3">
                  <ProgressBar
                    label={`Progresso de ${path.title}`}
                    value={path.enrollment.progressPercent}
                    max={100}
                    text={`${path.enrollment.progressPercent}%`}
                  />
                  <span aria-hidden="true" className="text-sm font-bold tabular-nums">
                    {path.enrollment.progressPercent}%
                  </span>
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
