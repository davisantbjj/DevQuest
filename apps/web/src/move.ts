/** Leva um item de uma posição para outra, sem mexer na lista original. */
export function move<T>(items: readonly T[], from: number, to: number): T[] {
  const result = [...items];
  result.splice(to, 0, ...result.splice(from, 1));
  return result;
}
