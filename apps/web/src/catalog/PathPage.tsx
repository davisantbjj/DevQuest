import type { components } from "@devquest/api-contracts";
import { useLocation, useNavigate, useParams } from "react-router";
import { NotFoundPage } from "../NotFoundPage.tsx";
import type { LoginState } from "../session/RequireSession.tsx";
import { useSession } from "../session/session.ts";
import { useEnroll } from "../study/study.ts";
import { Button, ButtonLink, TextLink } from "../ui/Button.tsx";
import { Icon } from "../ui/Icon.tsx";
import { CARD } from "../ui/Card.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Page } from "../ui/Page.tsx";
import { Notice } from "../ui/Notice.tsx";
import { ProgressBar } from "../ui/ProgressBar.tsx";
import {
  count,
  duration,
  isNotFound,
  LEVEL_NAMES,
  pathColor,
  pathIcon,
  pathProgress,
  type PathSummary,
  pathSize,
  usePath,
} from "./catalog.ts";
import { LessonRow } from "./LessonRow.tsx";

type Schemas = components["schemas"];

/** O mapa da trilha. O visitante vê o que vai estudar; quem começou, onde está. */
export function PathPage() {
  const { slug = "" } = useParams();
  const query = usePath(slug);
  if (isNotFound(query.error)) return <NotFoundPage />;
  return (
    <Page
      title={query.data?.path.title ?? "Trilha"}
      back={{ to: "/trilhas", label: "Todas as trilhas" }}
      header={query.data && <PathHeader path={query.data.path} />}
    >
      <Loaded query={query}>
        {({ path, prerequisites, modules }) => {
          const lessons = modules.flatMap((module) => module.units.flatMap((unit) => unit.lessons));
          const pending = lessons.filter(isPending);
          const current = pending.find((lesson) => lesson.state !== "LOCKED");
          return (
            <div className="grid items-start gap-6 xl:grid-cols-[minmax(0,1fr)_21rem] xl:gap-8">
              <aside aria-label="Sobre a trilha" className="space-y-5 xl:sticky xl:top-6 xl:order-2">
                {path.enrollment ? (
                  <PathProgress path={path} enrollment={path.enrollment} />
                ) : (
                  lessons.length > 0 && <StartPath path={path} firstLesson={current?.id} />
                )}
                <Prerequisites paths={prerequisites} />
              </aside>
              <section aria-labelledby="lessons-title" className="min-w-0 space-y-5">
                <h2 id="lessons-title" className="text-xl font-bold">
                  {path.enrollment ? "Suas lições" : "O que você vai estudar"}
                </h2>
                {modules.length === 0 && <p>Os módulos desta trilha ainda estão sendo preparados.</p>}
                <ol className="space-y-6">
                  {modules.map((module, index) => (
                    <li key={module.id} className={`space-y-5 p-5 sm:p-6 ${CARD}`}>
                      <div className="flex flex-wrap items-start justify-between gap-x-6 gap-y-2">
                        <h3 className="min-w-0 text-lg font-bold break-words">
                          {index + 1}. {module.title}
                        </h3>
                        {path.enrollment && module.units.some((unit) => unit.lessons.some(isPending)) && (
                          <p className="text-sm text-muted">
                            Já sabe?{" "}
                            <TextLink
                              to={`/modulos/${module.id}/teste`}
                              aria-label={`Fazer o teste do módulo ${module.title}`}
                            >
                              Faça o teste e pule
                            </TextLink>
                          </p>
                        )}
                      </div>
                      <ul className="space-y-5">
                        {module.units.map((unit) => (
                          <li key={unit.id} aria-label={unit.title} className="space-y-3 break-words">
                            <span className={`block ${unit.lessons.length > 0 ? "font-semibold text-muted" : ""}`}>
                              {unit.title}
                            </span>
                            <Lessons unit={unit} enrolled={path.enrollment !== null} current={current?.id} />
                          </li>
                        ))}
                      </ul>
                    </li>
                  ))}
                </ol>
              </section>
            </div>
          );
        }}
      </Loaded>
    </Page>
  );
}

function PathHeader({ path }: { path: PathSummary }) {
  return (
    <div className={`relative overflow-hidden rounded-3xl p-6 sm:p-8 lg:p-10 ${pathColor(path.slug)}`}>
      <Icon name={pathIcon(path.slug)} className="absolute -top-10 -right-8 size-72 opacity-10 max-sm:hidden" />
      <div className="relative flex flex-wrap items-center gap-x-6 gap-y-4">
        <Icon name={pathIcon(path.slug)} className="size-16 lg:size-20" />
        <div className="min-w-0 space-y-1.5">
          <h1 className="text-3xl font-extrabold tracking-tight text-balance break-words lg:text-4xl">{path.title}</h1>
          <p className="font-semibold">
            {LEVEL_NAMES[path.difficulty]} · {pathSize(path)}
          </p>
        </div>
      </div>
      {path.description && (
        <p className="relative mt-5 max-w-2xl text-lg break-words whitespace-pre-line">{path.description}</p>
      )}
    </div>
  );
}

const isPending = ({ state }: Schemas["LessonNode"]) => state !== "COMPLETED" && state !== "SKIPPED";

type LessonsProps = { unit: Schemas["UnitNode"]; enrolled: boolean; current: string | undefined };

function Lessons({ unit, enrolled, current }: LessonsProps) {
  if (unit.lessons.length === 0) return null;
  if (enrolled) {
    return (
      <ul>
        {unit.lessons.map((lesson, index) => (
          <li key={lesson.id} className="relative pb-3 last:pb-0">
            {index < unit.lessons.length - 1 && (
              <span aria-hidden="true" className="absolute top-8 bottom-0 left-[1.3125rem] w-1 rounded-full bg-line" />
            )}
            <LessonRow lesson={lesson} current={lesson.id === current} />
          </li>
        ))}
      </ul>
    );
  }
  return (
    <ul className="divide-y divide-line">
      {unit.lessons.map((lesson) => (
        <li key={lesson.id} className="flex items-center gap-3 py-2.5">
          <Icon name="lesson" className="size-5 text-muted" />
          <span className="min-w-0 flex-1 break-words">{lesson.title}</span>{" "}
          <span className="shrink-0 text-sm text-muted">{duration(lesson.estimatedMinutes)}</span>
        </li>
      ))}
    </ul>
  );
}

/** Só avisa: quem já sabe o assunto pode começar assim mesmo. */
function Prerequisites({ paths }: { paths: Schemas["Prerequisite"][] }) {
  if (paths.length === 0 || paths.every((path) => path.met)) return null;
  return (
    <section className="space-y-3 rounded-2xl bg-surface p-5">
      <h2 className="font-bold">Antes desta, recomendamos</h2>
      <ul className="space-y-1">
        {paths.map((path) => (
          <li key={path.id} className="flex items-center gap-2">
            <Icon name={path.met ? "correct" : "trail"} className="size-5" />
            <span className="min-w-0 break-words">
              {path.title}
              {path.met && " (concluída)"}
            </span>
          </li>
        ))}
      </ul>
      <p className="text-sm">Se você já sabe esse assunto, pode começar por aqui.</p>
    </section>
  );
}

function PathProgress({ path, enrollment }: { path: PathSummary; enrollment: Schemas["EnrollmentState"] }) {
  const { completedLessons, skippedLessons } = enrollment;
  return (
    <div className={`space-y-4 p-5 sm:p-6 ${CARD}`}>
      <p className="flex items-baseline gap-2">
        <span className="text-4xl font-extrabold tracking-tight tabular-nums">{enrollment.progressPercent}%</span>
        <span className="text-muted">da trilha</span>
      </p>
      <div className="flex">
        <ProgressBar
          label="Progresso da trilha"
          value={completedLessons + skippedLessons}
          max={path.lessonCount}
          text={pathProgress(enrollment, path.lessonCount)}
        />
      </div>
      <p aria-hidden="true" className="text-sm font-semibold">
        {completedLessons + skippedLessons} de {count(path.lessonCount, "lição", "lições")}
        {skippedLessons > 0 && `, ${count(skippedLessons, "dispensada", "dispensadas")}`}
      </p>
    </div>
  );
}

function StartPath({ path, firstLesson }: { path: PathSummary; firstLesson: string | undefined }) {
  const { data: session } = useSession();
  const { mutate, error, isPending } = useEnroll();
  const navigate = useNavigate();
  const { pathname } = useLocation();
  if (!session) return null;
  if (!session.user) {
    const state: LoginState = { from: pathname };
    return (
      <div className={`space-y-4 p-5 sm:p-6 ${CARD}`}>
        <p>Entre na sua conta para guardar o progresso e ganhar XP.</p>
        <ButtonLink to="/entrar" state={state}>
          Entrar para começar
        </ButtonLink>
      </div>
    );
  }
  return (
    <div className={`space-y-4 p-5 sm:p-6 ${CARD}`}>
      <p>São lições curtas, com questões corrigidas na hora.</p>
      {error && <Notice tone="error">{error.message}</Notice>}
      <Button
        pending={isPending}
        onClick={() => mutate(path.id, { onSuccess: () => void (firstLesson && navigate(`/licoes/${firstLesson}`)) })}
      >
        {isPending ? "Começando…" : "Começar a trilha"}
      </Button>
    </div>
  );
}
