import { useEffect, useRef } from "react";
import { count, LEVEL_NAMES } from "../catalog/catalog.ts";
import { useSession } from "../session/session.ts";
import { Button, ButtonLink } from "../ui/Button.tsx";
import { RadioGroup, SelectField } from "../ui/fields.tsx";
import { Form } from "../ui/Form.tsx";
import { LogoMark } from "../ui/Logo.tsx";
import { type AssessmentResult, type PathLevel, useAcceptAssessment } from "./placement.ts";

type ResultProps = { id: string; result: AssessmentResult; onAgain: () => void };

/** O nível em cada trilha e a confirmação do ponto de partida. */
export function AssessmentResultView({ id, result, onAgain }: ResultProps) {
  const accept = useAcceptAssessment(id);
  const title = useRef<HTMLHeadingElement>(null);
  const accepted = result.acceptedAt !== null;

  // O leitor de tela começa pelo resultado, tanto ao terminar quanto ao confirmar.
  useEffect(() => {
    title.current?.focus();
  }, [accepted]);

  return (
    <>
      <section aria-labelledby="level-title" className="space-y-4 rounded-lg bg-brand p-6 text-on-brand">
        <LogoMark className="size-16" />
        <h2
          id="level-title"
          ref={title}
          tabIndex={-1}
          className="text-2xl font-extrabold tracking-tight outline-none"
        >
          Seu nível geral: {LEVEL_NAMES[result.overallLevel]}
        </h2>
        {accepted ? (
          <>
            <p>
              Seu ponto de partida está pronto.
              {accept.data && accept.data.skippedLessons > 0 && (
                <>
                  {" "}
                  {count(accept.data.skippedLessons, "lição foi dispensada", "lições foram dispensadas")}, mas você pode
                  abrir quando quiser.
                </>
              )}
            </p>
            <ButtonLink to="/inicio" variant="onBrand">
              Ir para o início
            </ButtonLink>
          </>
        ) : (
          <p>É uma estimativa, feita com poucas perguntas. Confira por onde começar e mude o que quiser.</p>
        )}
      </section>
      {accepted ? (
        <ul aria-label="Seu nível em cada trilha" className="space-y-3">
          {result.paths.map((path) => (
            <li key={path.pathId} className="rounded-lg border border-line p-4">
              <PathSummary path={path} />
            </li>
          ))}
        </ul>
      ) : (
        <StartPoints result={result} accept={accept} />
      )}
      <Retry availableAt={result.retryAvailableAt} onAgain={onAgain} />
    </>
  );
}

function PathSummary({ path }: { path: PathLevel }) {
  return (
    <>
      <h3 className="text-lg font-bold break-words">{path.title}</h3>
      <p className="text-sm text-muted">
        {LEVEL_NAMES[path.level]} · {path.masteredModules} de{" "}
        {count(path.totalModules, "módulo dominado", "módulos dominados")}
      </p>
    </>
  );
}

const JOURNEY = "journey";

type StartPointsProps = { result: AssessmentResult; accept: ReturnType<typeof useAcceptAssessment> };

function StartPoints({ result: { paths, suggestedJourney }, accept: { mutate, error, isPending } }: StartPointsProps) {
  return (
    <Form
      error={error}
      pending={isPending}
      onSubmit={(data) => {
        // A API já sabe a sugestão; só vai o que a pessoa mudou.
        const startPoints = paths.flatMap(({ pathId, suggestedModule }) => {
          const moduleId = data.get(pathId);
          return moduleId && moduleId !== suggestedModule?.id ? [{ pathId, moduleId: String(moduleId) }] : [];
        });
        const follow = data.get("plan") === JOURNEY;
        mutate({ startPoints, journeyId: follow && suggestedJourney ? suggestedJourney.id : null });
      }}
    >
      <ul aria-label="Seu nível em cada trilha" className="space-y-3">
        {paths.map((path) => (
          <li key={path.pathId} className="space-y-3 rounded-lg border border-line p-4">
            <PathSummary path={path} />
            <StartPoint path={path} />
          </li>
        ))}
      </ul>
      {suggestedJourney && (
        <RadioGroup
          legend="Como você quer seguir?"
          name="plan"
          defaultValue={JOURNEY}
          options={[
            {
              value: JOURNEY,
              label: `Pela jornada ${suggestedJourney.title}`,
              hint: "As trilhas na ordem certa, a partir do seu ponto de partida.",
            },
            { value: "paths", label: "Por conta própria", hint: "Você escolhe as trilhas." },
          ]}
        />
      )}
      <Button type="submit" pending={isPending}>
        {isPending ? "Preparando…" : "Começar daqui"}
      </Button>
    </Form>
  );
}

/** Dá para começar antes do sugerido, nunca depois: para isso existe o teste do módulo. */
function StartPoint({ path: { pathId, title, masteredModules, suggestedModule, startOptions } }: { path: PathLevel }) {
  if (masteredModules === 0) {
    return suggestedModule && <p className="break-words">Comece por: {suggestedModule.title}</p>;
  }
  const options = startOptions.map((module) => ({
    value: module.id,
    label: module.id === suggestedModule?.id ? `${module.title} (sugerido)` : module.title,
  }));
  return (
    <SelectField
      label={`Onde começar em ${title}`}
      hint="As lições anteriores ficam dispensadas, sem XP, e continuam abertas."
      name={pathId}
      defaultValue={suggestedModule?.id ?? ""}
      options={suggestedModule ? options : [{ value: "", label: "Em nenhum: já domino a trilha" }, ...options]}
    />
  );
}

function Retry({ availableAt, onAgain }: { availableAt: string; onAgain: () => void }) {
  const timeZone = useSession().data?.user?.profile?.timezone;
  const available = new Date(availableAt);
  if (available <= new Date()) {
    return (
      <Button variant="secondary" onClick={onAgain}>
        Refazer o nivelamento
      </Button>
    );
  }
  const date = new Intl.DateTimeFormat("pt-BR", { day: "numeric", month: "long", timeZone });
  return (
    <p className="text-sm text-muted">
      Dá para refazer a partir de <time dateTime={availableAt}>{date.format(available)}</time>. Antes disso, use o teste do
      módulo para avançar em uma trilha.
    </p>
  );
}
