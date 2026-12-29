import { Link } from "react-router";
import type { LessonNode } from "../study/study.ts";
import { ButtonLink } from "../ui/Button.tsx";
import { Icon } from "../ui/Icon.tsx";
import { LogoMark } from "../ui/Logo.tsx";
import { duration } from "./catalog.ts";

const STATES: Record<LessonNode["state"], string> = {
  LOCKED: "Bloqueada",
  AVAILABLE: "Disponível",
  IN_PROGRESS: "Em andamento",
  SKIPPED: "Dispensada",
  COMPLETED: "Concluída",
};

type LessonRowProps = { lesson: LessonNode; current: boolean };

/** Uma lição no mapa do aluno. A atual ganha destaque e o botão; as outras já abertas são um link. */
export function LessonRow({ lesson, current }: LessonRowProps) {
  const time = duration(lesson.estimatedMinutes);
  const to = `/licoes/${lesson.id}`;
  if (current && lesson.state !== "LOCKED") {
    const started = lesson.state === "IN_PROGRESS";
    return (
      <div className="space-y-3 rounded-xl border-[3px] border-on-brand bg-brand p-4 text-on-brand dark:border-brand">
        <div className="flex items-center gap-4">
          <LogoMark className="size-14" />
          <div className="min-w-0">
            <p className="text-lg leading-snug font-bold break-words">{lesson.title}</p>
            <p className="text-sm font-medium">
              {STATES[lesson.state]} · {time}
            </p>
          </div>
        </div>
        <ButtonLink to={to} variant="onBrand" aria-label={`${started ? "Continuar" : "Começar"}: ${lesson.title}`}>
          {started ? "Continuar" : "Começar"}
        </ButtonLink>
      </div>
    );
  }
  if (lesson.state === "LOCKED") {
    const missing = lesson.missingPrerequisites.map(({ title }) => title);
    return (
      <div className="flex items-center gap-4 rounded-xl border-[3px] border-line px-4 py-3 text-muted">
        <Icon name="locked" className="size-7" />
        <div className="min-w-0">
          <p className="font-bold break-words">{lesson.title}</p>
          <p className="text-sm break-words">
            {STATES.LOCKED} · {time}
            {missing.length > 0 && ` · Conclua antes: ${missing.join(", ")}`}
          </p>
        </div>
      </div>
    );
  }
  const done = lesson.state === "COMPLETED";
  return (
    <div
      className={`relative flex items-center gap-4 rounded-xl border-[3px] px-4 py-3 ${done ? "border-accent bg-success-soft" : lesson.state === "SKIPPED" ? "border-line" : "border-primary-edge"}`}
    >
      <Icon name={done ? "correct" : "lesson"} className={`size-7 ${done ? "text-accent" : ""}`} />
      <div className="min-w-0">
        <Link
          to={to}
          className="rounded font-bold break-words underline-offset-4 after:absolute after:inset-0 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
        >
          {lesson.title}
        </Link>
        <p className="text-sm text-muted">
          {STATES[lesson.state]} · {time}
          {lesson.bestScore !== null && ` · Melhor nota: ${lesson.bestScore}%`}
        </p>
      </div>
    </div>
  );
}
