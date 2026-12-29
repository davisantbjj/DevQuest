import { Loaded } from "../ui/Loaded.tsx";
import { useReviewQueue } from "./lessons.ts";
import { ItemRow, PanelFrame } from "./PanelFrame.tsx";

const DATE = new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeStyle: "short" });

export function ReviewQueuePage() {
  const query = useReviewQueue();
  return (
    <PanelFrame title="Revisão">
      <p>
        Cada lição passa por duas revisões: a técnica confere se está certa, e a pedagógica, se ensina bem. Depois de
        aprovada, um administrador a publica.
      </p>
      <Loaded query={query}>
        {(items) =>
          items.length === 0 ? (
            <p>Nenhuma lição espera revisão ou publicação.</p>
          ) : (
            <ul className="divide-y divide-line">
              {items.map((item) => (
                <ItemRow
                  key={item.id}
                  to={`/painel/licoes/${item.id}`}
                  title={item.title}
                  status={item.status}
                  detail={`${item.pathTitle} · versão ${item.version}, de ${item.authorName} · desde ${DATE.format(new Date(item.updatedAt))}`}
                />
              ))}
            </ul>
          )
        }
      </Loaded>
    </PanelFrame>
  );
}
