import { count } from "../catalog/catalog.ts";
import { ButtonLink } from "../ui/Button.tsx";
import { CARD } from "../ui/Card.tsx";
import { Icon } from "../ui/Icon.tsx";
import { ProgressBar } from "../ui/ProgressBar.tsx";
import type { Mission } from "./study.ts";

/** O que está no dia de revisar. Sem nada no dia, não ocupa a tela. */
export function ReviewCard({ due }: { due: number }) {
  if (due === 0) return null;
  return (
    <section aria-labelledby="review-title" className={`space-y-4 p-5 ${CARD}`}>
      <h2 id="review-title" className="flex items-center gap-3 text-lg leading-snug font-bold">
        <Icon name="review" />
        {count(due, "questão para revisar", "questões para revisar")}
      </h2>
      <p className="text-sm text-muted">Você errou de primeira. Rever agora ajuda a não esquecer.</p>
      <ButtonLink to="/revisao" variant="secondary">
        Revisar agora
      </ButtonLink>
    </section>
  );
}

const PERIODS: Record<Mission["period"], string> = { DAILY: "Hoje", WEEKLY: "Nesta semana" };

/** As missões do dia e da semana. */
export function Missions({ missions }: { missions: Mission[] }) {
  return (
    <section aria-labelledby="missions-title" className={`p-5 ${CARD}`}>
      <h2 id="missions-title" className="text-lg font-bold">
        Suas missões
      </h2>
      <ul aria-labelledby="missions-title" className="divide-y divide-line">
        {missions.map((mission) => (
          <MissionRow key={mission.id} mission={mission} />
        ))}
      </ul>
    </section>
  );
}

function MissionRow({ mission: { title, period, progress, target, xpReward, completedAt } }: { mission: Mission }) {
  return (
    <li className="space-y-3 py-4 last:pb-0">
      <div className="flex items-start gap-3">
        <Icon name={completedAt ? "correct" : "mission"} className={`size-6 ${completedAt ? "text-accent" : ""}`} />
        <div className="min-w-0 flex-1">
          <h3 className="leading-snug font-bold break-words">{title}</h3>
          <p className="text-sm text-muted">{completedAt ? "Cumprida" : PERIODS[period]}</p>
        </div>
        <p className="shrink-0 rounded-full bg-surface px-2.5 py-0.5 text-sm font-bold">+{xpReward} XP</p>
      </div>
      <div className="flex items-center gap-3">
        <ProgressBar label={`Progresso de ${title}`} value={progress} max={target} text={`${progress} de ${target}`} />
        <span aria-hidden="true" className="text-sm font-bold">
          {progress} de {target}
        </span>
      </div>
    </li>
  );
}
