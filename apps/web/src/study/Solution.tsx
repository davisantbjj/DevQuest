import type { Answer, QuestionBody } from "../lesson/answers.ts";
import { InlineCode } from "../lesson/InlineCode.tsx";

/** A resposta certa, escrita por extenso. */
export function Solution({ body, solution }: { body: QuestionBody; solution: Answer }) {
  if ("options" in body && "optionIds" in solution) {
    return (
      <ul className="list-disc space-y-1 pl-6">
        {body.options
          .filter((option) => solution.optionIds.includes(option.id))
          .map((option) => (
            <li key={option.id}>
              <InlineCode>{option.content}</InlineCode>
            </li>
          ))}
      </ul>
    );
  }
  if ("template" in body && "blanks" in solution) {
    return (
      <ul className="list-disc space-y-1 pl-6">
        {body.blanks.map(({ id }) => (
          <li key={id}>
            Lacuna {id}: <code className="font-mono break-words whitespace-pre-wrap">{solution.blanks[id]}</code>
          </li>
        ))}
      </ul>
    );
  }
  if ("blocks" in body && "order" in solution) {
    return (
      <ol className="list-decimal space-y-1 pl-6">
        {solution.order.map((id) => (
          <li key={id} className="font-mono text-[0.95rem] break-words whitespace-pre-wrap">
            {body.blocks.find((block) => block.id === id)?.content}
          </li>
        ))}
      </ol>
    );
  }
  return null;
}
