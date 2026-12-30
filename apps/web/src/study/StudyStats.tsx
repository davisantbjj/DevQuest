import type { ReactNode } from "react";
import { count } from "../catalog/catalog.ts";
import { CARD } from "../ui/Card.tsx";
import { Icon, type IconName } from "../ui/Icon.tsx";
import { ProgressBar } from "../ui/ProgressBar.tsx";
import { missingXp } from "./level.ts";
import type { Stats } from "./study.ts";

/** Nível e dias seguidos do aluno. */
export function StudyStats({ stats }: { stats: Stats }) {
  return (
    <section aria-label="Seu progresso" className={`divide-y divide-line ${CARD}`}>
      <Stat icon="level" title={`Nível ${stats.level} · ${stats.levelTitle}`}>
        <LevelBar stats={stats} />
        <p className="text-sm text-muted">{missingXp(stats)}</p>
      </Stat>
      <Stat icon="streak" lit={stats.studiedToday} title={count(stats.currentStreak, "dia seguido", "dias seguidos")}>
        <p className="text-sm text-muted">{streakTip(stats)}</p>
        {stats.longestStreak > stats.currentStreak && (
          <p className="text-sm text-muted">Seu recorde: {count(stats.longestStreak, "dia", "dias")}</p>
        )}
      </Stat>
    </section>
  );
}

/** lit acende o ícone: a sequência de hoje já está garantida. */
function Stat({
  icon,
  title,
  lit = true,
  children,
}: {
  icon: IconName;
  title: string;
  lit?: boolean;
  children: ReactNode;
}) {
  return (
    <div className="flex gap-4 p-5">
      <span
        className={`inline-flex size-12 shrink-0 items-center justify-center rounded-xl ${lit ? "bg-brand text-on-brand" : "bg-surface text-muted"}`}
      >
        <Icon name={icon} />
      </span>
      <div className="min-w-0 flex-1 space-y-2">
        <h2 className="text-lg leading-snug font-bold">{title}</h2>
        {children}
      </div>
    </div>
  );
}

function LevelBar({ stats: { totalXp, xpForCurrentLevel, xpForNextLevel } }: { stats: Stats }) {
  if (xpForNextLevel === null) return null;
  const earned = totalXp - xpForCurrentLevel;
  const needed = xpForNextLevel - xpForCurrentLevel;
  return (
    <div className="flex">
      <ProgressBar label="Progresso do nível" value={earned} max={needed} text={`${earned} de ${needed} XP`} />
    </div>
  );
}

function streakTip({ currentStreak, studiedToday }: Stats): string {
  if (currentStreak === 0) return "Conclua uma lição ou revise 5 questões hoje para começar uma sequência.";
  return studiedToday
    ? "Você já estudou hoje. Volte amanhã!"
    : "Conclua uma lição ou revise 5 questões hoje para manter a sequência.";
}
