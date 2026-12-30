import type { ComponentProps } from "react";
import { Link } from "react-router";
import { Icon } from "./Icon.tsx";

const FOCUS = "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus";
/* A borda de baixo some quando o botão é apertado, e ele desce junto. */
const PRESS =
  "transition-[translate,box-shadow,background-color] duration-100 ease-out motion-reduce:transition-none active:translate-y-[3px]";
const SHAPE = `inline-flex min-h-12 items-center justify-center gap-2 rounded-xl px-6 text-center font-bold focus-visible:outline-2 focus-visible:outline-offset-4 ${PRESS}`;
const BASE = `${SHAPE} focus-visible:outline-focus`;
/** Para um link que sai do site, sem o Link do React Router. */
export const SECONDARY = `${BASE} border border-field bg-page text-ink shadow-[0_3px_0_var(--color-lip)] hover:bg-surface active:shadow-none`;
const VARIANTS = {
  primary: `${BASE} border-2 border-primary-edge bg-primary text-on-primary shadow-[0_3px_0_var(--color-primary-lip)] hover:bg-primary-strong active:shadow-none`,
  secondary: SECONDARY,
  /* Sobre a faixa amarela da marca. */
  onBrand: `${SHAPE} bg-on-brand text-brand shadow-[0_3px_0_rgb(29_27_22/0.35)] focus-visible:outline-on-brand hover:bg-on-brand/90 active:shadow-none`,
  onBrandOutline: `${SHAPE} border-2 border-on-brand text-on-brand focus-visible:outline-on-brand hover:bg-on-brand/10`,
};

type Variant = keyof typeof VARIANTS;

type ButtonProps = Omit<ComponentProps<"button">, "className"> & { variant?: Variant; pending?: boolean };

/** pending ignora novos cliques sem usar disabled, que tiraria o foco de quem navega pelo teclado. */
export function Button({ variant = "primary", pending = false, type = "button", onClick, ...props }: ButtonProps) {
  return (
    <button
      {...props}
      type={type}
      aria-disabled={pending}
      onClick={(event) => {
        if (pending) event.preventDefault();
        else onClick?.(event);
      }}
      className={`${VARIANTS[variant]} aria-disabled:opacity-70`}
    />
  );
}

export function ButtonLink({ variant = "primary", ...props }: ComponentProps<typeof Link> & { variant?: Variant }) {
  return <Link {...props} className={VARIANTS[variant]} />;
}

export function TextLink(props: ComponentProps<typeof Link>) {
  return <Link {...props} className={`rounded font-semibold text-link underline underline-offset-4 ${FOCUS}`} />;
}

/** O caminho de volta, acima do título da página. */
export function BackLink({ children, ...props }: ComponentProps<typeof Link>) {
  return (
    <Link
      {...props}
      className={`-ml-2 inline-flex min-h-11 items-center gap-2 rounded-lg px-2 font-semibold text-muted hover:bg-surface hover:text-ink ${FOCUS}`}
    >
      <Icon name="back" className="size-5" />
      {children}
    </Link>
  );
}
