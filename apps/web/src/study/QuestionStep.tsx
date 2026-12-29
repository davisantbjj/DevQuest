import { useEffect, useRef, useState } from "react";
import { ApiError } from "../api.ts";
import { type Answer, emptyAnswer } from "../lesson/answers.ts";
import { QuestionView } from "../lesson/QuestionView.tsx";
import { Button } from "../ui/Button.tsx";
import { Notice } from "../ui/Notice.tsx";
import { sameAnswer, whatIsMissing } from "./answering.ts";
import { type AttemptRequest, type LessonSession, type StudentQuestion, useAnswer } from "./study.ts";
import { Verdict } from "./Verdict.tsx";

type QuestionStepProps = {
  session: LessonSession;
  question: StudentQuestion;
  number: number;
  onContinue: () => void;
  /** Outra aba ou aparelho já concluiu a lição. */
  onAlreadyCompleted: () => void;
};

/** Uma questão por vez: responder, ver a correção na hora e, se errou, tentar de novo. */
export function QuestionStep({ session, question, number, onContinue, onAlreadyCompleted }: QuestionStepProps) {
  const last = question.lastAttempt;
  const [answer, setAnswer] = useState<Answer>(() => last?.answer ?? emptyAnswer(question.body));
  const [problem, setProblem] = useState("");
  const { mutate, error, isPending } = useAnswer(session);
  // Se o envio falhar no caminho, repetir a mesma resposta usa o mesmo código e não conta duas vezes.
  const sent = useRef<AttemptRequest>(null);
  const verdict = useRef<HTMLDivElement>(null);
  const seen = useRef(question.attempts);

  useEffect(() => {
    if (question.attempts === seen.current) return;
    seen.current = question.attempts;
    verdict.current?.focus();
  }, [question.attempts]);

  const submit = () => {
    const missing = whatIsMissing(question.type, answer);
    const repeated = last && sameAnswer(answer, last.answer) ? "Mude a resposta antes de tentar de novo." : null;
    setProblem(missing ?? repeated ?? "");
    if (missing || repeated) return;
    if (!sent.current || !sameAnswer(sent.current.answer, answer)) {
      sent.current = { questionId: question.id, clientAttemptId: crypto.randomUUID(), answer };
    }
    mutate(sent.current, {
      onSuccess: () => (sent.current = null),
      onError: (error) => {
        if (error instanceof ApiError && error.code === "SESSION_COMPLETED") onAlreadyCompleted();
      },
    });
  };

  // Outro aparelho pode ter resolvido a questão: vale a resposta certa que está guardada.
  const shown = question.resolved && last ? last.answer : answer;
  return (
    <form
      noValidate
      className="space-y-5"
      onSubmit={(event) => {
        event.preventDefault();
        if (!isPending && !question.resolved) submit();
      }}
    >
      <QuestionView
        heading="h2"
        number={number}
        question={question}
        answer={shown}
        onChange={setAnswer}
        locked={question.resolved || isPending}
      />
      {last && (
        <div ref={verdict} tabIndex={-1} role="status" className="rounded-lg focus-visible:outline-2 focus-visible:outline-focus">
          <Verdict
            body={question.body}
            result={last.result}
            wrongTitle="Ainda não. Tente de novo."
            afterSolution="Agora é com você: responda com ela para seguir."
          />
        </div>
      )}
      {problem && (
        <p role="alert" className="font-semibold text-danger">
          {problem}
        </p>
      )}
      {error && <Notice tone="error">{error.message}</Notice>}
      {question.resolved ? (
        <Button key="continue" onClick={onContinue}>
          Continuar
        </Button>
      ) : (
        <Button key="answer" type="submit" pending={isPending}>
          {isPending ? "Corrigindo…" : last ? "Responder de novo" : "Responder"}
        </Button>
      )}
    </form>
  );
}
