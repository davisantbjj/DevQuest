import { Link } from "react-router";

/** Abre em outra aba para não perder o que já foi digitado. */
export function LegalLink({ to, children }: { to: string; children: string }) {
  return (
    <Link to={to} target="_blank" className="font-semibold text-teal-800 underline underline-offset-4">
      {children}
    </Link>
  );
}
