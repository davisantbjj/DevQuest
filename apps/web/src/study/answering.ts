import type { Answer, QuestionType } from "../lesson/answers.ts";

/** Diz o que falta para enviar a resposta, ou null. */
export function whatIsMissing(type: QuestionType, answer: Answer): string | null {
  if ("optionIds" in answer && answer.optionIds.length === 0) {
    return type === "MULTIPLE_CHOICE" ? "Marque ao menos uma alternativa." : "Escolha uma alternativa.";
  }
  if ("blanks" in answer && Object.values(answer.blanks).some((text) => !text.trim())) {
    return "Preencha todas as lacunas.";
  }
  return null;
}

/** A ordem em que as alternativas foram marcadas não importa. */
export function sameAnswer(a: Answer, b: Answer): boolean {
  if ("optionIds" in a && "optionIds" in b) {
    return a.optionIds.toSorted().join() === b.optionIds.toSorted().join();
  }
  if ("blanks" in a && "blanks" in b) {
    return Object.entries(a.blanks).every(([id, text]) => b.blanks[id] === text);
  }
  if ("order" in a && "order" in b) return a.order.join() === b.order.join();
  return false;
}
