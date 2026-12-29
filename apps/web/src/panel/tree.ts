import type { AdminPath } from "./panel.ts";

export type Modules = AdminPath["modules"];
type Unit = Modules[number]["units"][number];

export function move<T>(items: readonly T[], from: number, to: number): T[] {
  const result = [...items];
  result.splice(to, 0, ...result.splice(from, 1));
  return result;
}

export function findUnit(modules: Modules, id: string): { module: number; unit: number } | null {
  for (const [module, { units }] of modules.entries()) {
    const unit = units.findIndex((item) => item.id === id);
    if (unit >= 0) return { module, unit };
  }
  return null;
}

/** Um passo para cima ou para baixo. Na ponta de um módulo, a unidade passa para o vizinho; sem vizinho, null. */
export function stepUnit(modules: Modules, id: string, step: -1 | 1): Modules | null {
  const at = findUnit(modules, id);
  if (!at) return null;
  const target = at.unit + step;
  if (target >= 0 && target < modules[at.module]!.units.length) return placeUnit(modules, id, at.module, target);
  const neighbor = modules[at.module + step];
  return neighbor ? placeUnit(modules, id, at.module + step, step === 1 ? 0 : neighbor.units.length) : null;
}

/** Tira a unidade de onde está e a põe na posição pedida, contada já sem ela. */
export function placeUnit(modules: Modules, id: string, module: number, position: number): Modules {
  const at = findUnit(modules, id);
  if (!at) return modules;
  const unit = modules[at.module]!.units[at.unit]!;
  return modules.map((item, index) => {
    const units = item.units.filter((other) => other.id !== id);
    if (index === module) units.splice(position, 0, unit);
    return { ...item, units };
  });
}

const flatUnits = (modules: Modules): Unit[] => modules.flatMap((module) => module.units);

export function findLesson(modules: Modules, id: string): { unit: Unit; lesson: number } | null {
  for (const unit of flatUnits(modules)) {
    const lesson = unit.lessons.findIndex((item) => item.id === id);
    if (lesson >= 0) return { unit, lesson };
  }
  return null;
}

/** Como stepUnit: na ponta de uma unidade, a lição passa para a vizinha, mesmo em outro módulo. */
export function stepLesson(modules: Modules, id: string, step: -1 | 1): Modules | null {
  const at = findLesson(modules, id);
  if (!at) return null;
  const target = at.lesson + step;
  if (target >= 0 && target < at.unit.lessons.length) return placeLesson(modules, id, at.unit.id, target);
  const units = flatUnits(modules);
  const neighbor = units[units.indexOf(at.unit) + step];
  return neighbor ? placeLesson(modules, id, neighbor.id, step === 1 ? 0 : neighbor.lessons.length) : null;
}

export function placeLesson(modules: Modules, id: string, unitId: string, position: number): Modules {
  const at = findLesson(modules, id);
  if (!at) return modules;
  const lesson = at.unit.lessons[at.lesson]!;
  return modules.map((module) => ({
    ...module,
    units: module.units.map((unit) => {
      const lessons = unit.lessons.filter((other) => other.id !== id);
      if (unit.id === unitId) lessons.splice(position, 0, lesson);
      return { ...unit, lessons };
    }),
  }));
}

/** Posição de quem foi solto antes ou depois de target, contada já sem ele. Fora da lista, vai para o fim. */
export function dropPosition(ids: readonly string[], dragged: string, target: string, after: boolean): number {
  const others = ids.filter((id) => id !== dragged);
  const index = others.indexOf(target);
  return index < 0 ? others.length : index + (after ? 1 : 0);
}
