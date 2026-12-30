import { useState } from "react";
import { useNavigate, useParams } from "react-router";
import { count } from "../catalog/catalog.ts";
import { NotFoundPage } from "../NotFoundPage.tsx";
import { Button, ButtonLink } from "../ui/Button.tsx";
import { CARD } from "../ui/Card.tsx";
import { SelectField } from "../ui/fields.tsx";
import { fieldError, Form } from "../ui/Form.tsx";
import { Empty } from "../ui/Empty.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { SmallButton } from "../ui/SmallButton.tsx";
import {
  type AdminJourney,
  type AdminPath,
  type Status,
  STATUS_NAMES,
  STATUS_OPTIONS,
  useAdminJourneys,
  useAdminPaths,
  usePermissions,
  useSaveJourney,
} from "./panel.ts";
import { ItemList, ItemRow, PanelFrame } from "./PanelFrame.tsx";
import { titleValues } from "./slug.ts";
import { TitleFields } from "./TitleFields.tsx";
import { move } from "../move.ts";

export function JourneysPage() {
  const { canEdit } = usePermissions();
  const query = useAdminJourneys();
  return (
    <PanelFrame
      title="Jornadas"
      lead="Uma jornada põe trilhas em ordem, para quem quer um caminho pronto. Uma trilha pode estar em várias."
      actions={canEdit && <ButtonLink to="/painel/jornadas/nova">Nova jornada</ButtonLink>}
    >
      <Loaded query={query}>
        {(journeys) =>
          journeys.length === 0 ? (
            <Empty>Ainda não há jornadas.</Empty>
          ) : (
            <ItemList>
              {journeys.map((journey) => (
                <ItemRow
                  key={journey.id}
                  to={`/painel/jornadas/${journey.id}`}
                  title={journey.title}
                  status={journey.status}
                  detail={count(journey.pathIds.length, "trilha", "trilhas")}
                />
              ))}
            </ItemList>
          )
        }
      </Loaded>
    </PanelFrame>
  );
}

export function JourneyFormPage() {
  const { id } = useParams();
  const journeys = useAdminJourneys();
  const paths = useAdminPaths();
  const journey = journeys.data?.find((item) => item.id === id);
  if (id && journeys.data && !journey) return <NotFoundPage />;
  return (
    <PanelFrame
      title={id ? (journey?.title ?? "Jornada") : "Nova jornada"}
      back={{ to: "/painel/jornadas", label: "Voltar às jornadas" }}
    >
      <Loaded query={journeys}>
        {() => <Loaded query={paths}>{(all) => <JourneyForm journey={journey} paths={all} />}</Loaded>}
      </Loaded>
    </PanelFrame>
  );
}

function JourneyForm({ journey, paths }: { journey?: AdminJourney; paths: AdminPath[] }) {
  const { canEdit } = usePermissions();
  const navigate = useNavigate();
  const [pathIds, setPathIds] = useState(journey?.pathIds ?? []);
  const { mutate, error, isPending } = useSaveJourney(journey?.id);
  return (
    <div className={`max-w-2xl p-5 sm:p-6 ${CARD}`}>
      <Form
        error={error}
        pending={isPending}
        onSubmit={(data) =>
          mutate(
            { ...titleValues(data), status: data.get("status") as Status, pathIds },
            { onSuccess: () => void navigate("/painel/jornadas") },
          )
        }
      >
        <TitleFields item={journey} address="/jornadas/" error={error} />
        <SelectField
          label="Situação"
          name="status"
          defaultValue={journey?.status ?? "DRAFT"}
          options={STATUS_OPTIONS}
          error={fieldError(error, "status")}
        />
        <PathOrder
          paths={paths}
          pathIds={pathIds}
          onChange={setPathIds}
          canEdit={canEdit}
          error={fieldError(error, "pathIds")}
        />
        {canEdit && (
          <Button type="submit" pending={isPending}>
            {isPending ? "Salvando…" : "Salvar jornada"}
          </Button>
        )}
      </Form>
    </div>
  );
}

type PathOrderProps = {
  paths: AdminPath[];
  pathIds: string[];
  onChange: (pathIds: string[]) => void;
  canEdit: boolean;
  error?: string;
};

function PathOrder({ paths, pathIds, onChange, canEdit, error }: PathOrderProps) {
  const byId = new Map(paths.map((path) => [path.id, path]));
  const available = paths.filter((path) => !pathIds.includes(path.id));
  return (
    <fieldset className="space-y-3">
      <legend className="pb-1.5 font-semibold">Trilhas, na ordem de estudo</legend>
      {pathIds.length === 0 && <p className="text-muted">Nenhuma trilha escolhida.</p>}
      <ol className="space-y-2">
        {pathIds.map((id, index) => {
          const path = byId.get(id);
          const title = path?.title ?? "Trilha";
          return (
            <li key={id} className="flex flex-wrap items-center gap-2 rounded-lg border border-line p-3">
              <span className="min-w-40 flex-1 break-words">
                {index + 1}. {title}
                {path && path.status !== "PUBLISHED" && (
                  <span className="block text-sm text-muted">
                    {STATUS_NAMES[path.status]}, não aparece para o aluno
                  </span>
                )}
              </span>
              {canEdit && (
                <>
                  <SmallButton
                    aria-label={`Mover ${title} para cima`}
                    inactive={index === 0}
                    onClick={() => onChange(move(pathIds, index, index - 1))}
                  >
                    ↑
                  </SmallButton>
                  <SmallButton
                    aria-label={`Mover ${title} para baixo`}
                    inactive={index === pathIds.length - 1}
                    onClick={() => onChange(move(pathIds, index, index + 1))}
                  >
                    ↓
                  </SmallButton>
                  <SmallButton
                    aria-label={`Tirar ${title}`}
                    onClick={() => onChange(pathIds.filter((other) => other !== id))}
                  >
                    Tirar
                  </SmallButton>
                </>
              )}
            </li>
          );
        })}
      </ol>
      {canEdit && available.length > 0 && (
        <SelectField
          label="Acrescentar trilha"
          value=""
          onChange={(event) => {
            if (event.target.value) onChange([...pathIds, event.target.value]);
          }}
          options={[
            { value: "", label: "Escolha uma trilha" },
            ...available.map((path) => ({ value: path.id, label: path.title })),
          ]}
        />
      )}
      {error && (
        <p role="alert" className="text-sm font-medium text-danger">
          {error}
        </p>
      )}
    </fieldset>
  );
}
