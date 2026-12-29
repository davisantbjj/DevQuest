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
        <p id={`${id}-hint`} className="text-sm text-slate-700">
          {hint}
        </p>
      )}
      <select
        {...select}
        id={id}
        aria-invalid={error ? true : undefined}
        aria-describedby={described || undefined}
        className={`min-h-11 w-full rounded-lg border border-slate-500 bg-white px-3 text-base aria-invalid:border-red-700 ${FOCUS}`}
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
        <p id={id} className="text-sm text-slate-700">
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

function OptionBox({ option, ...input }: ComponentProps<"input"> & { option: Option }) {
  const id = useId();
  return (
    <label className="flex min-h-11 cursor-pointer items-start gap-3 rounded-lg border border-slate-400 px-3 py-2.5 hover:bg-slate-50 has-checked:border-teal-700 has-checked:bg-teal-50">
      <input
        {...input}
        value={option.value}
        aria-labelledby={`${id}-label`}
        aria-describedby={option.hint && `${id}-hint`}
        className={`mt-0.5 size-5 shrink-0 accent-teal-700 ${FOCUS}`}
      />
      <span>
        <span id={`${id}-label`}>{option.label}</span>
        {option.hint && (
          <span id={`${id}-hint`} className="block text-sm text-slate-700">
            {option.hint}
          </span>
        )}
      </span>
    </label>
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
