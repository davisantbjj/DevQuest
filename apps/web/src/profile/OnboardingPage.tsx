import { Outlet, useNavigate } from "react-router";
import { LogoutButton } from "../session/LogoutButton.tsx";
import { useSession } from "../session/session.ts";
import { Button } from "../ui/Button.tsx";
import { Form } from "../ui/Form.tsx";
import { AuthPage } from "../account/AuthPage.tsx";
import { StudyFields } from "./StudyFields.tsx";
import { useSaveProfile } from "./useSaveProfile.ts";

/** Mostra a configuração inicial no lugar da página pedida, uma vez só. O painel não passa por aqui. */
export function RequireProfile() {
  const user = useSession().data?.user;
  return user && !user.profile ? <OnboardingPage name={user.name} /> : <Outlet />;
}

function OnboardingPage({ name }: { name: string }) {
  const navigate = useNavigate();
  const { mutate, error, isPending } = useSaveProfile(({ startingPoint }) => {
    if (startingPoint === "LEVEL_ASSESSMENT") void navigate("/nivelamento", { replace: true });
  });
  return (
    <AuthPage title={`Boas-vindas, ${name.split(" ")[0]}!`} actions={<LogoutButton />}>
      <p>Conte um pouco sobre você para o DevQuest saber por onde começar. Dá para mudar tudo depois, no perfil.</p>
      <Form error={error} pending={isPending} onSubmit={mutate}>
        <StudyFields profile={null} error={error} />
        <Button type="submit" pending={isPending}>
          {isPending ? "Salvando…" : "Começar"}
        </Button>
      </Form>
    </AuthPage>
  );
}
