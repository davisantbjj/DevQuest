import { useNavigate, useParams } from "react-router";
import { NotFoundPage } from "../NotFoundPage.tsx";
import { Button, ButtonLink, TextLink } from "../ui/Button.tsx";
import { SelectField } from "../ui/fields.tsx";
import { fieldError, Form } from "../ui/Form.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { type AdminArea, type Status, STATUS_OPTIONS, useAdminAreas, usePermissions, useSaveArea } from "./panel.ts";
import { ItemRow, PanelFrame } from "./PanelFrame.tsx";
import { titleValues } from "./slug.ts";
import { TitleFields } from "./TitleFields.tsx";

export function AreasPage() {
  const { canEdit } = usePermissions();
  const query = useAdminAreas();
  return (
    <PanelFrame title="Áreas">
      <p>Uma área agrupa trilhas do mesmo assunto. As trilhas só aparecem no catálogo se a área estiver publicada.</p>
      {canEdit && <ButtonLink to="/painel/areas/nova">Nova área</ButtonLink>}
      <Loaded query={query}>
        {(areas) =>
          areas.length === 0 ? (
            <p>Ainda não há áreas.</p>
          ) : (
            <ul className="divide-y divide-line">
              {areas.map((area) => (
                <ItemRow
                  key={area.id}
                  to={`/painel/areas/${area.id}`}
                  title={area.title}
                  status={area.status}
                  detail={area.slug}
                />
              ))}
            </ul>
          )
        }
      </Loaded>
    </PanelFrame>
  );
}

export function AreaPage() {
  const { id } = useParams();
  const areas = useAdminAreas();
  const area = areas.data?.find((item) => item.id === id);
  if (id && areas.data && !area) return <NotFoundPage />;
  return (
    <PanelFrame title={id ? (area?.title ?? "Área") : "Nova área"}>
      <p>
        <TextLink to="/painel/areas">Voltar às áreas</TextLink>
      </p>
      {id ? <Loaded query={areas}>{() => <AreaForm area={area} />}</Loaded> : <AreaForm />}
    </PanelFrame>
  );
}

function AreaForm({ area }: { area?: AdminArea }) {
  const { canEdit } = usePermissions();
  const navigate = useNavigate();
  const { mutate, error, isPending } = useSaveArea(area?.id);
  return (
    <div className="max-w-xl">
      <Form
        error={error}
        pending={isPending}
        onSubmit={(data) =>
          mutate(
            { ...titleValues(data), status: data.get("status") as Status },
            { onSuccess: () => void navigate("/painel/areas") },
          )
        }
      >
        <TitleFields item={area} address="/trilhas?area=" error={error} />
        <SelectField
          label="Situação"
          name="status"
          defaultValue={area?.status ?? "DRAFT"}
          options={STATUS_OPTIONS}
          error={fieldError(error, "status")}
        />
        {canEdit && (
          <Button type="submit" pending={isPending}>
            {isPending ? "Salvando…" : "Salvar área"}
          </Button>
        )}
      </Form>
    </div>
  );
}
