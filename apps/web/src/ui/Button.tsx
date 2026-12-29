import type { ComponentProps } from "react";
import { Link } from "react-router";

const FOCUS = "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus";
const SHAPE =
  "inline-flex min-h-11 items-center justify-center rounded-lg px-5 font-bold focus-visible:outline-2 focus-visible:outline-offset-2";
const BASE = `${SHAPE} focus-visible:outline-focus`;
/** Para um link que sai do site, sem o Link do React Router. */
export const SECONDARY = `${BASE} border border-field bg-page text-ink hover:bg-surface`;
const VARIANTS = {
  primary: `${BASE} border-2 border-primary-edge bg-primary text-on-primary hover:bg-primary-strong`,
  secondary: SECONDARY,
  /* Sobre a faixa amarela da marca. */
  onBrand: `${SHAPE} bg-on-brand text-brand focus-visible:outline-on-brand hover:bg-on-brand/85`,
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
