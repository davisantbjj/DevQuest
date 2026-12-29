import { LogoutButton } from "./session/LogoutButton.tsx";
import { type Profile, STAFF, useSession } from "./session/session.ts";
import { TextLink } from "./ui/Button.tsx";
import { Page } from "./ui/Page.tsx";

/** Enquanto as trilhas e o nivelamento não existem, diz o que vai aparecer para cada escolha. */
const NEXT_STEP: Record<Profile["startingPoint"], string> = {
  FROM_SCRATCH: "Você vai começar do zero. As trilhas ainda estão sendo construídas, e a primeira vai aparecer aqui.",
  LEVEL_ASSESSMENT:
    "Você quer descobrir seu nível. O teste ainda está sendo construído e vai aparecer aqui quando ficar pronto.",
  CHOOSE_PATHS: "Você quer escolher as trilhas. Elas ainda estão sendo construídas e vão aparecer aqui.",
};

/** Início do aluno. As trilhas entram aqui a partir da parte 3. */
export function StartPage() {
  const user = useSession().data?.user;
  if (!user) return null;
  return (
    <Page title={`Olá, ${user.name.split(" ")[0]}!`} actions={<LogoutButton />}>
      <p>{user.profile && NEXT_STEP[user.profile.startingPoint]}</p>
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
