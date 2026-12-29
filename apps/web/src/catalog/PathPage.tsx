import type { components } from "@devquest/api-contracts";
import { useLocation, useNavigate, useParams } from "react-router";
import { NotFoundPage } from "../NotFoundPage.tsx";
import type { LoginState } from "../session/RequireSession.tsx";
import { useSession } from "../session/session.ts";
import { useEnroll } from "../study/study.ts";
import { Button, ButtonLink, TextLink } from "../ui/Button.tsx";
import { Icon } from "../ui/Icon.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Notice } from "../ui/Notice.tsx";
import { ProgressBar } from "../ui/ProgressBar.tsx";
import {
  count,
  duration,
  isNotFound,
  LEVEL_NAMES,
  pathProgress,
  type PathSummary,
  pathSize,
  usePath,
} from "./catalog.ts";
import { CatalogFrame } from "./CatalogFrame.tsx";
import { LessonRow } from "./LessonRow.tsx";

type Schemas = components["schemas"];

/** O mapa da trilha. O visitante vê o que vai estudar; quem começou, onde está. */
export function PathPage() {
  const { slug = "" } = useParams();
  const query = usePath(slug);
  if (isNotFound(query.error)) return <NotFoundPage />;
  return (
    <CatalogFrame title={query.data?.path.title ?? "Trilha"}>
      <p>
        <TextLink to="/trilhas">Ver todas as trilhas</TextLink>
      </p>
      <Loaded query={query}>
        {({ path, prerequisites, modules }) => {
          const lessons = modules.flatMap((module) => module.units.flatMap((unit) => unit.lessons));
          const pending = lessons.filter(isPending);
          const current = pending.find((lesson) => lesson.state !== "LOCKED");
          return (
            <>
              <p className="text-muted">
                {LEVEL_NAMES[path.difficulty]} · {pathSize(path)}
              </p>
              {path.description && <p className="break-words whitespace-pre-line">{path.description}</p>}
              <Prerequisites paths={prerequisites} />
              {path.enrollment ? (
                <PathProgress path={path} enrollment={path.enrollment} />
              ) : (
                lessons.length > 0 && <StartPath path={path} firstLesson={current?.id} />
              )}
              <h2 className="text-xl font-bold">{path.enrollment ? "Suas lições" : "O que você vai estudar"}</h2>
              {modules.length === 0 && <p>Os módulos desta trilha ainda estão sendo preparados.</p>}
              <ol className="space-y-6">
                {modules.map((module, index) => (
                  <li key={module.id} className="space-y-3 border-t border-line pt-5">
                    <h3 className="text-lg font-bold break-words">
                      {index + 1}. {module.title}
                    </h3>
                    {path.enrollment && module.units.some((unit) => unit.lessons.some(isPending)) && (
                      <p className="text-sm">
                        Já sabe este assunto?{" "}
                        <TextLink to={`/modulos/${module.id}/teste`} aria-label={`Fazer o teste do módulo ${module.title}`}>
                          Faça o teste e pule o módulo
                        </TextLink>
                      </p>
                    )}
                    <ul className="space-y-4">
                      {module.units.map((unit) => (
                        <li key={unit.id} aria-label={unit.title} className="space-y-2 break-words">
                          <span className={unit.lessons.length > 0 ? "font-semibold" : ""}>{unit.title}</span>
                          <Lessons unit={unit} enrolled={path.enrollment !== null} current={current?.id} />
                        </li>
                      ))}
                    </ul>
                  </li>
                ))}
              </ol>
            </>
          );
        }}
      </Loaded>
    </CatalogFrame>
  );
}

const isPending = ({ state }: Schemas["LessonNode"]) => state !== "COMPLETED" && state !== "SKIPPED";

type LessonsProps = { unit: Schemas["UnitNode"]; enrolled: boolean; current: string | undefined };

function Lessons({ unit, enrolled, current }: LessonsProps) {
  if (unit.lessons.length === 0) return null;
  if (enrolled) {
    return (
      <ul className="space-y-2.5">
        {unit.lessons.map((lesson) => (
          <li key={lesson.id}>
            <LessonRow lesson={lesson} current={lesson.id === current} />
          </li>
        ))}
      </ul>
    );
  }
  return (
    <ul className="space-y-1 pl-4">
      {unit.lessons.map((lesson) => (
        <li key={lesson.id}>
          {lesson.title} <span className="text-sm text-muted">{duration(lesson.estimatedMinutes)}</span>
        </li>
      ))}
    </ul>
  );
}

/** Só avisa: quem já sabe o assunto pode começar assim mesmo. */
function Prerequisites({ paths }: { paths: Schemas["Prerequisite"][] }) {
  if (paths.length === 0 || paths.every((path) => path.met)) return null;
  return (
    <section className="space-y-2 rounded-lg bg-surface p-5">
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
    <div className="flex items-center gap-4">
      <ProgressBar
        label="Progresso da trilha"
        value={completedLessons + skippedLessons}
        max={path.lessonCount}
        text={pathProgress(enrollment, path.lessonCount)}
      />
      <span aria-hidden="true" className="font-bold">
        {completedLessons + skippedLessons} de {count(path.lessonCount, "lição", "lições")}
      </span>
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
      <ButtonLink to="/entrar" state={state}>
        Entrar para começar
      </ButtonLink>
    );
  }
  return (
    <div className="space-y-3">
      {error && <Notice tone="error">{error.message}</Notice>}
      <Button
        pending={isPending}
        onClick={() =>
          mutate(path.id, { onSuccess: () => void (firstLesson && navigate(`/licoes/${firstLesson}`)) })
        }
      >
        {isPending ? "Começando…" : "Começar a trilha"}
      </Button>
    </div>
  );
}
