import type { components } from "@devquest/api-contracts";
import { blankIds, type QuestionType } from "../lesson/answers.ts";

export type AdminQuestion = components["schemas"]["AdminQuestion"];

export type DraftOption = { id: string; content: string; feedback: string; correct: boolean };
/** Uma resposta por linha. */
export type DraftBlank = { accepted: string; caseSensitive: boolean };
type Common = { key: string; prompt: string; hint: string; explanation: string; skillIds: string[] };
export type ChoiceDraft = Common & { type: "SINGLE_CHOICE" | "MULTIPLE_CHOICE"; options: DraftOption[] };
export type BlankDraft = Common & {
  type: "FILL_BLANK";
  template: string;
  language: string;
  /** Guarda também a lacuna que saiu do texto, para a resposta voltar com ela se foi só recortada. */
  blanks: Record<string, DraftBlank>;
};
export type OrderDraft = Common & {
  type: "ORDER_BLOCKS";
  language: string;
  /** Na ordem certa. */
  blocks: { id: string; content: string }[];
  otherOrders: string[][];
};
/** A questão como o formulário a mostra: o gabarito fica junto do item a que se refere. key é o questionKey. */
export type DraftQuestion = ChoiceDraft | BlankDraft | OrderDraft;

export const QUESTION_NAMES: Record<QuestionType, string> = {
  SINGLE_CHOICE: "Uma resposta certa",
  MULTIPLE_CHOICE: "Várias respostas certas",
  FILL_BLANK: "Preencher lacunas",
  ORDER_BLOCKS: "Ordenar blocos",
};

const newId = () => crypto.randomUUID();
export const newOption = (): DraftOption => ({ id: newId(), content: "", feedback: "", correct: false });
export const newOrderBlock = () => ({ id: newId(), content: "" });
export const EMPTY_BLANK: DraftBlank = { accepted: "", caseSensitive: true };

export function newQuestion(type: QuestionType): DraftQuestion {
  const common: Common = { key: newId(), prompt: "", hint: "", explanation: "", skillIds: [] };
  switch (type) {
    case "SINGLE_CHOICE":
    case "MULTIPLE_CHOICE":
      return { ...common, type, options: [newOption(), newOption(), newOption()] };
    case "FILL_BLANK":
      return { ...common, type, template: "", language: "java", blanks: {} };
    case "ORDER_BLOCKS":
      return {
        ...common,
        type,
        language: "text",
        blocks: [newOrderBlock(), newOrderBlock(), newOrderBlock()],
        otherOrders: [],
      };
  }
}

export function toDraftQuestion(question: AdminQuestion): DraftQuestion {
  const { type, body, answerKey } = question;
  const common: Common = {
    key: question.questionKey ?? newId(),
    prompt: question.prompt,
    hint: question.hint ?? "",
    explanation: question.explanation,
    skillIds: question.skillIds,
  };
  if ((type === "SINGLE_CHOICE" || type === "MULTIPLE_CHOICE") && "options" in body && "correctOptionIds" in answerKey) {
    const options = body.options.map((option) => ({
      ...option,
      feedback: answerKey.feedbackByOption?.[option.id] ?? "",
      correct: answerKey.correctOptionIds.includes(option.id),
    }));
    return { ...common, type, options };
  }
  if (type === "FILL_BLANK" && "template" in body && "blanks" in answerKey) {
    const blanks = Object.fromEntries(
      Object.entries(answerKey.blanks).map(([id, blank]) => [
        id,
        { accepted: blank.accepted.join("\n"), caseSensitive: blank.caseSensitive ?? true },
      ]),
    );
    return { ...common, type, template: body.template, language: body.language ?? "text", blanks };
  }
  if (type === "ORDER_BLOCKS" && "blocks" in body && "acceptedOrders" in answerKey) {
    const [main = [], ...otherOrders] = answerKey.acceptedOrders;
    const blocks = body.blocks.toSorted((a, b) => main.indexOf(a.id) - main.indexOf(b.id));
    return { ...common, type, language: body.language ?? "text", blocks, otherOrders };
  }
  throw new Error(`Questão ${common.key} fora do formato ${type}`);
}

const filled = (lines: string) => lines.split("\n").filter((line) => line.trim() !== "");

export function toQuestionInput(draft: DraftQuestion): AdminQuestion {
  const common = {
    questionKey: draft.key,
    type: draft.type,
    prompt: draft.prompt,
    hint: draft.hint.trim() === "" ? null : draft.hint,
    explanation: draft.explanation,
    skillIds: draft.skillIds,
  };
  switch (draft.type) {
    case "SINGLE_CHOICE":
    case "MULTIPLE_CHOICE":
      return {
        ...common,
        body: { options: draft.options.map(({ id, content }) => ({ id, content })) },
        answerKey: {
          correctOptionIds: draft.options.filter((option) => option.correct).map((option) => option.id),
          feedbackByOption: Object.fromEntries(
            draft.options.filter((option) => option.feedback.trim()).map((option) => [option.id, option.feedback]),
          ),
        },
      };
    case "FILL_BLANK": {
      const ids = blankIds(draft.template);
      return {
        ...common,
        body: { template: draft.template, language: draft.language, blanks: ids.map((id) => ({ id })) },
        answerKey: {
          blanks: Object.fromEntries(
            ids.map((id) => {
              const { accepted, caseSensitive } = draft.blanks[id] ?? EMPTY_BLANK;
              return [id, { accepted: filled(accepted), caseSensitive }];
            }),
          ),
        },
      };
    }
    case "ORDER_BLOCKS":
      return {
        ...common,
        body: { blocks: draft.blocks, language: draft.language },
        answerKey: { acceptedOrders: [draft.blocks.map((block) => block.id), ...draft.otherOrders] },
      };
  }
}

/** O menor número ainda livre no texto. */
export function nextBlank(template: string): string {
  const used = blankIds(template);
  let next = 1;
  while (used.includes(String(next))) next++;
  return String(next);
}

/**
 * Embaralha para a prévia. Segue o código dos blocos, que é sorteado, para a ordem não pular a cada letra digitada;
 * se cair em uma ordem aceita, gira um bloco por vez até sair dela.
 */
export function shuffled(ids: string[], acceptedOrders: string[][]): string[] {
  const accepted = new Set(acceptedOrders.map((order) => order.join()));
  let order = ids.toSorted();
  for (let turn = 1; turn < ids.length && accepted.has(order.join()); turn++) {
    order = [...order.slice(1), order[0]!];
  }
  return order;
}
