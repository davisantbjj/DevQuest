import { type ComponentProps, type ReactNode, useId, useState } from "react";

const FOCUS = "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700";

type FieldProps = Omit<ComponentProps<"input">, "className" | "id"> & {
  label: string;
  hint?: string;
  error?: string;
  /** Botão dentro do campo, à direita. */
  addon?: ReactNode;
};

export function TextField({ label, hint, error, addon, ...input }: FieldProps) {
  const id = useId();
  const described = [hint && `${id}-hint`, error && `${id}-error`].filter(Boolean).join(" ");

  return (
    <div className="space-y-1.5">
      <label htmlFor={id} className="block font-semibold">
        {label}
      </label>
      {hint && (
        <p id={`${id}-hint`} className="text-sm text-slate-700">
          {hint}
        </p>
      )}
      <div className="flex gap-2">
        <input
          {...input}
          id={id}
          aria-invalid={error ? true : undefined}
          aria-describedby={described || undefined}
          className={`min-h-11 w-full min-w-0 rounded-lg border border-slate-500 bg-white px-3 text-base aria-invalid:border-red-700 ${FOCUS}`}
        />
        {addon}
      </div>
      <FieldError id={`${id}-error`}>{error}</FieldError>
    </div>
  );
}

export function PasswordField(props: Omit<FieldProps, "type" | "addon">) {
  const [visible, setVisible] = useState(false);
  return (
    <TextField
      {...props}
      type={visible ? "text" : "password"}
      autoCapitalize="none"
      spellCheck={false}
      addon={
        <button
          type="button"
          aria-pressed={visible}
          aria-label="Mostrar senha"
          onClick={() => setVisible(!visible)}
          className={`min-h-11 w-24 shrink-0 rounded-lg border border-slate-400 text-sm font-semibold hover:bg-slate-100 ${FOCUS}`}
        >
          {visible ? "Ocultar" : "Mostrar"}
        </button>
      }
    />
  );
}

export function Checkbox({ name, error, children }: { name: string; error?: string; children: ReactNode }) {
  const id = useId();
  return (
    <div className="space-y-1.5">
      <div className="flex items-start gap-3">
        <input
          id={id}
          name={name}
          type="checkbox"
          aria-invalid={error ? true : undefined}
          aria-describedby={error && `${id}-error`}
          className={`mt-0.5 size-5 shrink-0 accent-teal-700 ${FOCUS}`}
        />
        <label htmlFor={id}>{children}</label>
      </div>
      <FieldError id={`${id}-error`}>{error}</FieldError>
    </div>
  );
}

function FieldError({ id, children }: { id: string; children?: string }) {
  return children ? (
    <p id={id} className="text-sm font-medium text-red-700">
      {children}
    </p>
  ) : null;
}
