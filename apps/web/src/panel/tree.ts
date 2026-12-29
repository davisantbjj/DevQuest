import type { AdminPath } from "./panel.ts";

type Modules = AdminPath["modules"];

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

/** Posição de quem foi solto antes ou depois de target, contada já sem ele. Fora da lista, vai para o fim. */
export function dropPosition(ids: readonly string[], dragged: string, target: string, after: boolean): number {
  const others = ids.filter((id) => id !== dragged);
  const index = others.indexOf(target);
  return index < 0 ? others.length : index + (after ? 1 : 0);
}
