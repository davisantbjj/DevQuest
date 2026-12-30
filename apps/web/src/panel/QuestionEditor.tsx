import { useId, useRef } from "react";
import { flushSync } from "react-dom";
import { blankIds, type OrderBody } from "../lesson/answers.ts";
import { OrderBlocks } from "../lesson/AnswerField.tsx";
import { languageOptions } from "../lesson/languages.ts";
import { TextLink } from "../ui/Button.tsx";
import { Checkbox, SelectField, TextField } from "../ui/fields.tsx";
import { SmallButton } from "../ui/SmallButton.tsx";
import { TextArea } from "../ui/TextArea.tsx";
import { MARKDOWN_HINT } from "./draft.ts";
import { FieldAlert } from "./FieldAlert.tsx";
import { useSkills } from "./panel.ts";
import {
  type BlankDraft,
  type ChoiceDraft,
  type DraftBlank,
  type DraftOption,
  type DraftQuestion,
  EMPTY_BLANK,
  newOption,
  newOrderBlock,
  nextBlank,
  type OrderDraft,
  QUESTION_NAMES,
} from "./questions.ts";
import { move } from "../move.ts";

const MAX_OPTIONS = 10;
const MAX_BLOCKS = 20;
const MAX_ORDERS = 20;
const MAX_SKILLS = 10;

type FieldsProps<T> = {
  question: T;
  /** rearranged avisa que os itens mudaram de posição, e os erros da API deixam de apontar para eles. */
  onChange: (question: T, rearranged?: boolean) => void;
  error: (field: string) => string | undefined;
};

type QuestionEditorProps = FieldsProps<DraftQuestion> & {
  index: number;
  count: number;
  autoFocus: boolean;
  onMove: (step: -1 | 1) => void;
  onRemove: () => void;
};

export function QuestionEditor(props: QuestionEditorProps) {
  const { question, index, count, autoFocus, error, onChange, onMove, onRemove } = props;
  const name = `questão ${index + 1}`;
  return (
    <li>
      <fieldset className="min-w-0 space-y-4 rounded-xl border border-line bg-canvas p-4">
        <legend className="px-1 font-bold">
          Questão {index + 1}: {QUESTION_NAMES[question.type]}
        </legend>
        <FieldAlert>{error("type") ?? error("questionKey") ?? error("body") ?? error("answerKey")}</FieldAlert>
        <TextArea
          label="Pergunta"
          hint={MARKDOWN_HINT}
          rows={3}
          maxLength={5000}
          autoFocus={autoFocus}
          value={question.prompt}
          onChange={(event) => onChange({ ...question, prompt: event.target.value })}
          error={error("prompt")}
        />
        <AnswerKeyFields question={question} onChange={onChange} error={error} />
        <TextArea
          label="Dica (opcional)"
          hint="Aparece depois do primeiro erro. Ajude sem entregar a resposta."
          rows={2}
          maxLength={1000}
          value={question.hint}
          onChange={(event) => onChange({ ...question, hint: event.target.value })}
          error={error("hint")}
        />
        <TextArea
          label="Explicação"
          hint="Por que a resposta é essa. Aparece depois do acerto ou do terceiro erro."
          rows={3}
          maxLength={5000}
          value={question.explanation}
          onChange={(event) => onChange({ ...question, explanation: event.target.value })}
          error={error("explanation")}
        />
        <SkillPicker
          chosen={question.skillIds}
          onChange={(skillIds) => onChange({ ...question, skillIds })}
          error={error("skillIds")}
        />
        <div className="flex flex-wrap gap-2">
          <SmallButton aria-label={`Mover ${name} para cima`} inactive={index === 0} onClick={() => onMove(-1)}>
            ↑
          </SmallButton>
          <SmallButton aria-label={`Mover ${name} para baixo`} inactive={index === count - 1} onClick={() => onMove(1)}>
            ↓
          </SmallButton>
          <SmallButton aria-label={`Remover ${name}`} onClick={onRemove}>
            Remover
          </SmallButton>
        </div>
      </fieldset>
    </li>
  );
}

function AnswerKeyFields({ question, ...props }: FieldsProps<DraftQuestion>) {
  switch (question.type) {
    case "SINGLE_CHOICE":
    case "MULTIPLE_CHOICE":
      return <ChoiceFields question={question} {...props} />;
    case "FILL_BLANK":
      return <BlankFields question={question} {...props} />;
    case "ORDER_BLOCKS":
      return <OrderFields question={question} {...props} />;
  }
}

function ChoiceFields({ question, onChange, error }: FieldsProps<ChoiceDraft>) {
  const id = useId();
  const { options } = question;
  const single = question.type === "SINGLE_CHOICE";
  const missing = error("answerKey.correctOptionIds");
  const update = (option: DraftOption, changes: Partial<DraftOption>) =>
    onChange({ ...question, options: options.map((other) => (other === option ? { ...other, ...changes } : other)) });
  return (
    <div className="space-y-4">
      <p id={`${id}-hint`} className="text-sm text-muted">
        {single ? "Marque a alternativa certa." : "Marque todas as alternativas certas."} Para mostrar código, escreva-o
        entre crases: `int x`. O comentário aparece para quem escolher aquela alternativa.
      </p>
      <FieldAlert>{error("body.options") ?? missing ?? error("answerKey.feedbackByOption")}</FieldAlert>
      {options.map((option, index) => {
        const name = `alternativa ${index + 1}`;
        return (
          <div key={option.id} className="space-y-3 rounded-xl border border-line bg-page p-3">
            <label className="inline-flex min-h-11 cursor-pointer items-center gap-3 font-semibold">
              <input
                type={single ? "radio" : "checkbox"}
                name={id}
                aria-label={`A ${name} está certa`}
                aria-invalid={missing ? true : undefined}
                aria-describedby={`${id}-hint`}
                checked={option.correct}
                onChange={(event) =>
                  onChange({
                    ...question,
                    options: options.map((other) => {
                      if (other === option) return { ...other, correct: event.target.checked };
                      return single ? { ...other, correct: false } : other;
                    }),
                  })
                }
                className="size-5 accent-control focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
              />
              Certa
            </label>
            <TextArea
              label={`Alternativa ${index + 1}`}
              rows={1}
              maxLength={1000}
              value={option.content}
              onChange={(event) => update(option, { content: event.target.value })}
              error={error(`body.options[${index}].content`)}
            />
            <TextField
              label={`Comentário da ${name} (opcional)`}
              maxLength={1000}
              value={option.feedback}
              onChange={(event) => update(option, { feedback: event.target.value })}
              error={error(`answerKey.feedbackByOption[${option.id}]`)}
            />
            <SmallButton
              aria-label={`Remover ${name}`}
              inactive={options.length <= 2}
              onClick={() => onChange({ ...question, options: options.filter((other) => other !== option) }, true)}
            >
              Remover
            </SmallButton>
          </div>
        );
      })}
      <SmallButton
        inactive={options.length >= MAX_OPTIONS}
        onClick={() => onChange({ ...question, options: [...options, newOption()] })}
      >
        Acrescentar alternativa
      </SmallButton>
    </div>
  );
}

function BlankFields({ question, onChange, error }: FieldsProps<BlankDraft>) {
  const text = useRef<HTMLTextAreaElement>(null);
  const { template, language, blanks } = question;
  const update = (id: string, changes: Partial<DraftBlank>) =>
    onChange({ ...question, blanks: { ...blanks, [id]: { ...(blanks[id] ?? EMPTY_BLANK), ...changes } } });

  function insertBlank() {
    const area = text.current;
    if (!area) return;
    const marker = `{{${nextBlank(template)}}}`;
    const end = area.selectionStart + marker.length;
    // Na hora, e não no próximo desenho da tela: senão a tecla seguinte ao clique se perderia.
    flushSync(() =>
      onChange({
        ...question,
        template: template.slice(0, area.selectionStart) + marker + template.slice(area.selectionEnd),
      }),
    );
    area.focus();
    area.setSelectionRange(end, end);
  }

  return (
    <div className="space-y-4">
      <SelectField
        label="Linguagem"
        value={language}
        onChange={(event) => onChange({ ...question, language: event.target.value })}
        options={languageOptions(language)}
        error={error("body.language")}
      />
      <TextArea
        ref={text}
        label="Texto com lacunas"
        hint="Marque cada lacuna com um número: {{1}}, {{2}}…"
        code
        rows={5}
        maxLength={5000}
        value={template}
        onChange={(event) => onChange({ ...question, template: event.target.value })}
        error={error("body.template") ?? error("body.blanks") ?? error("answerKey.blanks")}
      />
      <SmallButton onClick={insertBlank}>Inserir lacuna</SmallButton>
      {blankIds(template).map((id) => {
        const blank = blanks[id] ?? EMPTY_BLANK;
        const field = `answerKey.blanks[${id}].accepted`;
        const lineError = blank.accepted.split("\n").map((_, line) => error(`${field}[${line}]`));
        return (
          <div key={id} className="space-y-3 rounded-xl border border-line bg-page p-3">
            <TextArea
              label={`Respostas aceitas na lacuna ${id}`}
              hint="Uma por linha. Espaços sobrando não contam."
              code
              rows={2}
              value={blank.accepted}
              onChange={(event) => update(id, { accepted: event.target.value })}
              error={error(field) ?? lineError.find(Boolean)}
            />
            <Checkbox
              checked={blank.caseSensitive}
              onChange={(event) => update(id, { caseSensitive: event.target.checked })}
            >
              Diferenciar maiúsculas de minúsculas na lacuna {id}
            </Checkbox>
          </div>
        );
      })}
    </div>
  );
}

function OrderFields({ question, onChange, error }: FieldsProps<OrderDraft>) {
  const { blocks, otherOrders, language } = question;
  const body: OrderBody = { blocks, language };
  return (
    <div className="space-y-4">
      <SelectField
        label="Linguagem"
        value={language}
        onChange={(event) => onChange({ ...question, language: event.target.value })}
        options={languageOptions(language)}
        error={error("body.language")}
      />
      <p className="text-sm text-muted">Escreva os blocos na ordem certa. O aluno os recebe embaralhados.</p>
      <FieldAlert>{error("body.blocks") ?? error("answerKey.acceptedOrders")}</FieldAlert>
      <ol className="space-y-3">
        {blocks.map((block, index) => {
          const name = `bloco de ordenar ${index + 1}`;
          const step = (by: -1 | 1) => onChange({ ...question, blocks: move(blocks, index, index + by) }, true);
          return (
            <li key={block.id} className="space-y-3 rounded-xl border border-line bg-page p-3">
              <TextArea
                label={`Bloco de ordenar ${index + 1}`}
                code={language !== "text"}
                rows={1}
                maxLength={1000}
                value={block.content}
                onChange={(event) =>
                  onChange({
                    ...question,
                    blocks: blocks.map((other) =>
                      other === block ? { ...other, content: event.target.value } : other,
                    ),
                  })
                }
                error={error(`body.blocks[${index}].content`)}
              />
              <div className="flex flex-wrap gap-2">
                <SmallButton aria-label={`Mover ${name} para cima`} inactive={index === 0} onClick={() => step(-1)}>
                  ↑
                </SmallButton>
                <SmallButton
                  aria-label={`Mover ${name} para baixo`}
                  inactive={index === blocks.length - 1}
                  onClick={() => step(1)}
                >
                  ↓
                </SmallButton>
                <SmallButton
                  aria-label={`Remover ${name}`}
                  inactive={blocks.length <= 2}
                  onClick={() =>
                    onChange(
                      {
                        ...question,
                        blocks: blocks.filter((other) => other !== block),
                        otherOrders: otherOrders.map((order) => order.filter((id) => id !== block.id)),
                      },
                      true,
                    )
                  }
                >
                  Remover
                </SmallButton>
              </div>
            </li>
          );
        })}
      </ol>
      <SmallButton
        inactive={blocks.length >= MAX_BLOCKS}
        onClick={() => {
          const block = newOrderBlock();
          onChange({
            ...question,
            blocks: [...blocks, block],
            otherOrders: otherOrders.map((order) => [...order, block.id]),
          });
        }}
      >
        Acrescentar bloco de ordenar
      </SmallButton>
      {otherOrders.map((order, index) => {
        const label = `Outra ordem aceita ${index + 1}`;
        return (
          <div
            key={index}
            role="group"
            aria-label={label}
            className="space-y-3 rounded-xl border border-line bg-page p-3"
          >
            <p className="font-semibold">{label}</p>
            <OrderBlocks
              body={body}
              value={order}
              label={label}
              onChange={(next) =>
                onChange({ ...question, otherOrders: otherOrders.map((other) => (other === order ? next : other)) })
              }
            />
            <SmallButton
              aria-label={`Remover outra ordem aceita ${index + 1}`}
              onClick={() => onChange({ ...question, otherOrders: otherOrders.filter((other) => other !== order) })}
            >
              Remover
            </SmallButton>
          </div>
        );
      })}
      <SmallButton
        inactive={otherOrders.length >= MAX_ORDERS - 1}
        onClick={() => onChange({ ...question, otherOrders: [...otherOrders, blocks.map((block) => block.id)] })}
      >
        Aceitar também outra ordem
      </SmallButton>
    </div>
  );
}

type SkillPickerProps = { chosen: string[]; onChange: (skillIds: string[]) => void; error?: string };

function SkillPicker({ chosen, onChange, error }: SkillPickerProps) {
  const { data: skills, error: failure } = useSkills();
  if (failure) return <FieldAlert>{`As habilidades não carregaram. ${failure.message}`}</FieldAlert>;
  if (!skills) return null;
  if (skills.length === 0) {
    return (
      <p className="text-sm text-muted">
        Para ligar a questão a uma habilidade, <TextLink to="/painel/habilidades/nova">cadastre a primeira</TextLink>.
      </p>
    );
  }
  const available = skills.filter((skill) => !chosen.includes(skill.id));
  return (
    <div className="space-y-2">
      {available.length > 0 && chosen.length < MAX_SKILLS && (
        <SelectField
          label="Habilidades (opcional)"
          hint="O que esta questão treina. Conta para o desempenho do aluno por assunto."
          value=""
          onChange={(event) => {
            if (event.target.value) onChange([...chosen, event.target.value]);
          }}
          options={[
            { value: "", label: "Escolha uma habilidade" },
            ...available.map((skill) => ({ value: skill.id, label: skill.name })),
          ]}
          error={error}
        />
      )}
      {chosen.length > 0 && (
        <ul aria-label="Habilidades escolhidas" className="flex flex-wrap gap-2">
          {skills
            .filter((skill) => chosen.includes(skill.id))
            .map((skill) => (
              <li key={skill.id} className="flex items-center gap-2 rounded-lg border border-line pl-3">
                <span className="min-w-0 break-words">{skill.name}</span>
                <SmallButton
                  aria-label={`Tirar ${skill.name}`}
                  onClick={() => onChange(chosen.filter((id) => id !== skill.id))}
                >
                  Tirar
                </SmallButton>
              </li>
            ))}
        </ul>
      )}
    </div>
  );
}
