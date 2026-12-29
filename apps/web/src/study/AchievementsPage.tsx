import { useSession } from "../session/session.ts";
import { TextLink } from "../ui/Button.tsx";
import { Icon } from "../ui/Icon.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Page } from "../ui/Page.tsx";
import { ProgressBar } from "../ui/ProgressBar.tsx";
import { type Achievement, useAchievements } from "./study.ts";
import { XpTotal } from "./XpTotal.tsx";

/** As conquistas que o aluno já tem e quanto falta para as outras. A ordem vem da API. */
export function AchievementsPage() {
  const achievements = useAchievements();
  const timeZone = useSession().data?.user?.profile?.timezone;
  const date = new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeZone });
  return (
    <Page title="Suas conquistas" actions={<XpTotal />}>
      <p>
        <TextLink to="/inicio">Voltar ao início</TextLink>
      </p>
      <Loaded query={achievements}>
        {(all) => (
          <>
            <p>
              {all.filter(({ unlockedAt }) => unlockedAt).length} de {all.length} desbloqueadas
            </p>
            <ul aria-label="Conquistas" className="space-y-3">
              {all.map((achievement) => (
                <AchievementRow key={achievement.code} achievement={achievement} date={date} />
              ))}
            </ul>
          </>
        )}
      </Loaded>
    </Page>
  );
}

function AchievementRow({ achievement, date }: { achievement: Achievement; date: Intl.DateTimeFormat }) {
  const { title, description, unlockedAt, progress, threshold } = achievement;
  return (
    <li className="flex items-start gap-4 rounded-lg border border-line p-4">
      <span
        className={`inline-flex size-12 shrink-0 items-center justify-center rounded-full ${
          unlockedAt ? "bg-brand text-on-brand" : "bg-surface text-muted"
        }`}
      >
        <Icon name={unlockedAt ? "achievement" : "locked"} />
      </span>
      <div className="min-w-0 flex-1 space-y-1">
        <h2 className="font-bold break-words">{title}</h2>
        <p className="text-sm break-words">{description}</p>
        {unlockedAt ? (
          <p className="text-sm text-muted">
            Desbloqueada em <time dateTime={unlockedAt}>{date.format(new Date(unlockedAt))}</time>
          </p>
        ) : (
          <div className="flex items-center gap-3 pt-1">
            <ProgressBar label={`Progresso de ${title}`} value={progress} max={threshold} text={`${progress} de ${threshold}`} />
            <span aria-hidden="true" className="text-sm font-bold">
              {progress} de {threshold}
            </span>
          </div>
        )}
      </div>
    </li>
  );
}
