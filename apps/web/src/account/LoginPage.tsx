import { Navigate, useLocation, useSearchParams } from "react-router";
import { ApiError } from "../api.ts";
import type { LoginState } from "../session/RequireSession.tsx";
import { useLogin, useSession } from "../session/session.ts";
import { Button, TextLink } from "../ui/Button.tsx";
import { PasswordField, TextField } from "../ui/fields.tsx";
import { fieldError, Form } from "../ui/Form.tsx";
import { Notice } from "../ui/Notice.tsx";
import { AuthPage } from "./AuthPage.tsx";
import { GoogleButton, googleFailure } from "./GoogleButton.tsx";
import { ResendButton } from "./ResendConfirmation.tsx";

export function LoginPage() {
  const state = useLocation().state as LoginState;
  const googleError = googleFailure(useSearchParams()[0].get("erro"));
  const { data: session } = useSession();
  const { mutate, error, isPending, variables } = useLogin();

  if (session?.user) return <Navigate to={state?.from ?? "/inicio"} replace />;

  const unverified = error instanceof ApiError && error.code === "EMAIL_NOT_VERIFIED";
  return (
    <AuthPage title="Entrar">
      {state?.expired && !error && <Notice>Sua sessão terminou. Entre de novo para continuar.</Notice>}
      {googleError && !error && <Notice tone="error">{googleError}</Notice>}
      <GoogleButton />
      <Form
        error={error}
        pending={isPending}
        onSubmit={(data) => mutate({ email: String(data.get("email")), password: String(data.get("password")) })}
      >
        <TextField
          label="E-mail"
          name="email"
          type="email"
          autoComplete="username"
          error={fieldError(error, "email")}
        />
        <PasswordField
          label="Senha"
          name="password"
          autoComplete="current-password"
          error={fieldError(error, "password")}
        />
        <Button type="submit" pending={isPending}>
          {isPending ? "Entrando…" : "Entrar"}
        </Button>
      </Form>
      {unverified && variables && <ResendButton email={variables.email} />}
      <p>
        <TextLink to="/recuperar-senha">Esqueci minha senha</TextLink>
      </p>
      <p>
        Ainda não tem conta? <TextLink to="/cadastro">Criar conta</TextLink>
      </p>
    </AuthPage>
  );
}
