import { useQuery } from "@tanstack/react-query";
import { fetchHealth } from "./health.ts";

type State = "ok" | "down" | "unknown";

const LABELS: Record<State, string> = {
  ok: "Respondendo",
  down: "Sem resposta",
  unknown: "Sem informação",
};

const DOTS: Record<State, string> = {
  ok: "bg-teal-600",
  down: "bg-red-600",
  unknown: "bg-slate-400",
};

function StatusRow({ name, state }: { name: string; state: State }) {
  return (
    <div className="flex items-center justify-between gap-4 py-3">
      <dt className="font-medium">{name}</dt>
      <dd className="flex items-center gap-2 text-slate-700">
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
    <section aria-labelledby="status-title" className="rounded-2xl border border-slate-300 p-6">
      <h2 id="status-title" className="text-lg font-semibold">
        Situação do sistema
      </h2>
      <div aria-live="polite" className="mt-2">
        {data ? (
          <dl className="divide-y divide-slate-200">
            <StatusRow name="API" state={data.api ? "ok" : "down"} />
            {/* Sem a API não dá para saber do banco. */}
            <StatusRow name="Banco de dados" state={!data.api ? "unknown" : data.database ? "ok" : "down"} />
          </dl>
        ) : (
          <p className="py-3 text-slate-700">Verificando…</p>
        )}
      </div>
      <button
        type="button"
        onClick={() => void refetch()}
        aria-disabled={isFetching}
        className="mt-4 min-h-11 rounded-lg bg-teal-700 px-5 font-semibold text-white hover:bg-teal-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700 aria-disabled:opacity-70"
      >
        Verificar de novo
      </button>
    </section>
  );
}
