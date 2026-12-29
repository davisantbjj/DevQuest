import { count } from "../catalog/catalog.ts";
import { ButtonLink, TextLink } from "../ui/Button.tsx";
import { Icon } from "../ui/Icon.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Page } from "../ui/Page.tsx";
import { ProgressBar } from "../ui/ProgressBar.tsx";
import { type SkillProgress, useSkills } from "./study.ts";
import { XpTotal } from "./XpTotal.tsx";

/** Quanto o aluno acerta de primeira em cada habilidade. */
export function SkillsPage() {
  return (
    <Page title="Seu desempenho" actions={<XpTotal />}>
      <p>
        <TextLink to="/inicio">Voltar ao início</TextLink>
      </p>
      <Loaded query={useSkills()}>
        {(skills) =>
          skills.length === 0 ? (
            <>
              <p>Quando você responder às questões das lições, seu acerto em cada habilidade aparece aqui.</p>
              <ButtonLink to="/inicio">Continuar estudando</ButtonLink>
            </>
          ) : (
            <>
              <p>
                Só a primeira tentativa em cada questão conta. Você domina uma habilidade com 80% de acerto em pelo menos
                10 questões. Refazer uma lição atualiza o resultado.
              </p>
              <ul aria-label="Habilidades" className="space-y-3">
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
    <li className="space-y-3 rounded-lg border border-line p-4">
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
