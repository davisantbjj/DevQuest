import { useMutation } from "@tanstack/react-query";
import { Link } from "react-router";
import { api, unwrap } from "../api.ts";
import { CURRENT_CONSENTS } from "../legal/versions.ts";
import { Button, TextLink } from "../ui/Button.tsx";
import { Checkbox, PasswordField, TextField } from "../ui/fields.tsx";
import { fieldError, Form } from "../ui/Form.tsx";
import { Page } from "../ui/Page.tsx";
import { ResendButton } from "./ResendConfirmation.tsx";

export function RegisterPage() {
  const { mutate, error, isPending, isSuccess, variables } = useMutation({
    mutationFn: async (data: FormData) => {
      const body = {
        name: String(data.get("name")),
        email: String(data.get("email")),
        password: String(data.get("password")),
        consents: data.has("consents") ? CURRENT_CONSENTS : [],
      };
      await unwrap(api.POST("/auth/register", { body }));
    },
  });

  if (isSuccess) {
    const email = String(variables.get("email")).trim();
    return (
      <Page title="Confira seu e-mail">
        <p>
          Enviamos uma mensagem para <strong className="break-words">{email}</strong>. Abra o link dela para ativar sua
          conta. Ele vale por 24 horas.
        </p>
        <p className="text-slate-700">Não chegou? Veja a caixa de spam ou peça outro link.</p>
        <ResendButton email={email} />
      </Page>
    );
  }

  return (
    <Page title="Criar conta">
      <Form error={error} pending={isPending} onSubmit={mutate}>
        <TextField label="Nome" name="name" autoComplete="name" error={fieldError(error, "name")} />
        <TextField
          label="E-mail"
          name="email"
          type="email"
          autoComplete="email"
          error={fieldError(error, "email")}
        />
        <PasswordField
          label="Senha"
          name="password"
          autoComplete="new-password"
          hint="Pelo menos 10 caracteres. Uma frase curta funciona bem."
          error={fieldError(error, "password")}
        />
        <Checkbox name="consents" error={fieldError(error, "consents")}>
          Li e aceito os <LegalLink to="/termos">termos de uso</LegalLink> e a{" "}
          <LegalLink to="/privacidade">política de privacidade</LegalLink>.
        </Checkbox>
        <Button type="submit" pending={isPending}>
          {isPending ? "Criando…" : "Criar conta"}
        </Button>
      </Form>
      <p>
        Já tem conta? <TextLink to="/entrar">Entrar</TextLink>
      </p>
    </Page>
  );
}

/** Abre em outra aba para não perder o que já foi digitado. */
function LegalLink({ to, children }: { to: string; children: string }) {
  return (
    <Link to={to} target="_blank" className="font-semibold text-teal-800 underline underline-offset-4">
      {children}
    </Link>
  );
}
