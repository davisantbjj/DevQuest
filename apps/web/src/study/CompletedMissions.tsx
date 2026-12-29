import { Icon } from "../ui/Icon.tsx";
import type { Mission } from "./study.ts";

/** As missões que acabaram de ser cumpridas. */
export function CompletedMissions({ missions }: { missions: Mission[] }) {
  if (missions.length === 0) return null;
  return (
    <ul aria-label="Missões cumpridas" className="space-y-2">
      {missions.map(({ id, title, xpReward }) => (
        <li key={id} className="flex items-start gap-3">
          <Icon name="mission" />
          <span className="min-w-0 break-words">
            <strong>+{xpReward} XP</strong> · Missão cumprida: {title}
          </span>
        </li>
      ))}
    </ul>
  );
}
