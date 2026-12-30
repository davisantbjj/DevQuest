import { type ComponentProps, type ReactNode, useId, useState } from "react";

const FOCUS = "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus";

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
        <p id={`${id}-hint`} className="text-sm text-muted">
          {hint}
        </p>
      )}
      <div className="flex gap-2">
        <input
          {...input}
          id={id}
          aria-invalid={error ? true : undefined}
          aria-describedby={described || undefined}
          className={`min-h-12 w-full min-w-0 rounded-xl border border-field bg-page px-3 text-base aria-invalid:border-danger ${FOCUS}`}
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
          className={`min-h-12 w-24 shrink-0 rounded-xl border border-field text-sm font-semibold hover:bg-surface ${FOCUS}`}
        >
          {visible ? "Ocultar" : "Mostrar"}
        </button>
      }
    />
  );
}

type Option = { value: string; label: string; hint?: string };

type SelectProps = Omit<ComponentProps<"select">, "className" | "id"> & {
  label: string;
  hint?: string;
  error?: string;
  options: Option[];
};

export function SelectField({ label, hint, error, options, ...select }: SelectProps) {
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
      <select
        {...select}
        id={id}
        aria-invalid={error ? true : undefined}
        aria-describedby={described || undefined}
        className={`min-h-12 w-full rounded-xl border border-field bg-page px-3 text-base aria-invalid:border-danger ${FOCUS}`}
      >
        {options.map((option) => (
          <option key={option.value} value={option.value}>
            {option.label}
          </option>
        ))}
      </select>
      <FieldError id={`${id}-error`}>{error}</FieldError>
    </div>
  );
}

type RadioGroupProps = {
  legend: string;
  name: string;
  options: Option[];
  error?: string;
  /** Com onChange, quem usa guarda a escolha; sem ele, basta defaultValue. */
  value?: string;
  defaultValue?: string;
  onChange?: (value: string) => void;
};

export function RadioGroup({ legend, name, options, error, value, defaultValue, onChange }: RadioGroupProps) {
  const id = useId();
  return (
    // tabIndex: o formulário leva o foco até aqui quando falta a resposta.
    <fieldset
      role="radiogroup"
      tabIndex={-1}
      aria-invalid={error ? true : undefined}
      aria-describedby={error && `${id}-error`}
      className={`space-y-2 rounded-lg ${FOCUS}`}
    >
      <legend className="pb-1.5 font-semibold">{legend}</legend>
      {options.map((option) => (
        <OptionBox
          key={option.value}
          type="radio"
          name={name}
          option={option}
          {...(onChange
            ? { checked: value === option.value, onChange: () => onChange(option.value) }
            : { defaultChecked: defaultValue === option.value })}
        />
      ))}
      <FieldError id={`${id}-error`}>{error}</FieldError>
    </fieldset>
  );
}

type CheckboxGroupProps = { legend: string; hint?: string; name: string; options: Option[]; defaultValues?: string[] };

export function CheckboxGroup({ legend, hint, name, options, defaultValues }: CheckboxGroupProps) {
  const id = useId();
  return (
    <fieldset aria-describedby={hint && id} className="space-y-2">
      <legend className="font-semibold">{legend}</legend>
      {hint && (
        <p id={id} className="text-sm text-muted">
          {hint}
        </p>
      )}
      {options.map((option) => (
        <OptionBox
          key={option.value}
          type="checkbox"
          name={name}
          option={option}
          defaultChecked={defaultValues?.includes(option.value)}
        />
      ))}
    </fieldset>
  );
}

type OptionBoxProps = ComponentProps<"input"> & { option: { value: string; label: ReactNode; hint?: string } };

/** Uma opção em que a caixa inteira é clicável. */
export function OptionBox({ option, ...input }: OptionBoxProps) {
  const id = useId();
  return (
    <label className="flex min-h-12 cursor-pointer items-start gap-3 rounded-xl border-2 border-line bg-page px-4 py-3 transition-colors duration-100 hover:border-field hover:bg-surface has-checked:border-control has-checked:bg-success-soft has-disabled:cursor-default">
      <input
        {...input}
        value={option.value}
        aria-labelledby={`${id}-label`}
        aria-describedby={option.hint && `${id}-hint`}
        className={`mt-0.5 size-5 shrink-0 accent-control ${FOCUS}`}
      />
      <span className="min-w-0 break-words">
        <span id={`${id}-label`}>{option.label}</span>
        {option.hint && (
          <span id={`${id}-hint`} className="block text-sm text-muted">
            {option.hint}
          </span>
        )}
      </span>
    </label>
  );
}

type CheckboxProps = Omit<ComponentProps<"input">, "className" | "id" | "type"> & { error?: string };

export function Checkbox({ error, children, ...input }: CheckboxProps) {
  const id = useId();
  return (
    <div className="space-y-1.5">
      <div className="flex items-start gap-3">
        <input
          {...input}
          id={id}
          type="checkbox"
          aria-invalid={error ? true : undefined}
          aria-describedby={error && `${id}-error`}
          className={`mt-0.5 size-5 shrink-0 accent-control ${FOCUS}`}
        />
        <label htmlFor={id}>{children}</label>
      </div>
      <FieldError id={`${id}-error`}>{error}</FieldError>
    </div>
  );
}

function FieldError({ id, children }: { id: string; children?: string }) {
  return children ? (
    <p id={id} className="text-sm font-medium text-danger">
      {children}
    </p>
  ) : null;
}
