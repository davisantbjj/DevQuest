import { type FormEvent, useEffect, useRef, useState } from "react";
import { ApiError } from "../api.ts";
import { count } from "../catalog/catalog.ts";
import { type Answer, emptyAnswer } from "../lesson/answers.ts";
import { QuestionView } from "../lesson/QuestionView.tsx";
import { useSession } from "../session/session.ts";
import { Button, ButtonLink, TextLink } from "../ui/Button.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { LogoMark } from "../ui/Logo.tsx";
import { Notice } from "../ui/Notice.tsx";
import { Page } from "../ui/Page.tsx";
import { ProgressBar } from "../ui/ProgressBar.tsx";
import { sameAnswer, whatIsMissing } from "./answering.ts";
import { CompletedMissions } from "./CompletedMissions.tsx";
import {
  type ReviewAttemptRequest,
  type ReviewQueue,
  type ReviewResult,
  type StudentQuestion,
  useAnswerReview,
  useReviewRound,
} from "./study.ts";
import { Verdict } from "./Verdict.tsx";
import { XpTotal } from "./XpTotal.tsx";

/** As questões que o aluno errou de primeira e que voltam hoje. Cada uma tem uma resposta por vez que volta. */
export function ReviewPage() {
  const round = useReviewRound();
  return (
    <Page title="Revisão do dia" actions={<XpTotal />}>
      <p>
        <TextLink to="/inicio">Voltar ao início</TextLink>
      </p>
      <Loaded query={round}>
        {(queue) =>
          queue.questions.length === 0 ? (
            <NothingDue />
          ) : (
            <Round key={round.dataUpdatedAt} queue={queue} onMore={() => void round.refetch()} />
          )
        }
      </Loaded>
      {round.data && round.error && <Notice tone="error">{round.error.message}</Notice>}
    </Page>
  );
}

function NothingDue() {
  return (
    <>
      <p>Nada para revisar hoje. Quando você errar uma questão de primeira, ela volta aqui no dia seguinte.</p>
      <ButtonLink to="/inicio">Continuar estudando</ButtonLink>
    </>
  );
}

function Round({ queue: { questions, dueTotal }, onMore }: { queue: ReviewQueue; onMore: () => void }) {
  const [step, setStep] = useState(0);
  const [results, setResults] = useState<ReviewResult[]>([]);
  const content = useRef<HTMLDivElement>(null);
  const shown = useRef(step);
  const question = questions[step];

  // Ao trocar de questão, o leitor de tela e a rolagem vão para o começo dela.
  useEffect(() => {
    if (shown.current === step) return;
    shown.current = step;
    content.current?.focus({ preventScroll: true });
    window.scrollTo?.(0, 0);
  }, [step]);

  return (
    <div ref={content} tabIndex={-1} className="space-y-6 outline-none">
      <div className="flex items-center gap-4">
        <ProgressBar
          label="Progresso da revisão"
          value={step}
          max={questions.length}
          text={`${step} de ${count(questions.length, "questão", "questões")}`}
        />
        <span aria-hidden="true" className="font-bold">
          {step} de {questions.length}
        </span>
      </div>
      {question ? (
        <ReviewStep
          key={question.id}
          question={question}
          onAnswered={(result) => setResults((all) => [...all, result])}
          onContinue={() => setStep(step + 1)}
        />
      ) : (
        <RoundEnd results={results} remaining={dueTotal - questions.length} onMore={onMore} />
      )}
    </div>
  );
}

type ReviewStepProps = {
  question: StudentQuestion;
  onAnswered: (result: ReviewResult) => void;
  onContinue: () => void;
};

function ReviewStep({ question, onAnswered, onContinue }: ReviewStepProps) {
  const [answer, setAnswer] = useState<Answer>(() => emptyAnswer(question.body));
  const [problem, setProblem] = useState("");
  const { mutate, data: result, error, isPending } = useAnswerReview();
  // Se o envio falhar no caminho, repetir a mesma resposta usa o mesmo código e não conta duas vezes.
  const sent = useRef<ReviewAttemptRequest>(null);
  const verdict = useRef<HTMLDivElement>(null);
  // Outra aba ou aparelho já revisou, ou a questão deixou de existir: só resta seguir.
  const gone = error instanceof ApiError && (error.code === "REVIEW_NOT_DUE" || error.code === "NOT_FOUND");
  const done = Boolean(result) || gone;

  useEffect(() => {
    if (result) verdict.current?.focus();
  }, [result]);

  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (isPending || done) return;
    const missing = whatIsMissing(question.type, answer);
    setProblem(missing ?? "");
    if (missing) return;
    if (!sent.current || !sameAnswer(sent.current.answer, answer)) {
      sent.current = { questionId: question.id, clientAttemptId: crypto.randomUUID(), answer };
    }
    mutate(sent.current, { onSuccess: onAnswered });
  };

  return (
    <form noValidate className="space-y-5" onSubmit={submit}>
      <QuestionView
        heading="h2"
        number={question.position}
        question={question}
        answer={answer}
        onChange={setAnswer}
        locked={done || isPending}
      />
      {result && (
        <div ref={verdict} tabIndex={-1} role="status" className="rounded-lg focus-visible:outline-2 focus-visible:outline-focus">
          <Verdict body={question.body} result={result} wrongTitle="Ainda não foi desta vez.">
            <NextTime result={result} />
            <CompletedMissions missions={result.completedMissions} />
          </Verdict>
        </div>
      )}
      {problem && (
        <p role="alert" className="font-semibold text-danger">
          {problem}
        </p>
      )}
      {error && <Notice tone="error">{gone ? "Esta questão já saiu da revisão de hoje." : error.message}</Notice>}
      {done ? (
        <Button key="continue" onClick={onContinue}>
          Continuar
        </Button>
      ) : (
        <Button key="answer" type="submit" pending={isPending}>
          {isPending ? "Corrigindo…" : "Responder"}
        </Button>
      )}
    </form>
  );
}

function NextTime({ result: { correct, nextDueOn } }: { result: ReviewResult }) {
  // A data já vem no dia do aluno, sem hora: mostrar em UTC evita trocar de dia.
  const date = new Intl.DateTimeFormat("pt-BR", { day: "numeric", month: "long", timeZone: "UTC" });
  return (
    <p>
      {correct ? (
        <>
          Ela volta em <time dateTime={nextDueOn}>{date.format(new Date(nextDueOn))}</time>.
        </>
      ) : (
        "Ela volta amanhã."
      )}
    </p>
  );
}

function RoundEnd({ results, remaining, onMore }: { results: ReviewResult[]; remaining: number; onMore: () => void }) {
  const firstName = useSession().data?.user?.name.split(" ")[0];
  const correct = results.filter((result) => result.correct).length;
  return (
    <section aria-labelledby="round-title" className="space-y-4 rounded-lg bg-brand p-6 text-on-brand">
      <LogoMark className="size-16" />
      <h2 id="round-title" className="text-2xl font-extrabold tracking-tight break-words">
        {remaining > 0 ? "Boa rodada" : "Revisão em dia"}, {firstName}!
      </h2>
      {results.length > 0 && (
        <p>
          Você acertou {correct} de {count(results.length, "questão", "questões")}.
        </p>
      )}
      <CompletedMissions missions={results.flatMap((result) => result.completedMissions)} />
      {remaining > 0 && (
        <Button variant="onBrand" onClick={onMore}>
          Revisar mais {remaining}
        </Button>
      )}
      <div>
        <ButtonLink to="/inicio" variant={remaining > 0 ? "onBrandOutline" : "onBrand"}>
          Voltar ao início
        </ButtonLink>
      </div>
    </section>
  );
}
