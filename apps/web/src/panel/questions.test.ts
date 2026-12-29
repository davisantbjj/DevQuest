import { expect, test } from "vitest";
import { blankIds } from "../lesson/answers.ts";
import {
  type AdminQuestion,
  type BlankDraft,
  newQuestion,
  nextBlank,
  shuffled,
  toDraftQuestion,
  toQuestionInput,
} from "./questions.ts";

const common = { prompt: "Qual?", hint: null, explanation: "Porque sim.", skillIds: ["s1"] };
const QUESTIONS: AdminQuestion[] = [
  {
    ...common,
    questionKey: "q1",
    type: "MULTIPLE_CHOICE",
    hint: "Pense.",
    body: {
      options: [
        { id: "a", content: "Um" },
        { id: "b", content: "Dois" },
      ],
    },
    answerKey: { correctOptionIds: ["a", "b"], feedbackByOption: { b: "Isso." } },
  },
  {
    ...common,
    questionKey: "q2",
    type: "FILL_BLANK",
    body: { template: "{{2}} = {{1}};", language: "java", blanks: [{ id: "2" }, { id: "1" }] },
    answerKey: {
      blanks: { "1": { accepted: ["0", "0L"], caseSensitive: false }, "2": { accepted: ["x"], caseSensitive: true } },
    },
  },
  {
    ...common,
    questionKey: "q3",
    type: "ORDER_BLOCKS",
    body: {
      language: "text",
      blocks: [
        { id: "a", content: "Um" },
        { id: "b", content: "Dois" },
      ],
    },
    answerKey: {
      acceptedOrders: [
        ["a", "b"],
        ["b", "a"],
      ],
    },
  },
];

test.each(QUESTIONS)("abrir e salvar sem mexer não muda a questão $type", (question) => {
  expect(toQuestionInput(toDraftQuestion(question))).toEqual(question);
});

test("a ordem certa vem do gabarito, e não da ordem em que os blocos foram gravados", () => {
  const question = { ...QUESTIONS[2]!, answerKey: { acceptedOrders: [["b", "a"]] } };
  expect(toDraftQuestion(question)).toMatchObject({ blocks: [{ id: "b" }, { id: "a" }], otherOrders: [] });
});

test("lacuna recortada e colada de volta não perde a resposta", () => {
  const draft: BlankDraft = {
    ...(newQuestion("FILL_BLANK") as BlankDraft),
    template: "int x;",
    blanks: { "1": { accepted: "x\n\n  \ny", caseSensitive: true } },
  };
  expect(toQuestionInput(draft).answerKey).toEqual({ blanks: {} });
  expect(toQuestionInput({ ...draft, template: "int {{1}};" }).answerKey).toEqual({
    blanks: { "1": { accepted: ["x", "y"], caseSensitive: true } },
  });
});

test("só conta como lacuna um número de 1 a 99 entre chaves duplas", () => {
  expect(blankIds("{{2}} {{1}} {{2}} {{0}} {{100}} {{ 3 }} {{x}} {4}")).toEqual(["2", "1"]);
  expect(nextBlank("{{1}} {{3}}")).toBe("2");
});

test("a prévia nunca mostra os blocos já em uma ordem aceita", () => {
  expect(shuffled(["b", "a"], [["b", "a"]])).toEqual(["a", "b"]);
  expect(shuffled(["a", "b", "c"], [["a", "b", "c"], ["b", "c", "a"]])).toEqual(["c", "a", "b"]);
});
