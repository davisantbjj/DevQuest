import { useMutation } from "@tanstack/react-query";
import { api, unwrap } from "../api.ts";
import { Button } from "../ui/Button.tsx";
import { TextField } from "../ui/fields.tsx";
import { fieldError, Form } from "../ui/Form.tsx";
import { Notice } from "../ui/Notice.tsx";

function useResend() {
  return useMutation({
    mutationFn: (email: string) => unwrap(api.POST("/auth/verification-emails", { body: { email } })),
  });
}

/** O texto não afirma que a conta existe, porque a API também não conta. */
const SENT = "Se houver um cadastro esperando confirmação, o novo link chega em instantes.";

/** Pede outro link para um e-mail já conhecido. */
export function ResendButton({ email }: { email: string }) {
  const { mutate, error, isPending, isSuccess } = useResend();
  return (
    <div className="space-y-4">
      <Button variant="secondary" pending={isPending} onClick={() => mutate(email)}>
        {isPending ? "Enviando…" : "Enviar outro link"}
      </Button>
      {isSuccess && <Notice tone="success">{SENT}</Notice>}
      {error && <Notice tone="error">{error.message}</Notice>}
    </div>
  );
}

/** Pede outro link perguntando o e-mail. */
export function ResendForm() {
  const { mutate, error, isPending, isSuccess } = useResend();
  if (isSuccess) return <Notice tone="success">{SENT}</Notice>;
  return (
    <Form error={error} pending={isPending} onSubmit={(data) => mutate(String(data.get("email")))}>
      <TextField label="E-mail" name="email" type="email" autoComplete="email" error={fieldError(error, "email")} />
      <Button type="submit" pending={isPending}>
        {isPending ? "Enviando…" : "Enviar outro link"}
      </Button>
    </Form>
  );
}
