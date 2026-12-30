import { useMutation, useQueryClient } from "@tanstack/react-query";
import { api, unwrap } from "../api.ts";
import { LogoutButton } from "../session/LogoutButton.tsx";
import { type Me, SESSION_KEY } from "../session/session.ts";
import { Button, TextLink } from "../ui/Button.tsx";
import { Form } from "../ui/Form.tsx";
import { AuthPage } from "../account/AuthPage.tsx";
import { LegalLink } from "./LegalLink.tsx";
import { CURRENT_CONSENTS } from "./versions.ts";

/** Aparece no lugar da página pedida até a pessoa aceitar: no primeiro acesso pelo Google e quando os textos mudam. */
export function AcceptTermsPage({ user }: { user: Me }) {
  const client = useQueryClient();
  const { mutate, error, isPending } = useMutation({
    mutationFn: () => unwrap(api.POST("/me/consents", { body: { consents: CURRENT_CONSENTS } })),
    onSuccess: () => client.invalidateQueries({ queryKey: SESSION_KEY }),
  });
  // Quem nunca aceitou nada tem os dois documentos pendentes e ainda não fez a configuração inicial.
  const firstTime = user.pendingConsents.length === CURRENT_CONSENTS.length && !user.profile;

  return (
    <AuthPage title={firstTime ? "Antes de começar" : "Os termos mudaram"} actions={<LogoutButton />}>
      <p>
        {firstTime ? "Leia" : "Publicamos uma nova versão. Leia"} os <LegalLink to="/termos">termos de uso</LegalLink> e
        a <LegalLink to="/privacidade">política de privacidade</LegalLink>. Para usar o DevQuest, você precisa aceitar
        os dois.
      </p>
      <Form error={error} pending={isPending} onSubmit={() => mutate()}>
        <Button type="submit" pending={isPending}>
          {isPending ? "Salvando…" : "Li e aceito"}
        </Button>
      </Form>
      <p>
        Não quer aceitar? <TextLink to="/meus-dados">Baixe seus dados ou exclua sua conta</TextLink>.
      </p>
    </AuthPage>
  );
}
