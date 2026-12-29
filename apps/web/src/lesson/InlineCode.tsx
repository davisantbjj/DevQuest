/** Texto simples em que um trecho entre crases aparece como código. Nada mais é interpretado: "2 * 3 * 4" fica igual. */
export function InlineCode({ children }: { children: string }) {
  return (
    <span className="break-words whitespace-pre-wrap">
      {children.split(/`([^`]+)`/).map((part, index) =>
        // Com um grupo na expressão, o que estava entre crases fica nas posições ímpares.
        index % 2 === 1 ? (
          <code key={index} className="rounded bg-surface px-1.5 py-0.5 font-mono text-[0.9em]">
            {part}
          </code>
        ) : (
          part
        ),
      )}
    </span>
  );
}
