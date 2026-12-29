import type { UseQueryResult } from "@tanstack/react-query";
import type { ReactNode } from "react";
import { Button } from "./Button.tsx";
import { Notice } from "./Notice.tsx";

/** Mostra a espera e o erro de uma consulta e, quando os dados chegam, o conteúdo. */
export function Loaded<T>({ query, children }: { query: UseQueryResult<T>; children: (data: T) => ReactNode }) {
  if (query.data !== undefined) return children(query.data);
  if (!query.error) return <p className="text-muted">Carregando…</p>;
  return (
    <Notice tone="error">
      <p>{query.error.message}</p>
      <Button variant="secondary" onClick={() => void query.refetch()}>
        Tentar de novo
      </Button>
    </Notice>
  );
}
