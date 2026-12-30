import { useState } from "react";
import { useNavigate, useParams } from "react-router";
import { NotFoundPage } from "../NotFoundPage.tsx";
import { Button, ButtonLink, TextLink } from "../ui/Button.tsx";
import { CARD } from "../ui/Card.tsx";
import { SelectField, TextField } from "../ui/fields.tsx";
import { fieldError, Form } from "../ui/Form.tsx";
import { Empty } from "../ui/Empty.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { type AdminArea, type Skill, useAdminAreas, usePermissions, useSaveSkill, useSkills } from "./panel.ts";
import { ItemList, ItemRow, PanelFrame } from "./PanelFrame.tsx";
import { toSlug } from "./slug.ts";

export function SkillsPage() {
  const { canEdit } = usePermissions();
  const query = useSkills();
  const areas = useAdminAreas().data ?? [];
  return (
    <PanelFrame
      title="Habilidades"
      lead="Uma habilidade é algo que o aluno aprende a fazer, como “Usar laços de repetição”. Ligadas às questões, elas mostram em que ele vai bem e o que precisa treinar."
      actions={canEdit && <ButtonLink to="/painel/habilidades/nova">Nova habilidade</ButtonLink>}
    >
      <Loaded query={query}>
        {(skills) =>
          skills.length === 0 ? (
            <Empty>Ainda não há habilidades.</Empty>
          ) : (
            <ItemList>
              {skills.map((skill) => (
                <ItemRow
                  key={skill.id}
                  to={`/painel/habilidades/${skill.id}`}
                  title={skill.name}
                  detail={areas.find((area) => area.id === skill.areaId)?.title ?? skill.code}
                />
              ))}
            </ItemList>
          )
        }
      </Loaded>
    </PanelFrame>
  );
}

export function SkillPage() {
  const { id } = useParams();
  const skills = useSkills();
  const areas = useAdminAreas();
  const skill = skills.data?.find((item) => item.id === id);
  if (id && skills.data && !skill) return <NotFoundPage />;
  return (
    <PanelFrame
      title={id ? (skill?.name ?? "Habilidade") : "Nova habilidade"}
      back={{ to: "/painel/habilidades", label: "Voltar às habilidades" }}
    >
      <Loaded query={areas}>
        {(all) => {
          if (all.length === 0) {
            return (
              <p>
                Toda habilidade pertence a uma área. <TextLink to="/painel/areas/nova">Crie a primeira área</TextLink>.
              </p>
            );
          }
          return id ? (
            <Loaded query={skills}>{() => <SkillForm skill={skill} areas={all} />}</Loaded>
          ) : (
            <SkillForm areas={all} />
          );
        }}
      </Loaded>
    </PanelFrame>
  );
}

/** Em uma habilidade nova, o código acompanha o nome até a pessoa mexer nele. */
function SkillForm({ skill, areas }: { skill?: Skill; areas: AdminArea[] }) {
  const { canEdit } = usePermissions();
  const navigate = useNavigate();
  const [code, setCode] = useState(skill?.code ?? "");
  const [follows, setFollows] = useState(!skill);
  const { mutate, error, isPending } = useSaveSkill(skill?.id);
  return (
    <div className={`max-w-2xl p-5 sm:p-6 ${CARD}`}>
      <Form
        error={error}
        pending={isPending}
        onSubmit={(data) =>
          mutate(
            { name: String(data.get("name")), code, areaId: String(data.get("areaId")) },
            { onSuccess: () => void navigate("/painel/habilidades") },
          )
        }
      >
        <TextField
          label="Nome"
          name="name"
          maxLength={100}
          defaultValue={skill?.name}
          onChange={(event) => {
            if (follows) setCode(toSlug(event.target.value));
          }}
          error={fieldError(error, "name")}
        />
        <TextField
          label="Código"
          hint="Identifica a habilidade, sem repetir. Use letras minúsculas, números e hífen."
          maxLength={80}
          autoCapitalize="none"
          spellCheck={false}
          value={code}
          onChange={(event) => {
            setFollows(false);
            setCode(event.target.value);
          }}
          error={fieldError(error, "code")}
        />
        <SelectField
          label="Área"
          name="areaId"
          defaultValue={skill?.areaId}
          options={areas.map((area) => ({ value: area.id, label: area.title }))}
          error={fieldError(error, "areaId")}
        />
        {canEdit && (
          <Button type="submit" pending={isPending}>
            {isPending ? "Salvando…" : "Salvar habilidade"}
          </Button>
        )}
      </Form>
    </div>
  );
}
