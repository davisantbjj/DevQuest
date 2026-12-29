import type { components } from "@devquest/api-contracts";

type Schemas = components["schemas"];
export type QuestionType = Schemas["StudentQuestion"]["type"];
export type QuestionBody = Schemas["QuestionBody"];
export type ChoiceBody = Schemas["ChoiceBody"];
export type BlankBody = Schemas["BlankBody"];
export type OrderBody = Schemas["OrderBody"];
export type Answer = Schemas["Answer"];

export const INSTRUCTIONS: Record<QuestionType, string> = {
  SINGLE_CHOICE: "Escolha uma alternativa.",
  MULTIPLE_CHOICE: "Marque todas as alternativas certas.",
  FILL_BLANK: "Preencha as lacunas.",
  ORDER_BLOCKS: "Ponha os blocos na ordem certa.",
};

/** A resposta antes de o aluno mexer. Em ordenar, é a ordem em que os blocos chegaram. */
export function emptyAnswer(body: QuestionBody): Answer {
  if ("options" in body) return { optionIds: [] };
  if ("template" in body) return { blanks: Object.fromEntries(body.blanks.map(({ id }) => [id, ""])) };
  return { order: body.blocks.map(({ id }) => id) };
}

const MARKER = /\{\{([1-9][0-9]?)\}\}/;

/** Os textos ficam nas posições pares e os números das lacunas, nas ímpares. */
export const splitTemplate = (template: string) => template.split(MARKER);

/** Os números das lacunas marcadas no texto, sem repetir, na ordem em que aparecem. */
export const blankIds = (template: string) => [
  ...new Set(splitTemplate(template).filter((_, index) => index % 2 === 1)),
];

export const isCode = (language: string | undefined) => language !== undefined && language !== "text";
