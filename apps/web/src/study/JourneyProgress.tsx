import { count } from "../catalog/catalog.ts";
import { ProgressBar } from "../ui/ProgressBar.tsx";
import { NextLessonLink } from "./NextLessonLink.tsx";
import type { MyJourney } from "./study.ts";

/** Quanto da jornada já foi e qual é o próximo passo. */
export function JourneyProgress({ journey: mine }: { journey: MyJourney }) {
  const { journey, progressPercent, completedPaths, currentPath, nextLesson } = mine;
  return (
    <div className="space-y-4 rounded-lg bg-surface p-5">
      <div className="flex items-center gap-4">
        <ProgressBar label="Progresso da jornada" value={progressPercent} max={100} text={`${progressPercent}%`} />
        <span aria-hidden="true" className="font-bold">
          {progressPercent}%
        </span>
      </div>
      <p className="text-sm">
        {completedPaths} de {count(journey.pathCount, "trilha concluída", "trilhas concluídas")}
      </p>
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
