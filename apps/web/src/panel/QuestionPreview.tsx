import { type ReactNode, useState } from "react";
import { emptyAnswer } from "../lesson/answers.ts";
import { InlineCode } from "../lesson/InlineCode.tsx";
import { Markdown } from "../lesson/Markdown.tsx";
import { QuestionView } from "../lesson/QuestionView.tsx";
import { useSkills } from "./panel.ts";
import { type AdminQuestion, shuffled } from "./questions.ts";

/** As questões na prévia da lição: dá para experimentar a resposta, e o gabarito aparece embaixo. */
export function QuestionsPreview({ questions }: { questions: AdminQuestion[] }) {
  if (questions.length === 0) return null;
  return (
    <section aria-label="Questões" className="space-y-4 border-t border-line pt-5">
      <h3 className="text-xl font-bold">Questões</h3>
      {questions.map((question, index) => (
        // Se entra ou sai um item, a resposta experimentada recomeça.
        <QuestionPreview key={`${question.questionKey} ${itemIds(question)}`} number={index + 1} question={question} />
      ))}
    </section>
  );
}

function itemIds({ body }: AdminQuestion): string {
  if ("options" in body) return body.options.map((option) => option.id).join();
  if ("template" in body) return body.blanks.map((blank) => blank.id).join();
  return body.blocks
    .map((block) => block.id)
    .toSorted()
    .join();
}

function QuestionPreview({ number, question }: { number: number; question: AdminQuestion }) {
  const { body, answerKey } = question;
  const [answer, setAnswer] = useState(() =>
    "blocks" in body && "acceptedOrders" in answerKey
      ? {
          order: shuffled(
            body.blocks.map((block) => block.id),
            answerKey.acceptedOrders,
          ),
        }
      : emptyAnswer(body),
  );
  return (
    <QuestionView number={number} question={question} answer={answer} onChange={setAnswer}>
      <details open className="rounded-lg bg-surface p-4">
        <summary className="cursor-pointer rounded font-semibold focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus">
          Gabarito e comentários
        </summary>
        <p className="pt-1 text-sm text-muted">O aluno só vê isto depois de responder.</p>
        <dl className="space-y-3 pt-3">
          <Item title="Resposta certa">
            <Solution question={question} />
          </Item>
          <Feedback question={question} />
          {question.hint && (
            <Item title="Dica, depois do primeiro erro">
              <Markdown>{question.hint}</Markdown>
            </Item>
          )}
          <Item title="Explicação">
            {question.explanation.trim() ? <Markdown>{question.explanation}</Markdown> : <Missing />}
          </Item>
          {question.skillIds.length > 0 && <SkillNames ids={question.skillIds} />}
        </dl>
      </details>
    </QuestionView>
  );
}

function Item({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div>
      <dt className="text-sm font-semibold">{title}</dt>
      <dd className="min-w-0 break-words">{children}</dd>
    </div>
  );
}

const Missing = () => <span className="text-muted">Falta escrever.</span>;

function Solution({ question: { body, answerKey } }: { question: AdminQuestion }) {
  if ("options" in body && "correctOptionIds" in answerKey) {
    const correct = body.options.filter((option) => answerKey.correctOptionIds.includes(option.id));
    if (correct.length === 0) return <Missing />;
    return (
      <ul className="list-disc pl-6">
        {correct.map((option) => (
          <li key={option.id}>
            <InlineCode>{option.content}</InlineCode>
          </li>
        ))}
      </ul>
    );
  }
  if ("template" in body && "blanks" in answerKey) {
    if (body.blanks.length === 0) return <Missing />;
    return (
      <ul className="list-disc pl-6">
        {body.blanks.map(({ id }) => {
          const blank = answerKey.blanks[id];
          return (
            <li key={id}>
              Lacuna {id}:{" "}
              {blank?.accepted.length ? (
                blank.accepted.map((text, index) => (
                  <span key={index}>
                    {index > 0 && " ou "}
                    <code className="font-mono whitespace-pre-wrap">{text}</code>
                  </span>
                ))
              ) : (
                <Missing />
              )}
              {blank?.caseSensitive === false && " (maiúsculas não importam)"}
            </li>
          );
        })}
      </ul>
    );
  }
  if ("blocks" in body && "acceptedOrders" in answerKey) {
    return answerKey.acceptedOrders.map((order, index) => (
      <div key={index}>
        {index > 0 && <p className="pt-2">Ou:</p>}
        <ol className="list-decimal pl-6">
          {order.map((id) => (
            <li key={id} className="font-mono text-[0.95rem] whitespace-pre-wrap">
              {body.blocks.find((block) => block.id === id)?.content}
            </li>
          ))}
        </ol>
      </div>
    ));
  }
  return null;
}

function Feedback({ question: { body, answerKey } }: { question: AdminQuestion }) {
  if (!("options" in body && "correctOptionIds" in answerKey)) return null;
  const comments = body.options.filter((option) => answerKey.feedbackByOption?.[option.id]);
  if (comments.length === 0) return null;
  return (
    <Item title="Comentário de cada alternativa">
      <ul className="list-disc pl-6">
        {comments.map((option) => (
          <li key={option.id}>
            <InlineCode>{option.content}</InlineCode>:{" "}
            <InlineCode>{answerKey.feedbackByOption?.[option.id] ?? ""}</InlineCode>
          </li>
        ))}
      </ul>
    </Item>
  );
}

function SkillNames({ ids }: { ids: string[] }) {
  const skills = useSkills().data ?? [];
  const names = skills.filter((skill) => ids.includes(skill.id)).map((skill) => skill.name);
  return names.length > 0 && <Item title="Habilidades">{names.join(", ")}</Item>;
}
