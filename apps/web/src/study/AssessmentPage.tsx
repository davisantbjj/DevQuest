import { type FormEvent, useEffect, useRef, useState } from "react";
import { usePaths } from "../catalog/catalog.ts";
import { type Answer, emptyAnswer } from "../lesson/answers.ts";
import { QuestionView } from "../lesson/QuestionView.tsx";
import { useSession } from "../session/session.ts";
import { Button } from "../ui/Button.tsx";
import { CARD } from "../ui/Card.tsx";
import { ConfirmButton } from "../ui/ConfirmButton.tsx";
import { CheckboxGroup } from "../ui/fields.tsx";
import { Form } from "../ui/Form.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Notice } from "../ui/Notice.tsx";
import { Page } from "../ui/Page.tsx";
import { ProgressBar } from "../ui/ProgressBar.tsx";
import { whatIsMissing } from "./answering.ts";
import { AssessmentResultView } from "./AssessmentResultView.tsx";
import {
  type AssessmentState,
  useAnswerAssessment,
  useAssessment,
  useFinishAssessment,
  useStartAssessment,
} from "./placement.ts";
import type { StudentQuestion } from "./study.ts";

/** O nivelamento da entrada: escolher as trilhas, responder e confirmar por onde começar. */
export function AssessmentPage() {
  const assessment = useAssessment();
  const [again, setAgain] = useState(false);
  return (
    <Page title="Descobrir meu nível" narrow>
      <Loaded query={assessment}>
        {(state) => {
          if (state?.nextQuestion) return <Questions state={state} question={state.nextQuestion} />;
          if (state?.result && !again) {
            return (
              <AssessmentResultView key={state.id} id={state.id} result={state.result} onAgain={() => setAgain(true)} />
            );
          }
          return <ChoosePaths onStarted={() => setAgain(false)} />;
        }}
      </Loaded>
    </Page>
  );
}

function ChoosePaths({ onStarted }: { onStarted: () => void }) {
  const known = useSession().data?.user?.profile?.priorKnowledge;
  const paths = usePaths({ page: 0, size: 100 });
  const { mutate, error, isPending } = useStartAssessment();
  return (
    <Loaded query={paths}>
      {({ items }) => {
        const options = items.filter((path) => path.lessonCount > 0);
        if (options.length === 0) {
          return <p>As primeiras trilhas ainda estão sendo construídas. Volte em breve para descobrir seu nível.</p>;
        }
        return (
          <>
            <p>
              Um teste curto, que se ajusta às suas respostas, mostra seu nível em cada trilha e por onde começar. Dá
              para parar e continuar depois.
            </p>
            <div className={`p-5 sm:p-6 ${CARD}`}>
              <Form
                error={error}
                pending={isPending}
                onSubmit={(data) => {
                  const marked = data.getAll("paths");
                  mutate(
                    { paths: options.map(({ id }) => ({ pathId: id, hasExperience: marked.includes(id) })) },
                    { onSuccess: onStarted },
                  );
                }}
              >
                <CheckboxGroup
                  legend="Quais trilhas você já estudou?"
                  hint="As que você não marcar ficam como iniciante, sem perguntas."
                  name="paths"
                  options={options.map(({ id, title }) => ({ value: id, label: title }))}
                  defaultValues={options.filter(({ slug }) => known?.includes(slug)).map(({ id }) => id)}
                />
                <Button type="submit" pending={isPending}>
                  {isPending ? "Preparando…" : "Começar o nivelamento"}
                </Button>
              </Form>
            </div>
          </>
        );
      }}
    </Loaded>
  );
}

function Questions({ state, question }: { state: AssessmentState; question: StudentQuestion }) {
  const content = useRef<HTMLDivElement>(null);
  const shown = useRef(question.id);
  const finish = useFinishAssessment(state.id);

  // Ao trocar de pergunta, o leitor de tela e a rolagem vão para o começo dela.
  useEffect(() => {
    if (shown.current === question.id) return;
    shown.current = question.id;
    content.current?.focus({ preventScroll: true });
    window.scrollTo?.(0, 0);
  }, [question.id]);

  return (
    <div ref={content} tabIndex={-1} className="space-y-6 outline-none">
      <div className="flex items-center gap-4">
        <ProgressBar
          label="Progresso do nivelamento"
          value={state.answered}
          max={state.maxQuestions}
          text={`${state.answered} respondidas, de no máximo ${state.maxQuestions}`}
        />
        <span aria-hidden="true" className="text-sm font-bold">
          {state.answered} de até {state.maxQuestions}
        </span>
      </div>
      <QuestionForm key={question.id} assessmentId={state.id} question={question} />
      {finish.error && <Notice tone="error">{finish.error.message}</Notice>}
      <ConfirmButton
        label="Encerrar agora"
        question="O resultado vai usar só o que você já respondeu. Encerrar?"
        confirm="Encerrar e ver o resultado"
        pending={finish.isPending}
        onConfirm={() => finish.mutate(undefined)}
      />
    </div>
  );
}

function QuestionForm({ assessmentId, question }: { assessmentId: string; question: StudentQuestion }) {
  const [answer, setAnswer] = useState<Answer>(() => emptyAnswer(question.body));
  const [problem, setProblem] = useState("");
  const { mutate, error, isPending } = useAnswerAssessment(assessmentId);

  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (isPending) return;
    const missing = whatIsMissing(question.type, answer);
    setProblem(missing ?? "");
    if (!missing) mutate({ questionId: question.id, answer });
  };
  return (
    <form noValidate className="space-y-5" onSubmit={submit}>
      <QuestionView
        heading="h2"
        number={question.position}
        question={question}
        answer={answer}
        onChange={setAnswer}
        locked={isPending}
      />
      {problem && (
        <p role="alert" className="font-semibold text-danger">
          {problem}
        </p>
      )}
      {error && <Notice tone="error">{error.message}</Notice>}
      <div className="flex flex-wrap gap-3">
        <Button type="submit" pending={isPending}>
          {isPending ? "Enviando…" : "Responder"}
        </Button>
        <Button
          variant="secondary"
          pending={isPending}
          onClick={() => mutate({ questionId: question.id, answer: null })}
        >
          Não sei
        </Button>
      </div>
    </form>
  );
}
