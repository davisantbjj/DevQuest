import type { ReactNode } from "react";
import { AnswerField } from "./AnswerField.tsx";
import { type Answer, INSTRUCTIONS, type QuestionBody, type QuestionType } from "./answers.ts";
import { Markdown } from "./Markdown.tsx";
import { CARD } from "../ui/Card.tsx";

type QuestionViewProps = {
  number: number;
  question: { type: QuestionType; prompt: string; body: QuestionBody };
  answer: Answer;
  onChange: (answer: Answer) => void;
  heading?: "h2" | "h4";
  /** Já respondida ou em correção: mostra a resposta sem deixar mudar. */
  locked?: boolean;
  /** O que vem depois da resposta: a correção, para o aluno, ou o gabarito, no painel. */
  children?: ReactNode;
};

/** Uma questão como o aluno a vê. */
export function QuestionView({
  number,
  question,
  answer,
  onChange,
  heading: Heading = "h4",
  locked = false,
  children,
}: QuestionViewProps) {
  return (
    <section
      aria-label={`Questão ${number}`}
      className={`min-w-0 space-y-5 p-5 ${Heading === "h2" ? "sm:p-8" : ""} ${CARD}`}
    >
      <Heading className="text-lg font-bold">Questão {number}</Heading>
      <Markdown>{question.prompt}</Markdown>
      <p className="text-sm text-muted">{INSTRUCTIONS[question.type]}</p>
      <fieldset disabled={locked} className="min-w-0">
        <AnswerField
          type={question.type}
          body={question.body}
          value={answer}
          onChange={onChange}
          label={`Resposta da questão ${number}`}
        />
      </fieldset>
      {children}
    </section>
  );
}
