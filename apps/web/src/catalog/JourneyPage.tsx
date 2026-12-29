import { useLocation, useParams } from "react-router";
import { NotFoundPage } from "../NotFoundPage.tsx";
import type { LoginState } from "../session/RequireSession.tsx";
import { useSession } from "../session/session.ts";
import { JourneyProgress } from "../study/JourneyProgress.tsx";
import { useChooseJourney, useLeaveJourney, useMyJourney } from "../study/study.ts";
import { Button, ButtonLink, TextLink } from "../ui/Button.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Notice } from "../ui/Notice.tsx";
import { isNotFound, useJourney } from "./catalog.ts";
import { CatalogFrame } from "./CatalogFrame.tsx";
import { PathCard } from "./PathCard.tsx";

export function JourneyPage() {
  const { slug = "" } = useParams();
  const query = useJourney(slug);
  if (isNotFound(query.error)) return <NotFoundPage />;
  return (
    <CatalogFrame title={query.data?.journey.title ?? "Jornada"}>
      <p>
        <TextLink to="/trilhas">Ver todas as trilhas</TextLink>
      </p>
      <Loaded query={query}>
        {({ journey, paths }) => (
          <>
            {journey.description && <p className="break-words whitespace-pre-line">{journey.description}</p>}
            <Follow journeyId={journey.id} />
            <h2 className="text-xl font-bold">Trilhas, na ordem de estudo</h2>
            <ol className="space-y-4">
              {paths.map((path) => (
                <li key={path.id}>
                  <PathCard path={path} />
                </li>
              ))}
            </ol>
          </>
        )}
      </Loaded>
    </CatalogFrame>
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
