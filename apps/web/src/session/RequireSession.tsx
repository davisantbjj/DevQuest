import { useState } from "react";
import { Navigate, Outlet, useLocation } from "react-router";
import { AcceptTermsPage } from "../legal/AcceptTermsPage.tsx";
import { DownloadsPage } from "../offline/DownloadsPage.tsx";
import { isOffline } from "../offline/pending.ts";
import { Button, TextLink } from "../ui/Button.tsx";
import { Notice } from "../ui/Notice.tsx";
import { Page } from "../ui/Page.tsx";
import { type Role, useSession } from "./session.ts";

/** Estado que a tela de login recebe para avisar e levar a pessoa de volta. */
export type LoginState = { from?: string; expired?: boolean } | null;

type RequireSessionProps = {
  roles?: readonly Role[];
  /** A página também funciona sem internet, com o que está guardado no aparelho. */
  offline?: boolean;
  /** Abre também para quem ainda não aceitou os termos atuais. */
  withoutTerms?: boolean;
};

/** Protege as rotas de dentro. É só conforto: quem barra o acesso de verdade é a API. */
export function RequireSession({ roles, offline = false, withoutTerms = false }: RequireSessionProps) {
  const { data: session, error, refetch } = useSession();
  const location = useLocation();
  // Uma nova consulta limpa o erro. Lembrar dele mantém na tela a lição que a pessoa está lendo sem internet.
  const [unreachable, setUnreachable] = useState(false);
  if (error && isOffline(error) !== unreachable) setUnreachable(isOffline(error));

  if (!session) {
    if (unreachable && !roles) return offline ? <Outlet /> : <DownloadsPage />;
    if (!error) return <p className="p-6 text-muted">Carregando…</p>;
    return (
      <Page narrow title="Não foi possível abrir">
        <Notice tone="error">{error.message}</Notice>
        <Button onClick={() => void refetch()}>Tentar de novo</Button>
      </Page>
    );
  }
  if (!session.user) {
    const state: LoginState = { from: location.pathname + location.search, expired: session.expired };
    return <Navigate to="/entrar" replace state={state} />;
  }
  if (session.user.pendingConsents.length > 0 && !withoutTerms) return <AcceptTermsPage user={session.user} />;
  if (roles && !session.user.roles.some((role) => roles.includes(role))) {
    return (
      <Page narrow title="Você não tem acesso a esta página">
        <p className="text-muted">Ela é só para quem cuida do DevQuest.</p>
        <TextLink to="/inicio">Voltar ao início</TextLink>
      </Page>
    );
  }
  return <Outlet />;
}
