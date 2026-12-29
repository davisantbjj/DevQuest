import type { ReactNode } from "react";
import { count } from "../catalog/catalog.ts";
import { Icon, type IconName } from "../ui/Icon.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { ProgressBar } from "../ui/ProgressBar.tsx";
import { missingXp } from "./level.ts";
import { type Stats, useStats } from "./study.ts";

/** Nível e dias seguidos do aluno. */
export function StudyStats() {
  return (
    <Loaded query={useStats()}>
      {(stats) => (
        <section aria-label="Seu progresso" className="grid gap-4 sm:grid-cols-2">
          <Card icon="level" title={`Nível ${stats.level} · ${stats.levelTitle}`}>
            <LevelBar stats={stats} />
            <p className="text-sm">{missingXp(stats)}</p>
          </Card>
          <Card icon="streak" title={count(stats.currentStreak, "dia seguido", "dias seguidos")}>
            <p className="text-sm">{streakTip(stats)}</p>
            {stats.longestStreak > stats.currentStreak && (
              <p className="text-sm text-muted">Seu recorde: {count(stats.longestStreak, "dia", "dias")}</p>
            )}
          </Card>
        </section>
      )}
    </Loaded>
  );
}

function Card({ icon, title, children }: { icon: IconName; title: string; children: ReactNode }) {
  return (
    <div className="min-w-0 space-y-3 rounded-lg border border-line p-5">
      <h2 className="flex items-center gap-3 text-lg font-bold">
        <Icon name={icon} />
        {title}
      </h2>
      {children}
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
