import type { ContentBlock } from "../lesson/LessonView.tsx";
import type { AdminVersion, VersionInput } from "./lessons.ts";
import { type DraftQuestion, toDraftQuestion, toQuestionInput } from "./questions.ts";

export const MARKDOWN_HINT =
  "Aceita Markdown: **negrito**, *itálico*, `código`, listas, tabelas e [links](https://…).";

/** key identifica o bloco na tela enquanto ele muda de lugar; não vai para a API. */
export type Keyed<T> = T & { key: string };
export type DraftBlock = Keyed<ContentBlock>;
export type Draft = Pick<VersionInput, "title" | "objective"> & {
  /** Texto do campo, que pode estar vazio enquanto a pessoa digita. */
  estimatedMinutes: string;
  xpReward: string;
  content: DraftBlock[];
  references: Keyed<VersionInput["references"][number]>[];
  questions: DraftQuestion[];
};

export const BLOCK_NAMES: Record<ContentBlock["type"], string> = {
  TEXT: "Texto",
  CODE: "Código",
  IMAGE: "Imagem",
  CALLOUT: "Destaque",
};

const newKey = () => crypto.randomUUID();
const keyed = <T extends object>(item: T): Keyed<T> => ({ ...item, key: newKey() });

function unkeyed<T extends { key: string }>({ key, ...item }: T): Omit<T, "key"> {
  void key;
  return item;
}

export function toDraft(version: AdminVersion): Draft {
  return {
    title: version.title,
    objective: version.objective,
    estimatedMinutes: String(version.estimatedMinutes),
    xpReward: String(version.xpReward),
    content: version.content.map(keyed),
    references: version.references.map(keyed),
    questions: version.questions.map(toDraftQuestion),
  };
}

export function toInput(draft: Draft): Omit<VersionInput, "lockVersion"> {
  return {
    title: draft.title,
    objective: draft.objective,
    // Vazio vira 0, que a API recusa com a explicação do limite.
    estimatedMinutes: Math.trunc(Number(draft.estimatedMinutes)),
    xpReward: draft.xpReward.trim() === "" ? -1 : Math.trunc(Number(draft.xpReward)),
    content: draft.content.map((block) => unkeyed(block) as ContentBlock),
    references: draft.references.map(unkeyed),
    questions: draft.questions.map(toQuestionInput),
  };
}

export function newBlock(type: ContentBlock["type"]): DraftBlock {
  const key = newKey();
  switch (type) {
    case "TEXT":
      return { key, type, markdown: "" };
    case "CODE":
      return { key, type, language: "text", code: "", caption: "" };
    case "IMAGE":
      return { key, type, assetId: "", url: "", altText: "", caption: "" };
    case "CALLOUT":
      return { key, type, tone: "TIP", markdown: "" };
  }
}

export const newReference = () => keyed({ title: "", url: "" });
