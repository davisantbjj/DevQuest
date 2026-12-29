import { type Level, LEVEL_NAMES } from "../catalog/catalog.ts";
import { Button } from "../ui/Button.tsx";
import { CheckboxGroup, SelectField } from "../ui/fields.tsx";
import { fieldError, Form } from "../ui/Form.tsx";
import { Notice } from "../ui/Notice.tsx";
import { type AdminArea, type AdminPath, usePermissions, useSavePath } from "./panel.ts";
import { titleValues } from "./slug.ts";
import { TitleFields } from "./TitleFields.tsx";

type PathFormProps = {
  path?: AdminPath;
  areas: AdminArea[];
  paths: AdminPath[];
  onSaved?: (path: AdminPath) => void;
};

export function PathForm({ path, areas, paths, onSaved }: PathFormProps) {
  const { canEdit } = usePermissions();
  const { mutate, error, isPending, isSuccess } = useSavePath(path?.id);
  const others = paths.filter((other) => other.id !== path?.id);
  return (
    <div className="max-w-xl">
      <Form
        error={error}
        pending={isPending}
        onSubmit={(data) =>
          mutate(
            {
              ...titleValues(data),
              areaId: String(data.get("areaId")),
              difficulty: data.get("difficulty") as Level,
              prerequisitePathIds: data.getAll("prerequisites").map(String),
            },
            { onSuccess: onSaved },
          )
        }
      >
        <TitleFields item={path} address="/trilhas/" error={error} />
        <SelectField
          label="Área"
          name="areaId"
          defaultValue={path?.areaId}
          options={areas.map((area) => ({ value: area.id, label: area.title }))}
          error={fieldError(error, "areaId")}
        />
        <SelectField
          label="Nível"
          name="difficulty"
          defaultValue={path?.difficulty ?? "BEGINNER"}
          options={Object.entries(LEVEL_NAMES).map(([value, label]) => ({ value, label }))}
          error={fieldError(error, "difficulty")}
        />
        {others.length > 0 && (
          <CheckboxGroup
            legend="Pré-requisitos"
            hint="Trilhas recomendadas antes desta. O aluno recebe um aviso, mas pode começar mesmo assim."
            name="prerequisites"
            options={others.map((other) => ({ value: other.id, label: other.title }))}
            defaultValues={path?.prerequisitePathIds}
          />
        )}
        {canEdit && (
          <Button type="submit" pending={isPending}>
            {isPending ? "Salvando…" : path ? "Salvar dados" : "Criar trilha"}
          </Button>
        )}
        {isSuccess && path && <Notice tone="success">Dados salvos.</Notice>}
      </Form>
    </div>
  );
}
