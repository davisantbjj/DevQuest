import type { ReactNode } from "react";
import type { Answer, QuestionBody } from "../lesson/answers.ts";
import { InlineCode } from "../lesson/InlineCode.tsx";
import { Markdown } from "../lesson/Markdown.tsx";
import { Icon } from "../ui/Icon.tsx";
import { LogoMark } from "../ui/Logo.tsx";
import { Solution } from "./Solution.tsx";

type VerdictProps = {
  body: QuestionBody;
  result: {
    correct: boolean;
    feedback: string | null;
    hint?: string | null;
    explanation: string | null;
    solution: Answer | null;
  };
  wrongTitle: string;
  afterSolution?: string;
  children?: ReactNode;
};

/** A correção de uma resposta, na lição e na revisão. */
export function Verdict({ body, result, wrongTitle, afterSolution, children }: VerdictProps) {
  const { correct, feedback, hint, explanation, solution } = result;
  return (
    <div
      className={`space-y-3 rounded-2xl border-2 p-5 ${correct ? "border-success bg-success-soft" : "border-danger bg-danger-soft"}`}
    >
      <p className="flex items-center gap-3 text-xl font-extrabold">
        {correct ? <LogoMark className="size-12" /> : <Icon name="wrong" className="size-8 text-danger" />}
        {correct ? "Isso aí, você acertou!" : wrongTitle}
      </p>
      {feedback && (
        <p>
          <InlineCode>{feedback}</InlineCode>
        </p>
      )}
      {hint && !solution && (
        <Part title="Dica">
          <Markdown>{hint}</Markdown>
        </Part>
      )}
      {!correct && solution && (
        <Part title="Resposta certa">
          <Solution body={body} solution={solution} />
          {afterSolution && <p className="pt-2">{afterSolution}</p>}
        </Part>
      )}
      {explanation && (
        <Part title="Por quê">
          <Markdown>{explanation}</Markdown>
        </Part>
      )}
      {children}
    </div>
  );
}

function Part({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div>
      <p className="font-bold">{title}</p>
      {children}
    </div>
  );
}
