import { useNavigate } from "react-router";
import { count, LEVEL_NAMES } from "../catalog/catalog.ts";
import { ButtonLink, TextLink } from "../ui/Button.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Notice } from "../ui/Notice.tsx";
import { useAdminAreas, useAdminPaths, usePermissions } from "./panel.ts";
import { ItemRow, PanelFrame } from "./PanelFrame.tsx";
import { PathForm } from "./PathForm.tsx";

/** Entrada do painel. O editor de lições chega na parte 4. */
export function PathsPage() {
  const { canEdit } = usePermissions();
  const { data: areas } = useAdminAreas();
  const query = useAdminPaths();
  return (
    <PanelFrame title="Painel">
      <h2 className="text-xl font-bold">Trilhas</h2>
      {canEdit && <ButtonLink to="/painel/trilhas/nova">Nova trilha</ButtonLink>}
      <Loaded query={query}>
        {(paths) =>
          paths.length === 0 ? (
            <p>Ainda não há trilhas.</p>
          ) : (
            <ul className="divide-y divide-line">
              {paths.map((path) => (
                <ItemRow
                  key={path.id}
                  to={`/painel/trilhas/${path.id}`}
                  title={path.title}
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
            </ul>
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
    <PanelFrame title="Nova trilha">
      <p>
        <TextLink to="/painel">Voltar às trilhas</TextLink>
      </p>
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
                <PathForm
                  areas={allAreas}
                  paths={allPaths}
                  onSaved={(path) => void navigate(`/painel/trilhas/${path.id}`)}
                />
              )}
            </Loaded>
          )
        }
      </Loaded>
    </PanelFrame>
  );
}
