import { count } from "../catalog/catalog.ts";
import { ButtonLink } from "../ui/Button.tsx";
import { Icon } from "../ui/Icon.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { ProgressBar } from "../ui/ProgressBar.tsx";
import { type Mission, useMissions, useReviewsDue } from "./study.ts";

/** O que está no dia de revisar. Sem nada no dia, não ocupa a tela. */
export function ReviewCard() {
  return (
    <Loaded query={useReviewsDue()}>
      {(due) =>
        due > 0 && (
          <section aria-labelledby="review-title" className="space-y-3 rounded-lg border border-line p-5">
            <h2 id="review-title" className="flex items-center gap-3 text-xl font-bold">
              <Icon name="review" />
              {count(due, "questão para revisar", "questões para revisar")}
            </h2>
            <p>Você errou de primeira. Rever agora ajuda a não esquecer.</p>
            <ButtonLink to="/revisao" variant="secondary">
              Revisar agora
            </ButtonLink>
          </section>
        )
      }
    </Loaded>
  );
}

const PERIODS: Record<Mission["period"], string> = { DAILY: "Hoje", WEEKLY: "Nesta semana" };

/** As missões do dia e da semana. */
export function Missions() {
  return (
    <section aria-labelledby="missions-title" className="space-y-4">
      <h2 id="missions-title" className="text-xl font-bold">
        Suas missões
      </h2>
      <Loaded query={useMissions()}>
        {(missions) => (
          <ul aria-labelledby="missions-title" className="space-y-3">
            {missions.map((mission) => (
              <MissionRow key={mission.id} mission={mission} />
            ))}
          </ul>
        )}
      </Loaded>
    </section>
  );
}

function MissionRow({ mission: { title, period, progress, target, xpReward, completedAt } }: { mission: Mission }) {
  return (
    <li className="space-y-3 rounded-lg border border-line p-4">
      <div className="flex items-start gap-3">
        <Icon name={completedAt ? "correct" : "mission"} />
        <div className="min-w-0 flex-1">
          <h3 className="font-bold break-words">{title}</h3>
          <p className="text-sm text-muted">{completedAt ? "Cumprida" : PERIODS[period]}</p>
        </div>
        <p className="shrink-0 font-bold">+{xpReward} XP</p>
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
