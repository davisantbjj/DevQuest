import { expect, test } from "vitest";
import type { AdminPath } from "./panel.ts";
import { dropPosition, move, placeUnit, stepUnit } from "./tree.ts";
import { toSlug } from "./slug.ts";

const unit = (id: string) => ({ id, title: id, lessons: [] });
const MODULES: AdminPath["modules"] = [
  { id: "m1", title: "Um", units: [unit("a"), unit("b")] },
  { id: "m2", title: "Dois", units: [] },
  { id: "m3", title: "Três", units: [unit("c")] },
];
const ids = (modules: AdminPath["modules"] | null) => modules?.map((module) => module.units.map((item) => item.id).join(""));

test("a unidade anda dentro do módulo e passa para o vizinho na ponta", () => {
  expect(ids(stepUnit(MODULES, "a", 1))).toEqual(["ba", "", "c"]);
  expect(ids(stepUnit(MODULES, "b", 1))).toEqual(["a", "b", "c"]);
  expect(ids(stepUnit(MODULES, "c", -1))).toEqual(["ab", "c", ""]);
  expect(stepUnit(MODULES, "a", -1)).toBeNull();
  expect(stepUnit(MODULES, "c", 1)).toBeNull();
});

test("soltar conta a posição sem o item arrastado", () => {
  expect(dropPosition(["a", "b", "c"], "a", "c", false)).toBe(1);
  expect(dropPosition(["a", "b", "c"], "a", "c", true)).toBe(2);
  expect(dropPosition(["a", "b", "c"], "c", "a", false)).toBe(0);
  expect(dropPosition(["a", "b"], "x", "m1", true)).toBe(2);
  expect(ids(placeUnit(MODULES, "c", 0, 1))).toEqual(["acb", "", ""]);
  expect(move(["a", "b", "c"], 0, 2)).toEqual(["b", "c", "a"]);
});

test("o endereço sai do título sem acento nem símbolo", () => {
  expect(toSlug("  Lógica de programação: 1ª parte! ")).toBe("logica-de-programacao-1-parte");
  expect(toSlug("!!!")).toBe("");
});
