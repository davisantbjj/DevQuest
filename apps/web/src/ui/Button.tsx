import type { ComponentProps } from "react";
import { Link } from "react-router";

const FOCUS = "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700";
const BASE = `inline-flex min-h-11 items-center justify-center rounded-lg px-5 font-semibold ${FOCUS}`;
/** Para um link que sai do site, sem o Link do React Router. */
export const SECONDARY = `${BASE} border border-slate-400 bg-white text-slate-900 hover:bg-slate-100`;
const VARIANTS = {
  primary: `${BASE} bg-teal-700 text-white hover:bg-teal-800`,
  secondary: SECONDARY,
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
  return <Link {...props} className={`rounded font-semibold text-teal-800 underline underline-offset-4 ${FOCUS}`} />;
}
