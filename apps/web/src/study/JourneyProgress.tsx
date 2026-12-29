import { count } from "../catalog/catalog.ts";
import { ProgressBar } from "../ui/ProgressBar.tsx";
import { NextLessonLink } from "./NextLessonLink.tsx";
import type { MyJourney } from "./study.ts";

/** Quanto da jornada já foi. */
export function JourneyBar({ journey: { journey, progressPercent, completedPaths } }: { journey: MyJourney }) {
  return (
    <div className="space-y-4">
      <div className="flex items-center gap-4">
        <ProgressBar label="Progresso da jornada" value={progressPercent} max={100} text={`${progressPercent}%`} />
        <span aria-hidden="true" className="font-bold">
          {progressPercent}%
        </span>
      </div>
      <p className="text-sm">
        {completedPaths} de {count(journey.pathCount, "trilha concluída", "trilhas concluídas")}
      </p>
    </div>
  );
}

/** Quanto da jornada já foi e qual é o próximo passo. */
export function JourneyProgress({ journey }: { journey: MyJourney }) {
  const { currentPath, nextLesson } = journey;
  return (
    <div className="space-y-4 rounded-lg bg-surface p-5">
      <JourneyBar journey={journey} />
      {currentPath && nextLesson ? (
        <>
          <p className="break-words">
            Próximo passo: <strong>{nextLesson.title}</strong>, em {currentPath.title}.
          </p>
          <NextLessonLink lesson={nextLesson} pathSlug={currentPath.slug} />
        </>
      ) : (
        <p className="font-bold">Você concluiu a jornada!</p>
      )}
    </div>
  );
}
