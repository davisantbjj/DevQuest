import type { ReactNode } from "react";
import { AnswerField } from "./AnswerField.tsx";
import { type Answer, INSTRUCTIONS, type QuestionBody, type QuestionType } from "./answers.ts";
import { Markdown } from "./Markdown.tsx";

type QuestionViewProps = {
  number: number;
  question: { type: QuestionType; prompt: string; body: QuestionBody };
  answer: Answer;
  onChange: (answer: Answer) => void;
  /** O que vem depois da resposta: a correção, para o aluno, ou o gabarito, no painel. */
  children?: ReactNode;
};

/** Uma questão como o aluno a vê. */
export function QuestionView({ number, question, answer, onChange, children }: QuestionViewProps) {
  return (
    <section aria-label={`Questão ${number}`} className="min-w-0 space-y-4 rounded-lg border border-line p-4">
      <h4 className="text-lg font-bold">Questão {number}</h4>
      <Markdown>{question.prompt}</Markdown>
      <p className="text-sm text-muted">{INSTRUCTIONS[question.type]}</p>
      <AnswerField
        type={question.type}
        body={question.body}
        value={answer}
        onChange={onChange}
        label={`Resposta da questão ${number}`}
      />
      {children}
    </section>
  );
}
