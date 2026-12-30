import { useMutation } from "@tanstack/react-query";
import { useLocation } from "react-router";
import { api, ApiError, unwrap } from "../api.ts";
import { useForgetSession } from "../session/session.ts";
import { Button, ButtonLink } from "../ui/Button.tsx";
import { PasswordField } from "../ui/fields.tsx";
import { fieldError, Form } from "../ui/Form.tsx";
import { AuthPage } from "./AuthPage.tsx";

/** O link do e-mail traz o token depois do #, como em ConfirmEmailPage. */
export function NewPasswordPage() {
  const token = useLocation().hash.slice(1);
  const forgetSession = useForgetSession();
  const { mutate, error, isPending, isSuccess } = useMutation({
    mutationFn: (newPassword: string) => unwrap(api.POST("/auth/password-resets", { body: { token, newPassword } })),
    // A API encerrou todas as sessões, inclusive a deste navegador.
    onSuccess: forgetSession,
  });

  if (isSuccess) {
    return (
      <AuthPage title="Senha trocada">
        <p>Por segurança, sua conta saiu de todos os aparelhos. Entre com a nova senha.</p>
        <ButtonLink to="/entrar">Entrar</ButtonLink>
      </AuthPage>
    );
  }

  const invalid = error instanceof ApiError && (error.code === "TOKEN_INVALID" || "token" in error.fields);
  if (!token || invalid) {
    return (
      <AuthPage title="Este link não vale mais">
        <p>Ele venceu, já foi usado ou veio incompleto.</p>
        <ButtonLink to="/recuperar-senha">Pedir outro link</ButtonLink>
      </AuthPage>
    );
  }

  return (
    <AuthPage title="Criar nova senha">
      <Form error={error} pending={isPending} onSubmit={(data) => mutate(String(data.get("newPassword")))}>
        <PasswordField
          label="Nova senha"
          name="newPassword"
          autoComplete="new-password"
          hint="Pelo menos 10 caracteres. Uma frase curta funciona bem."
          error={fieldError(error, "newPassword")}
        />
        <Button type="submit" pending={isPending}>
          {isPending ? "Salvando…" : "Salvar nova senha"}
        </Button>
      </Form>
    </AuthPage>
  );
}
