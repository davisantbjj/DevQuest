import { LogoutButton } from "./session/LogoutButton.tsx";
import { type Profile, STAFF, useSession } from "./session/session.ts";
import { ButtonLink, TextLink } from "./ui/Button.tsx";
import { Page } from "./ui/Page.tsx";

/** Enquanto as lições e o nivelamento não existem, diz o que vai aparecer para cada escolha. */
const NEXT_STEP: Record<Profile["startingPoint"], string> = {
  FROM_SCRATCH: "Você vai começar do zero. As lições ainda estão sendo construídas, mas já dá para conhecer as trilhas.",
  LEVEL_ASSESSMENT:
    "Você quer descobrir seu nível. O teste ainda está sendo construído, mas já dá para conhecer as trilhas.",
  CHOOSE_PATHS: "Você quer escolher as trilhas. As lições ainda estão sendo construídas, mas já dá para conhecer cada uma.",
};

/** Início do aluno. O próximo passo de verdade entra na parte 6. */
export function StartPage() {
  const user = useSession().data?.user;
  if (!user) return null;
  return (
    <Page title={`Olá, ${user.name.split(" ")[0]}!`} actions={<LogoutButton />}>
      <p>{user.profile && NEXT_STEP[user.profile.startingPoint]}</p>
      <ButtonLink to="/trilhas">Ver as trilhas</ButtonLink>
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
