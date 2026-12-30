import { useLocation, useParams } from "react-router";
import { NotFoundPage } from "../NotFoundPage.tsx";
import type { LoginState } from "../session/RequireSession.tsx";
import { useSession } from "../session/session.ts";
import { JourneyProgress } from "../study/JourneyProgress.tsx";
import { useChooseJourney, useLeaveJourney, useMyJourney } from "../study/study.ts";
import { Button, ButtonLink } from "../ui/Button.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Notice } from "../ui/Notice.tsx";
import { Page } from "../ui/Page.tsx";
import { isNotFound, useJourney } from "./catalog.ts";
import { PathRow } from "./PathCard.tsx";

export function JourneyPage() {
  const { slug = "" } = useParams();
  const query = useJourney(slug);
  if (isNotFound(query.error)) return <NotFoundPage />;
  return (
    <Page
      title={query.data?.journey.title ?? "Jornada"}
      lead={
        query.data?.journey.description && <span className="whitespace-pre-line">{query.data.journey.description}</span>
      }
      back={{ to: "/trilhas", label: "Todas as trilhas" }}
    >
      <Loaded query={query}>
        {({ journey, paths }) => (
          <div className="grid items-start gap-6 xl:grid-cols-[minmax(0,1fr)_21rem] xl:gap-8">
            <div className="xl:sticky xl:top-6 xl:order-2">
              <Follow journeyId={journey.id} />
            </div>
            <section aria-labelledby="order-title" className="min-w-0 space-y-4">
              <h2 id="order-title" className="text-xl font-bold">
                Trilhas, na ordem de estudo
              </h2>
              <ol className="space-y-4">
                {paths.map((path, index) => (
                  <li key={path.id} className="relative flex items-center gap-3 sm:gap-4">
                    {index < paths.length - 1 && (
                      <span
                        aria-hidden="true"
                        className="absolute top-1/2 left-4 h-[calc(100%+1rem)] w-0.5 bg-line sm:left-5"
                      />
                    )}
                    <span
                      aria-hidden="true"
                      className="relative inline-flex size-8 shrink-0 items-center justify-center rounded-full border-2 border-line bg-page font-bold sm:size-10"
                    >
                      {index + 1}
                    </span>
                    <div className="min-w-0 flex-1">
                      <PathRow path={path} />
                    </div>
                  </li>
                ))}
              </ol>
            </section>
          </div>
        )}
      </Loaded>
    </Page>
  );
}

/** Seguir ou sair. Só uma jornada fica ativa por vez, e sair não apaga o que já foi feito. */
function Follow({ journeyId }: { journeyId: string }) {
  const { data: session } = useSession();
  const { pathname } = useLocation();
  const mine = useMyJourney();
  const choose = useChooseJourney();
  const leave = useLeaveJourney();
  if (!session) return null;
  if (!session.user) {
    const state: LoginState = { from: pathname };
    return (
      <ButtonLink to="/entrar" state={state}>
        Entrar para seguir esta jornada
      </ButtonLink>
    );
  }
  const error = choose.error ?? leave.error;
  return (
    <Loaded query={mine}>
      {(active) => (
        <div className="space-y-4">
          {error && <Notice tone="error">{error.message}</Notice>}
          {active?.journey.id === journeyId ? (
            <>
              <JourneyProgress journey={active} />
              <Button variant="secondary" pending={leave.isPending} onClick={() => leave.mutate()}>
                Sair da jornada
              </Button>
              <p className="text-sm text-muted">Sair não apaga seu progresso nas trilhas.</p>
            </>
          ) : (
            <>
              <Button pending={choose.isPending} onClick={() => choose.mutate(journeyId)}>
                Seguir esta jornada
              </Button>
              {active && (
                <p className="text-sm text-muted">
                  Ela entra no lugar de {active.journey.title}. Seu progresso nas trilhas continua guardado.
                </p>
              )}
            </>
          )}
        </div>
      )}
    </Loaded>
  );
}
