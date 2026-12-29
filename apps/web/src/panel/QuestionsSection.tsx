import { useState } from "react";
import type { QuestionType } from "../lesson/answers.ts";
import { Notice } from "../ui/Notice.tsx";
import { SmallButton } from "../ui/SmallButton.tsx";
import { FieldAlert } from "./FieldAlert.tsx";
import { QuestionEditor } from "./QuestionEditor.tsx";
import { type DraftQuestion, newQuestion, QUESTION_NAMES } from "./questions.ts";
import { move } from "../move.ts";

const MAX_QUESTIONS = 50;

type QuestionsSectionProps = {
  questions: DraftQuestion[];
  /** rearranged: alguma posição mudou, e os erros da API deixam de valer. */
  onChange: (questions: DraftQuestion[], rearranged: boolean) => void;
  error: (field: string) => string | undefined;
};

export function QuestionsSection({ questions, onChange, error }: QuestionsSectionProps) {
  const [added, setAdded] = useState<string>();
  const [removed, setRemoved] = useState<{ question: DraftQuestion; index: number }>();
  const rearrange = (next: DraftQuestion[]) => {
    setRemoved(undefined);
    onChange(next, true);
  };
  return (
    <section aria-labelledby="questions-title" className="space-y-4">
      <h2 id="questions-title" className="text-xl font-bold">
        Questões
      </h2>
      <p className="text-sm text-muted">Vêm depois do conteúdo. O aluno só conclui a lição quando acerta todas.</p>
      <FieldAlert>{error("questions")}</FieldAlert>
      <ol className="space-y-5">
        {questions.map((question, index) => (
          <QuestionEditor
            key={question.key}
            question={question}
            index={index}
            count={questions.length}
            autoFocus={question.key === added}
            error={(field) => error(`questions[${index}].${field}`)}
            onChange={(next, rearranged = false) =>
              onChange(
                questions.map((other) => (other.key === next.key ? next : other)),
                rearranged,
              )
            }
            onMove={(step) => rearrange(move(questions, index, index + step))}
            onRemove={() => {
              rearrange(questions.filter((other) => other.key !== question.key));
              setRemoved({ question, index });
            }}
          />
        ))}
      </ol>
      {removed && (
        <Notice>
          <p>Questão {removed.index + 1} removida.</p>
          <SmallButton
            aria-label="Desfazer a remoção da questão"
            onClick={() => {
              setAdded(removed.question.key);
              rearrange(questions.toSpliced(removed.index, 0, removed.question));
            }}
          >
            Desfazer
          </SmallButton>
        </Notice>
      )}
      {questions.length < MAX_QUESTIONS && (
        <div role="group" aria-label="Acrescentar questão" className="flex flex-wrap items-center gap-2">
          <span className="font-semibold">Acrescentar:</span>
          {(Object.keys(QUESTION_NAMES) as QuestionType[]).map((type) => (
            <SmallButton
              key={type}
              onClick={() => {
                const question = newQuestion(type);
                setAdded(question.key);
                rearrange([...questions, question]);
              }}
            >
              {QUESTION_NAMES[type]}
            </SmallButton>
          ))}
        </div>
      )}
    </section>
  );
}
