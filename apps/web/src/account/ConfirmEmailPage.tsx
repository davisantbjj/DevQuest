import { useMutation } from "@tanstack/react-query";
import { useLocation } from "react-router";
import { api, ApiError, unwrap } from "../api.ts";
import { Button, ButtonLink } from "../ui/Button.tsx";
import { Notice } from "../ui/Notice.tsx";
import { AuthPage } from "./AuthPage.tsx";
import { ResendForm } from "./ResendConfirmation.tsx";

/**
 * O link do e-mail traz o token depois do #. A confirmação espera um clique: programas que abrem os links
 * de um e-mail para procurar vírus gastariam o token antes da pessoa.
 */
export function ConfirmEmailPage() {
  const token = useLocation().hash.slice(1);
  const { mutate, error, isPending, isSuccess } = useMutation({
    mutationFn: () => unwrap(api.POST("/auth/verify-email", { body: { token } })),
  });

  if (isSuccess) {
    return (
      <AuthPage title="E-mail confirmado">
        <p>Sua conta está ativa. Agora é só entrar.</p>
        <ButtonLink to="/entrar">Entrar</ButtonLink>
      </AuthPage>
    );
  }

  if (!token || (error instanceof ApiError && ["TOKEN_INVALID", "VALIDATION_FAILED"].includes(error.code))) {
    return (
      <AuthPage title="Este link não vale mais">
        <p>Ele venceu, já foi usado ou veio incompleto. Se você já confirmou o e-mail, é só entrar.</p>
        <ButtonLink to="/entrar" variant="secondary">
          Entrar
        </ButtonLink>
        <h2 className="text-xl font-semibold">Pedir outro link</h2>
        <ResendForm />
      </AuthPage>
    );
  }

  return (
    <AuthPage title="Confirmar e-mail">
      <p>Falta um passo para ativar sua conta.</p>
      {error && <Notice tone="error">{error.message}</Notice>}
      <Button pending={isPending} onClick={() => mutate()}>
        {isPending ? "Confirmando…" : "Confirmar meu e-mail"}
      </Button>
    </AuthPage>
  );
}
