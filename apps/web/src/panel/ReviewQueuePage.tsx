import { Empty } from "../ui/Empty.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { useReviewQueue } from "./lessons.ts";
import { ItemList, ItemRow, PanelFrame } from "./PanelFrame.tsx";

const DATE = new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeStyle: "short" });

export function ReviewQueuePage() {
  const query = useReviewQueue();
  return (
    <PanelFrame
      title="Revisão"
      lead="Cada lição passa por duas revisões: a técnica confere se está certa, e a pedagógica, se ensina bem. Depois de aprovada, um administrador a publica."
    >
      <Loaded query={query}>
        {(items) =>
          items.length === 0 ? (
            <Empty>Nenhuma lição espera revisão ou publicação.</Empty>
          ) : (
            <ItemList>
              {items.map((item) => (
                <ItemRow
                  key={item.id}
                  to={`/painel/licoes/${item.id}`}
                  title={item.title}
                  status={item.status}
                  detail={`${item.pathTitle} · versão ${item.version}, de ${item.authorName} · desde ${DATE.format(new Date(item.updatedAt))}`}
                />
              ))}
            </ItemList>
          )
        }
      </Loaded>
    </PanelFrame>
  );
}
