import { useParams } from "react-router";
import { isNotFound } from "../catalog/catalog.ts";
import { NotFoundPage } from "../NotFoundPage.tsx";
import { Button, TextLink } from "../ui/Button.tsx";
import { CARD } from "../ui/Card.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Notice } from "../ui/Notice.tsx";
import {
  type AdminArea,
  type AdminPath,
  type Status,
  useAdminAreas,
  useAdminPath,
  useAdminPaths,
  usePermissions,
  useSetPathStatus,
} from "./panel.ts";
import { PanelFrame, StatusBadge } from "./PanelFrame.tsx";
import { PathForm } from "./PathForm.tsx";
import { PathTreeEditor } from "./PathTreeEditor.tsx";

export function PathEditorPage() {
  const { id = "" } = useParams();
  const path = useAdminPath(id);
  const areas = useAdminAreas();
  const paths = useAdminPaths();
  if (isNotFound(path.error)) return <NotFoundPage />;
  return (
    <PanelFrame title={path.data?.title ?? "Trilha"} back={{ to: "/painel", label: "Voltar às trilhas" }}>
      <Loaded query={path}>
        {(data) => (
          <Loaded query={areas}>
            {(allAreas) => (
              <>
                <PathStatus path={data} area={allAreas.find((area) => area.id === data.areaId)} />
                <div className="grid items-start gap-6 xl:grid-cols-[3fr_2fr] xl:gap-8">
                  <PathTreeEditor path={data} />
                  <section aria-labelledby="details-title" className={`min-w-0 space-y-5 p-5 sm:p-6 ${CARD}`}>
                    <h2 id="details-title" className="text-xl font-bold">
                      Dados da trilha
                    </h2>
                    <Loaded query={paths}>
                      {(allPaths) => <PathForm path={data} areas={allAreas} paths={allPaths} />}
                    </Loaded>
                  </section>
                </div>
              </>
            )}
          </Loaded>
        )}
      </Loaded>
    </PanelFrame>
  );
}

const ACTIONS: { status: Status; label: string }[] = [
  { status: "PUBLISHED", label: "Publicar" },
  { status: "DRAFT", label: "Voltar para rascunho" },
  { status: "ARCHIVED", label: "Arquivar" },
];

function PathStatus({ path, area }: { path: AdminPath; area?: AdminArea }) {
  const { canPublish } = usePermissions();
  const { mutate, error, isPending } = useSetPathStatus(path.id);
  const published = path.status === "PUBLISHED";
  return (
    <section aria-label="Situação" className="space-y-4">
      <div className="flex flex-wrap items-center gap-3">
        <StatusBadge status={path.status} />
        {canPublish &&
          ACTIONS.filter((action) => action.status !== path.status).map((action) => (
            <Button key={action.status} variant="secondary" pending={isPending} onClick={() => mutate(action.status)}>
              {action.label}
            </Button>
          ))}
        {published && area?.status === "PUBLISHED" && (
          <TextLink to={`/trilhas/${path.slug}`}>Ver como visitante</TextLink>
        )}
      </div>
      {!canPublish && !published && <p className="text-muted">Só um administrador pode publicar a trilha.</p>}
      {published && area && area.status !== "PUBLISHED" && (
        <Notice>
          <p>
            A trilha ainda não aparece no catálogo, porque a área{" "}
            <TextLink to={`/painel/areas/${area.id}`}>{area.title}</TextLink> não está publicada.
          </p>
        </Notice>
      )}
      {error && <Notice tone="error">{error.message}</Notice>}
    </section>
  );
}
