import type { ReactNode } from "react";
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

/** A parada da lição no caminho, à esquerda do nome. A linha que as une fica com a lista. */
function Stop({ className, children }: { className: string; children: ReactNode }) {
  return (
    <span
      className={`relative inline-flex size-11 shrink-0 items-center justify-center rounded-full border-[3px] ${className}`}
    >
      {children}
    </span>
  );
}

/** Uma lição no mapa do aluno. A atual ganha destaque e o botão; as outras já abertas são um link. */
export function LessonRow({ lesson, current }: LessonRowProps) {
  const time = duration(lesson.estimatedMinutes);
  const to = `/licoes/${lesson.id}`;
  if (current && lesson.state !== "LOCKED") {
    const started = lesson.state === "IN_PROGRESS";
    return (
      <div className="relative flex flex-wrap items-center gap-4 rounded-2xl bg-brand p-4 text-on-brand sm:p-5">
        <LogoMark className="size-14" />
        <div className="min-w-40 flex-1">
          <p className="text-lg leading-snug font-bold break-words">{lesson.title}</p>
          <p className="text-sm font-medium">
            {STATES[lesson.state]} · {time}
          </p>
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
      <div className="flex items-center gap-4 py-1.5 text-muted">
        <Stop className="border-line bg-page">
          <Icon name="locked" className="size-5" />
        </Stop>
        <div className="min-w-0">
          <p className="font-semibold break-words">{lesson.title}</p>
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
    <div className="relative -mr-2 flex items-center gap-4 rounded-xl py-1.5 pr-2 hover:bg-surface">
      <Stop
        className={
          done
            ? "border-accent bg-success-soft text-accent"
            : lesson.state === "SKIPPED"
              ? "border-line bg-page text-muted"
              : "border-primary-edge bg-page"
        }
      >
        <Icon name={done ? "correct" : "lesson"} className="size-5" />
      </Stop>
      <div className="min-w-0 flex-1">
        <Link
          to={to}
          className="rounded font-semibold break-words underline-offset-4 after:absolute after:inset-0 after:rounded-xl hover:underline focus-visible:outline-none focus-visible:after:outline-2 focus-visible:after:outline-focus"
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
