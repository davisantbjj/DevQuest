import type { ComponentProps } from "react";

type SmallButtonProps = Omit<ComponentProps<"button">, "className" | "type"> & { inactive?: boolean };

/** Botão compacto para as linhas de uma lista. inactive ignora o clique sem tirar o foco, como o pending de Button. */
export function SmallButton({ inactive = false, onClick, ...props }: SmallButtonProps) {
  return (
    <button
      {...props}
      type="button"
      aria-disabled={inactive || undefined}
      onClick={(event) => {
        if (!inactive) onClick?.(event);
      }}
      className="inline-flex min-h-11 min-w-11 items-center justify-center rounded-lg border border-field bg-page px-2 text-sm font-semibold text-ink sm:px-3 hover:bg-surface aria-pressed:bg-surface focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus aria-disabled:cursor-default aria-disabled:border-line aria-disabled:text-muted aria-disabled:hover:bg-page"
    />
  );
}
