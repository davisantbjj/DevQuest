import { count } from "../catalog/catalog.ts";
import { ButtonLink } from "../ui/Button.tsx";
import { Icon } from "../ui/Icon.tsx";
import { LogoMark } from "../ui/Logo.tsx";
import { CompletedMissions } from "./CompletedMissions.tsx";
import { NextLessonLink } from "./NextLessonLink.tsx";
import { levelName, missingXp } from "./level.ts";
import { type CompletionResult, type LessonNode, type LessonSession, useMyJourney } from "./study.ts";

type LessonResultProps = { session: LessonSession; result: CompletionResult };

/** O fim da lição: nota, XP, o que ele destravou e o próximo passo. */
export function LessonResult({ session, result }: LessonResultProps) {
  const { completedMissions, firstCompletion, leveledUp, pathCompleted, nextLesson, score, stats } = result;
  const { unlockedAchievements, xpBreakdown } = result;
  return (
    <section aria-labelledby="result-title" className="rise space-y-5 rounded-3xl bg-brand p-6 text-on-brand sm:p-8">
      <LogoMark className="size-16" />
      <h1 id="result-title" className="text-3xl font-extrabold tracking-tight break-words">
        {pathCompleted
          ? `Você concluiu a trilha ${session.pathTitle}!`
          : firstCompletion
            ? "Lição concluída!"
            : "Lição refeita!"}
      </h1>
      {session.questions.length > 0 && (
        <p>
          Nota <strong>{score}%</strong>, pelos acertos na primeira tentativa.
        </p>
      )}
      {xpBreakdown.length > 0 && (
        <ul aria-label="XP ganho" className="space-y-2">
          {xpBreakdown.map(({ source, amount, reason }) => (
            <li key={source} className="flex items-center gap-3">
              <Icon name="xp" />
              <span>
                <strong>+{amount} XP</strong> · {reason}
              </span>
            </li>
          ))}
        </ul>
      )}
      <CompletedMissions missions={completedMissions} />
      {leveledUp && (
        <p className="flex items-center gap-3 text-lg font-bold">
          <Icon name="level" />
          Você subiu para o {levelName(stats)}!
        </p>
      )}
      {unlockedAchievements.length > 0 && (
        <ul aria-label="Conquistas desbloqueadas" className="space-y-2">
          {unlockedAchievements.map(({ code, title, description }) => (
            <li key={code} className="flex items-start gap-3">
              <Icon name="achievement" />
              <span className="min-w-0 break-words">
                Conquista: <strong>{title}</strong> · {description}
              </span>
            </li>
          ))}
        </ul>
      )}
      {!firstCompletion && <p>Refazer não rende o XP da lição de novo, mas sua melhor nota fica guardada.</p>}
      <p>
        Seu total: <strong>{stats.totalXp} XP</strong>. {missingXp(stats)}
      </p>
      {stats.currentStreak > 0 && (
        <p className="flex items-center gap-3">
          <Icon name="streak" />
          <strong>{count(stats.currentStreak, "dia seguido", "dias seguidos")}</strong>
        </p>
      )}
      {nextLesson ? (
        <NextStep lesson={nextLesson} pathSlug={session.pathSlug} />
      ) : (
        <NextInJourney finishedSlug={session.pathSlug} />
      )}
      <ButtonLink to={`/trilhas/${session.pathSlug}`} variant="onBrandOutline">
        Voltar para a trilha
      </ButtonLink>
    </section>
  );
}

type NextStepProps = { lesson: LessonNode; pathSlug: string; pathTitle?: string };

function NextStep({ lesson, pathSlug, pathTitle }: NextStepProps) {
  return (
    <div className="space-y-3">
      <p className="break-words">
        Próxima lição: <strong>{lesson.title}</strong>
        {pathTitle && `, em ${pathTitle}`}
      </p>
      <NextLessonLink lesson={lesson} pathSlug={pathSlug} variant="onBrand" />
    </div>
  );
}

/** A trilha acabou: quem segue uma jornada continua na próxima. */
function NextInJourney({ finishedSlug }: { finishedSlug: string }) {
  const { data: journey, isFetching } = useMyJourney();
  // Enquanto busca, o que está guardado ainda é o passo anterior.
  if (isFetching || !journey?.currentPath || !journey.nextLesson || journey.currentPath.slug === finishedSlug) {
    return null;
  }
  return (
    <NextStep lesson={journey.nextLesson} pathSlug={journey.currentPath.slug} pathTitle={journey.currentPath.title} />
  );
}
