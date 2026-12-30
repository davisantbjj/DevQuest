import { useNavigate } from "react-router";
import { count, LEVEL_NAMES } from "../catalog/catalog.ts";
import { PathTile } from "../catalog/PathCard.tsx";
import { ButtonLink, TextLink } from "../ui/Button.tsx";
import { CARD } from "../ui/Card.tsx";
import { Empty } from "../ui/Empty.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Notice } from "../ui/Notice.tsx";
import { useAdminAreas, useAdminPaths, usePermissions } from "./panel.ts";
import { ItemList, ItemRow, PanelFrame } from "./PanelFrame.tsx";
import { PathForm } from "./PathForm.tsx";

/** Entrada do painel. */
export function PathsPage() {
  const { canEdit } = usePermissions();
  const { data: areas } = useAdminAreas();
  const query = useAdminPaths();
  return (
    <PanelFrame
      title="Painel"
      lead="As trilhas do DevQuest, no ar ou em preparo."
      actions={canEdit && <ButtonLink to="/painel/trilhas/nova">Nova trilha</ButtonLink>}
    >
      <Loaded query={query}>
        {(paths) =>
          paths.length === 0 ? (
            <Empty>Ainda não há trilhas.</Empty>
          ) : (
            <ItemList>
              {paths.map((path) => (
                <ItemRow
                  key={path.id}
                  to={`/painel/trilhas/${path.id}`}
                  title={path.title}
                  leading={<PathTile slug={path.slug} className="size-12 rounded-xl max-sm:hidden" />}
                  status={path.status}
                  detail={[
                    areas?.find((area) => area.id === path.areaId)?.title,
                    LEVEL_NAMES[path.difficulty],
                    count(path.modules.length, "módulo", "módulos"),
                  ]
                    .filter(Boolean)
                    .join(" · ")}
                />
              ))}
            </ItemList>
          )
        }
      </Loaded>
    </PanelFrame>
  );
}

export function NewPathPage() {
  const navigate = useNavigate();
  const areas = useAdminAreas();
  const paths = useAdminPaths();
  return (
    <PanelFrame title="Nova trilha" back={{ to: "/painel", label: "Voltar às trilhas" }}>
      <Loaded query={areas}>
        {(allAreas) =>
          allAreas.length === 0 ? (
            <Notice>
              <p>
                Toda trilha pertence a uma área. <TextLink to="/painel/areas/nova">Crie a primeira área</TextLink>.
              </p>
            </Notice>
          ) : (
            <Loaded query={paths}>
              {(allPaths) => (
                <div className={`max-w-2xl p-5 sm:p-6 ${CARD}`}>
                  <PathForm
                    areas={allAreas}
                    paths={allPaths}
                    onSaved={(path) => void navigate(`/painel/trilhas/${path.id}`)}
                  />
                </div>
              )}
            </Loaded>
          )
        }
      </Loaded>
    </PanelFrame>
  );
}
