import { count } from "./catalog/catalog.ts";
import { LogoutButton } from "./session/LogoutButton.tsx";
import { type Profile, STAFF, useSession } from "./session/session.ts";
import { JourneyProgress } from "./study/JourneyProgress.tsx";
import { NextLessonLink } from "./study/NextLessonLink.tsx";
import { StudyStats } from "./study/StudyStats.tsx";
import { Missions, ReviewCard } from "./study/TodayPlan.tsx";
import { useEnrollments, useMyJourney } from "./study/study.ts";
import { XpTotal } from "./study/XpTotal.tsx";
import { ButtonLink, TextLink } from "./ui/Button.tsx";
import { Loaded } from "./ui/Loaded.tsx";
import { Page } from "./ui/Page.tsx";

/** Para quem ainda não começou nada, conforme o que escolheu na configuração inicial. */
const FIRST_STEP: Record<Profile["startingPoint"], string> = {
  FROM_SCRATCH: "Você vai começar do zero. Escolha uma jornada, que já traz as trilhas na ordem certa.",
  LEVEL_ASSESSMENT:
    "Você quer descobrir seu nível. O teste ainda está sendo construído; enquanto isso, comece pela trilha que preferir.",
  CHOOSE_PATHS: "Escolha a trilha que interessa e comece por ela.",
};

/** Início do aluno: nível, sequência, revisão do dia, missões e o próximo passo. */
export function StartPage() {
  const user = useSession().data?.user;
  const journey = useMyJourney();
  const enrollments = useEnrollments();
  if (!user) return null;
  return (
    <Page title={`Olá, ${user.name.split(" ")[0]}!`} actions={
        <div className="flex items-center gap-3">
          <XpTotal />
          <LogoutButton />
        </div>
      }>
      <StudyStats />
      <ReviewCard />
      <Loaded query={journey}>
        {(mine) =>
          mine && (
            <section aria-labelledby="journey-title" className="space-y-4">
              <h2 id="journey-title" className="text-xl font-bold break-words">
                Sua jornada: <TextLink to={`/jornadas/${mine.journey.slug}`}>{mine.journey.title}</TextLink>
              </h2>
              <JourneyProgress journey={mine} />
            </section>
          )
        }
      </Loaded>
      <Loaded query={enrollments}>
        {(paths) =>
          paths.length > 0 ? (
            <section aria-labelledby="paths-title" className="space-y-4">
              <h2 id="paths-title" className="text-xl font-bold">
                Suas trilhas
              </h2>
              <ul className="space-y-4">
                {paths.map(({ path, nextLesson }) => (
                  <li key={path.id} className="space-y-3 rounded-lg border border-line p-5">
                    <h3 className="text-lg font-bold break-words">
                      <TextLink to={`/trilhas/${path.slug}`}>{path.title}</TextLink>
                    </h3>
                    <p className="text-sm text-muted">
                      {path.enrollment?.completedLessons ?? 0} de{" "}
                      {count(path.lessonCount, "lição concluída", "lições concluídas")}
                    </p>
                    {nextLesson && (
                      <>
                        <p className="break-words">
                          Próxima lição: <strong>{nextLesson.title}</strong>
                        </p>
                        <NextLessonLink lesson={nextLesson} pathSlug={path.slug} />
                      </>
                    )}
                  </li>
                ))}
              </ul>
            </section>
          ) : (
            !journey.data && user.profile && <p>{FIRST_STEP[user.profile.startingPoint]}</p>
          )
        }
      </Loaded>
      <Missions />
      <ButtonLink to="/trilhas" variant={enrollments.data?.length ? "secondary" : "primary"}>
        Ver as trilhas
      </ButtonLink>
      <p>
        <TextLink to="/conquistas">Ver minhas conquistas</TextLink>
      </p>
      <p>
        <TextLink to="/historico">Ver meu histórico</TextLink>
      </p>
      <p>
        <TextLink to="/perfil">Ver ou mudar meu perfil</TextLink>
      </p>
      {user.roles.some((role) => STAFF.includes(role)) && (
        <p>
          <TextLink to="/painel">Abrir o painel</TextLink>
        </p>
      )}
    </Page>
  );
}
