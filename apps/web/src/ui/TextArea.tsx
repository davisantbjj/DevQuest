import { type ComponentProps, useId } from "react";

type TextAreaProps = Omit<ComponentProps<"textarea">, "className" | "id"> & {
  label: string;
  hint?: string;
  error?: string;
  /** Para escrever código: fonte de código, sem corretor. */
  code?: boolean;
};

export function TextArea({ label, hint, error, rows = 4, code = false, ...textarea }: TextAreaProps) {
  const id = useId();
  const described = [hint && `${id}-hint`, error && `${id}-error`].filter(Boolean).join(" ");
  return (
    <div className="space-y-1.5">
      <label htmlFor={id} className="block font-semibold">
        {label}
      </label>
      {hint && (
        <p id={`${id}-hint`} className="text-sm text-muted">
          {hint}
        </p>
      )}
      <textarea
        {...(code && { spellCheck: false, autoCapitalize: "none", autoCorrect: "off" })}
        {...textarea}
        id={id}
        rows={rows}
        aria-invalid={error ? true : undefined}
        aria-describedby={described || undefined}
        className={`block w-full rounded-lg border border-field bg-page px-3 py-2 text-base focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus aria-invalid:border-danger ${code ? "font-mono" : ""}`}
      />
      {error && (
        <p id={`${id}-error`} className="text-sm font-medium text-danger">
          {error}
        </p>
      )}
    </div>
  );
}
