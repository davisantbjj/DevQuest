import { count } from "../catalog/catalog.ts";
import { ButtonLink } from "../ui/Button.tsx";
import { CARD } from "../ui/Card.tsx";
import { Empty } from "../ui/Empty.tsx";
import { Icon } from "../ui/Icon.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Page } from "../ui/Page.tsx";
import { ProgressBar } from "../ui/ProgressBar.tsx";
import { type SkillProgress, useSkills } from "./study.ts";

/** Quanto o aluno acerta de primeira em cada habilidade. */
export function SkillsPage() {
  return (
    <Page title="Seu desempenho" lead="Quanto você acerta de primeira em cada habilidade.">
      <Loaded query={useSkills()}>
        {(skills) =>
          skills.length === 0 ? (
            <Empty action={<ButtonLink to="/inicio">Continuar estudando</ButtonLink>}>
              <p>Quando você responder às questões das lições, seu acerto em cada habilidade aparece aqui.</p>
            </Empty>
          ) : (
            <>
              <p className="max-w-3xl">
                Só a primeira tentativa em cada questão conta. Você domina uma habilidade com 80% de acerto em pelo
                menos 10 questões. Refazer uma lição atualiza o resultado.
              </p>
              <ul aria-label="Habilidades" className="grid gap-4 md:grid-cols-2">
                {skills.map((skill) => (
                  <SkillRow key={skill.code} skill={skill} />
                ))}
              </ul>
            </>
          )
        }
      </Loaded>
    </Page>
  );
}

function SkillRow({ skill: { name, questionsAnswered, firstTryPercent, mastered } }: { skill: SkillProgress }) {
  return (
    <li className={`space-y-4 p-5 ${CARD}`}>
      <div className="flex items-start gap-3">
        <Icon name={mastered ? "correct" : "mission"} className={`size-6 ${mastered ? "text-accent" : ""}`} />
        <div className="min-w-0">
          <h2 className="font-bold break-words">{name}</h2>
          <p className="text-sm text-muted">
            {mastered && "Dominada · "}
            {count(questionsAnswered, "questão respondida", "questões respondidas")}
          </p>
        </div>
      </div>
      <div className="flex items-center gap-3">
        <ProgressBar
          label={`Acerto em ${name}`}
          value={firstTryPercent}
          max={100}
          text={`${firstTryPercent}% de primeira`}
        />
        <span aria-hidden="true" className="text-sm font-bold">
          {firstTryPercent}%
        </span>
      </div>
    </li>
  );
}
