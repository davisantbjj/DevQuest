import { useQuery } from "@tanstack/react-query";
import { Button } from "../ui/Button.tsx";
import { CARD } from "../ui/Card.tsx";
import { fetchHealth } from "./health.ts";

type State = "ok" | "down" | "unknown";

const LABELS: Record<State, string> = {
  ok: "Respondendo",
  down: "Sem resposta",
  unknown: "Sem informação",
};

const DOTS: Record<State, string> = {
  ok: "bg-success",
  down: "bg-danger",
  unknown: "bg-field",
};

function StatusRow({ name, state }: { name: string; state: State }) {
  return (
    <div className="flex items-center justify-between gap-4 py-3">
      <dt className="font-medium">{name}</dt>
      <dd className="flex items-center gap-2 text-muted">
        <span aria-hidden="true" className={`size-2.5 rounded-full ${DOTS[state]}`} />
        {LABELS[state]}
      </dd>
    </div>
  );
}

export function SystemStatus() {
  const { data, isFetching, refetch } = useQuery({
    queryKey: ["health"],
    queryFn: ({ signal }) => fetchHealth(signal),
  });

  return (
    <section aria-labelledby="status-title" className={`p-6 ${CARD}`}>
      <h2 id="status-title" className="text-lg font-semibold">
        Situação do sistema
      </h2>
      <div aria-live="polite" className="mt-2">
        {data ? (
          <dl className="divide-y divide-line">
            <StatusRow name="API" state={data.api ? "ok" : "down"} />
            {/* Sem a API não dá para saber do banco. */}
            <StatusRow name="Banco de dados" state={!data.api ? "unknown" : data.database ? "ok" : "down"} />
          </dl>
        ) : (
          <p className="py-3 text-muted">Verificando…</p>
        )}
      </div>
      <div className="mt-4">
        <Button variant="secondary" pending={isFetching} onClick={() => void refetch()}>
          Verificar de novo
        </Button>
      </div>
    </section>
  );
}
