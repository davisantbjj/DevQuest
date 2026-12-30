import { useMutation } from "@tanstack/react-query";
import { api, unwrap } from "../api.ts";
import { Button, TextLink } from "../ui/Button.tsx";
import { TextField } from "../ui/fields.tsx";
import { fieldError, Form } from "../ui/Form.tsx";
import { AuthPage } from "./AuthPage.tsx";

export function ForgotPasswordPage() {
  const { mutate, error, isPending, isSuccess, variables, reset } = useMutation({
    mutationFn: (email: string) => unwrap(api.POST("/auth/password-reset-requests", { body: { email } })),
  });

  if (isSuccess) {
    return (
      <AuthPage title="Confira seu e-mail">
        {/* Não afirma que a conta existe, porque a API também não conta. */}
        <p>
          Se houver uma conta com <strong className="break-words">{variables.trim()}</strong>, o link para criar uma
          nova senha chega em instantes. Ele vale por 30 minutos.
        </p>
        <p className="text-muted">Não chegou? Veja a caixa de spam ou peça outro.</p>
        <Button variant="secondary" onClick={reset}>
          Pedir de novo
        </Button>
      </AuthPage>
    );
  }

  return (
    <AuthPage title="Recuperar senha">
      <p>Digite o e-mail da sua conta. Vamos enviar um link para você criar uma nova senha.</p>
      <Form error={error} pending={isPending} onSubmit={(data) => mutate(String(data.get("email")))}>
        <TextField
          label="E-mail"
          name="email"
          type="email"
          autoComplete="username"
          error={fieldError(error, "email")}
        />
        <Button type="submit" pending={isPending}>
          {isPending ? "Enviando…" : "Enviar link"}
        </Button>
      </Form>
      <p>
        Lembrou? <TextLink to="/entrar">Entrar</TextLink>
      </p>
    </AuthPage>
  );
}
