import { Navigate, Outlet, useLocation } from "react-router";
import { AcceptTermsPage } from "../legal/AcceptTermsPage.tsx";
import { Button, TextLink } from "../ui/Button.tsx";
import { Notice } from "../ui/Notice.tsx";
import { Page } from "../ui/Page.tsx";
import { type Role, useSession } from "./session.ts";

/** Estado que a tela de login recebe para avisar e levar a pessoa de volta. */
export type LoginState = { from?: string; expired?: boolean } | null;

/** Protege as rotas de dentro. É só conforto: quem barra o acesso de verdade é a API. */
export function RequireSession({ roles }: { roles?: readonly Role[] }) {
  const { data: session, error, refetch } = useSession();
  const location = useLocation();

  if (!session) {
    if (!error) return <p className="p-6 text-slate-700">Carregando…</p>;
    return (
      <Page title="Não foi possível abrir">
        <Notice tone="error">{error.message}</Notice>
        <Button onClick={() => void refetch()}>Tentar de novo</Button>
      </Page>
    );
  }
  if (!session.user) {
    const state: LoginState = { from: location.pathname + location.search, expired: session.expired };
    return <Navigate to="/entrar" replace state={state} />;
  }
  if (session.user.pendingConsents.length > 0) return <AcceptTermsPage user={session.user} />;
  if (roles && !session.user.roles.some((role) => roles.includes(role))) {
    return (
      <Page title="Você não tem acesso a esta página">
        <p className="text-slate-700">Ela é só para quem cuida do conteúdo do DevQuest.</p>
        <TextLink to="/inicio">Voltar ao início</TextLink>
      </Page>
    );
  }
  return <Outlet />;
}
