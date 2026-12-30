import { useNavigate, useParams } from "react-router";
import { NotFoundPage } from "../NotFoundPage.tsx";
import { Button, ButtonLink } from "../ui/Button.tsx";
import { CARD } from "../ui/Card.tsx";
import { SelectField } from "../ui/fields.tsx";
import { fieldError, Form } from "../ui/Form.tsx";
import { Empty } from "../ui/Empty.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { type AdminArea, type Status, STATUS_OPTIONS, useAdminAreas, usePermissions, useSaveArea } from "./panel.ts";
import { ItemList, ItemRow, PanelFrame } from "./PanelFrame.tsx";
import { titleValues } from "./slug.ts";
import { TitleFields } from "./TitleFields.tsx";

export function AreasPage() {
  const { canEdit } = usePermissions();
  const query = useAdminAreas();
  return (
    <PanelFrame
      title="Áreas"
      lead="Uma área agrupa trilhas do mesmo assunto. As trilhas só aparecem no catálogo se a área estiver publicada."
      actions={canEdit && <ButtonLink to="/painel/areas/nova">Nova área</ButtonLink>}
    >
      <Loaded query={query}>
        {(areas) =>
          areas.length === 0 ? (
            <Empty>Ainda não há áreas.</Empty>
          ) : (
            <ItemList>
              {areas.map((area) => (
                <ItemRow
                  key={area.id}
                  to={`/painel/areas/${area.id}`}
                  title={area.title}
                  status={area.status}
                  detail={area.slug}
                />
              ))}
            </ItemList>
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
    <PanelFrame
      title={id ? (area?.title ?? "Área") : "Nova área"}
      back={{ to: "/painel/areas", label: "Voltar às áreas" }}
    >
      {id ? <Loaded query={areas}>{() => <AreaForm area={area} />}</Loaded> : <AreaForm />}
    </PanelFrame>
  );
}

function AreaForm({ area }: { area?: AdminArea }) {
  const { canEdit } = usePermissions();
  const navigate = useNavigate();
  const { mutate, error, isPending } = useSaveArea(area?.id);
  return (
    <div className={`max-w-2xl p-5 sm:p-6 ${CARD}`}>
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
