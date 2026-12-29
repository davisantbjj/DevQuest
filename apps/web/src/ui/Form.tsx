import { type ReactNode, useEffect, useRef } from "react";
import { ApiError } from "../api.ts";
import { Notice } from "./Notice.tsx";

type FormProps = {
  error: Error | null;
  pending: boolean;
  onSubmit: (data: FormData) => void;
  children: ReactNode;
};

/**
 * Formulário validado pela API, que é a única dona das regras. Os erros de campo aparecem junto de cada
 * campo (com fieldError) e os demais aparecem aqui. Depois de um erro, o foco vai para o primeiro campo errado.
 */
export function Form({ error, pending, onSubmit, children }: FormProps) {
  const form = useRef<HTMLFormElement>(null);

  useEffect(() => {
    if (error) form.current?.querySelector<HTMLElement>("[aria-invalid=true]")?.focus();
  }, [error]);

  return (
    <form
      ref={form}
      noValidate
      className="space-y-5"
      onSubmit={(event) => {
        event.preventDefault();
        if (!pending) onSubmit(new FormData(event.currentTarget));
      }}
    >
      {error && !hasFieldErrors(error) && <Notice tone="error">{error.message}</Notice>}
      {children}
    </form>
  );
}

function hasFieldErrors(error: Error): boolean {
  return error instanceof ApiError && Object.keys(error.fields).length > 0;
}

export function fieldError(error: Error | null, field: string): string | undefined {
  return error instanceof ApiError ? error.fields[field] : undefined;
}
