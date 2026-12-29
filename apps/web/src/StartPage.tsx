import { LogoutButton } from "./session/LogoutButton.tsx";
import { STAFF, useSession } from "./session/session.ts";
import { TextLink } from "./ui/Button.tsx";
import { Page } from "./ui/Page.tsx";

/** Início do aluno. As trilhas entram aqui a partir da parte 3. */
export function StartPage() {
  const user = useSession().data?.user;
  if (!user) return null;
  return (
    <Page title={`Olá, ${user.name.split(" ")[0]}!`} actions={<LogoutButton />}>
      <p>Sua conta está pronta. As trilhas de estudo ainda estão sendo construídas e vão aparecer aqui.</p>
      {user.roles.some((role) => STAFF.includes(role)) && (
        <p>
          <TextLink to="/painel">Abrir o painel</TextLink>
        </p>
      )}
    </Page>
  );
}
