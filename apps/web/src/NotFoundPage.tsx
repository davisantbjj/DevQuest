import { Link } from "react-router";
import { LogoMark } from "./ui/Logo.tsx";

export function NotFoundPage() {
  return (
    <main className="mx-auto flex min-h-dvh max-w-xl flex-col items-start justify-center gap-4 px-6">
      <LogoMark className="size-24" />
      <h1 className="text-3xl font-extrabold tracking-tight">Página não encontrada</h1>
      <Link to="/" className="py-2 font-semibold text-link underline underline-offset-4">
        Voltar ao início
      </Link>
    </main>
  );
}
