import { useId, useState } from "react";
import { move } from "../move.ts";
import { OptionBox } from "../ui/fields.tsx";
import { SmallButton } from "../ui/SmallButton.tsx";
import {
  type Answer,
  type BlankBody,
  type ChoiceBody,
  isCode,
  type OrderBody,
  type QuestionBody,
  type QuestionType,
  splitTemplate,
} from "./answers.ts";
import { InlineCode } from "./InlineCode.tsx";
import { CODE_BOX } from "./Markdown.tsx";

type ChoiceProps = { body: ChoiceBody; value: string[]; onChange: (optionIds: string[]) => void; label: string };

export function SingleChoice({ body, value, onChange, label }: ChoiceProps) {
  const name = useId();
  return (
    <div role="radiogroup" aria-label={label} className="space-y-2">
      {body.options.map((option) => (
        <OptionBox
          key={option.id}
          type="radio"
          name={name}
          option={{ value: option.id, label: <InlineCode>{option.content}</InlineCode> }}
          checked={value.includes(option.id)}
          onChange={() => onChange([option.id])}
        />
      ))}
    </div>
  );
}

export function MultipleChoice({ body, value, onChange, label }: ChoiceProps) {
  return (
    <div role="group" aria-label={label} className="space-y-2">
      {body.options.map((option) => (
        <OptionBox
          key={option.id}
          type="checkbox"
          option={{ value: option.id, label: <InlineCode>{option.content}</InlineCode> }}
          checked={value.includes(option.id)}
          onChange={(event) =>
            onChange(event.target.checked ? [...value, option.id] : value.filter((id) => id !== option.id))
          }
        />
      ))}
    </div>
  );
}

type FillBlanksProps = {
  body: BlankBody;
  value: Record<string, string>;
  onChange: (blanks: Record<string, string>) => void;
};

/** Os campos ficam dentro do texto. O tamanho acompanha o que se digita, sem dar pista da resposta. */
export function FillBlanks({ body, value, onChange }: FillBlanksProps) {
  const code = isCode(body.language);
  return (
    // Mesmo no código, a linha quebra: no celular, uma lacuna fora da tela passaria despercebida.
    <div className={`break-words whitespace-pre-wrap ${code ? CODE_BOX : "leading-loose"}`}>
      {splitTemplate(body.template).map((part, index) => {
        if (index % 2 === 0) return part;
        const written = value[part] ?? "";
        return (
          <input
            key={index}
            type="text"
            aria-label={`Lacuna ${part}`}
            maxLength={200}
            autoCapitalize="none"
            autoComplete="off"
            autoCorrect="off"
            spellCheck={false}
            value={written}
            onChange={(event) => onChange({ ...value, [part]: event.target.value })}
            style={{ width: `${Math.min(Math.max(written.length, 6), 40) + 3}ch` }}
            className="mx-0.5 my-1 min-h-9 max-w-full rounded border border-field bg-page px-2 font-mono text-base text-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
          />
        );
      })}
    </div>
  );
}

type OrderBlocksProps = { body: OrderBody; value: string[]; onChange: (order: string[]) => void; label: string };

/** Por botões, e não arrastando: funciona igual no toque, no teclado e no leitor de tela. */
export function OrderBlocks({ body, value, onChange, label }: OrderBlocksProps) {
  const [moved, setMoved] = useState("");
  const code = isCode(body.language);
  const step = (index: number, by: -1 | 1) => {
    onChange(move(value, index, index + by));
    setMoved(`Movido para a posição ${index + by + 1} de ${value.length}.`);
  };
  return (
    <div className="space-y-2">
      <ol aria-label={label} className="space-y-2">
        {value.map((id, index) => {
          const content = body.blocks.find((block) => block.id === id)?.content ?? "";
          const name = content.trim() || `bloco ${index + 1}`;
          return (
            <li key={id} className="flex items-center gap-2 rounded-xl border-2 border-line bg-page p-2">
              <span className="w-6 shrink-0 text-center text-sm font-semibold text-muted">{index + 1}</span>
              <span
                className={`min-w-0 flex-1 break-words whitespace-pre-wrap ${code ? "font-mono text-[0.95rem]" : ""}`}
              >
                {content}
              </span>
              <SmallButton aria-label={`Subir ${name}`} inactive={index === 0} onClick={() => step(index, -1)}>
                ↑
              </SmallButton>
              <SmallButton
                aria-label={`Descer ${name}`}
                inactive={index === value.length - 1}
                onClick={() => step(index, 1)}
              >
                ↓
              </SmallButton>
            </li>
          );
        })}
      </ol>
      <p role="status" className="sr-only">
        {moved}
      </p>
    </div>
  );
}

type AnswerFieldProps = {
  type: QuestionType;
  body: QuestionBody;
  value: Answer;
  onChange: (answer: Answer) => void;
  /** Nome do grupo de alternativas ou da lista, para o leitor de tela. */
  label: string;
};

/** Escolhe o componente pelo formato. A prévia do painel e a tela de estudo usam este mesmo. */
export function AnswerField({ type, body, value, onChange, label }: AnswerFieldProps) {
  if ("options" in body && "optionIds" in value) {
    const Choice = type === "MULTIPLE_CHOICE" ? MultipleChoice : SingleChoice;
    return (
      <Choice body={body} value={value.optionIds} onChange={(optionIds) => onChange({ optionIds })} label={label} />
    );
  }
  if ("template" in body && "blanks" in value) {
    return <FillBlanks body={body} value={value.blanks} onChange={(blanks) => onChange({ blanks })} />;
  }
  if ("blocks" in body && "order" in value) {
    return <OrderBlocks body={body} value={value.order} onChange={(order) => onChange({ order })} label={label} />;
  }
  return null;
}
