import { useSession } from "../session/session.ts";
import { CARD } from "../ui/Card.tsx";
import { Icon } from "../ui/Icon.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Page } from "../ui/Page.tsx";
import { ProgressBar } from "../ui/ProgressBar.tsx";
import { type Achievement, useAchievements } from "./study.ts";

/** As conquistas que o aluno já tem e quanto falta para as outras. A ordem vem da API. */
export function AchievementsPage() {
  const achievements = useAchievements();
  const timeZone = useSession().data?.user?.profile?.timezone;
  const date = new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeZone });
  return (
    <Page title="Suas conquistas">
      <Loaded query={achievements}>
        {(all) => (
          <>
            <p className="text-lg text-muted">
              {all.filter(({ unlockedAt }) => unlockedAt).length} de {all.length} desbloqueadas
            </p>
            <ul aria-label="Conquistas" className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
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
    <li className={`flex flex-col items-start gap-4 p-5 sm:p-6 ${CARD}`}>
      <span
        className={`inline-flex size-16 shrink-0 items-center justify-center rounded-full ${
          unlockedAt ? "bg-brand text-on-brand" : "bg-surface text-muted"
        }`}
      >
        <Icon name={unlockedAt ? "achievement" : "locked"} className="size-8" />
      </span>
      <div className="flex w-full min-w-0 flex-1 flex-col gap-1">
        <h2 className="text-lg font-bold break-words">{title}</h2>
        <p className="text-sm break-words">{description}</p>
        {unlockedAt ? (
          <p className="mt-auto pt-2 text-sm font-semibold text-accent">
            Desbloqueada em <time dateTime={unlockedAt}>{date.format(new Date(unlockedAt))}</time>
          </p>
        ) : (
          <div className="flex items-center gap-3 mt-auto pt-3">
            <ProgressBar
              label={`Progresso de ${title}`}
              value={progress}
              max={threshold}
              text={`${progress} de ${threshold}`}
            />
            <span aria-hidden="true" className="text-sm font-bold">
              {progress} de {threshold}
            </span>
          </div>
        )}
      </div>
    </li>
  );
}
