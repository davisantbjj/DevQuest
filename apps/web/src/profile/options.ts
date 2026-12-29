import type { Profile } from "../session/session.ts";

type Option<T extends string = string> = { value: T; label: string; hint?: string };

export const STARTING_POINTS: Option<Profile["startingPoint"]>[] = [
  { value: "FROM_SCRATCH", label: "Do zero", hint: "Nunca programei ou quero rever tudo desde o início." },
  {
    value: "LEVEL_ASSESSMENT",
    label: "Descobrir meu nível",
    hint: "Um teste curto indica seu nível e por onde começar.",
  },
  { value: "CHOOSE_PATHS", label: "Escolher as trilhas", hint: "Já sei o que quero estudar." },
];

export const LEVELS: Option<Profile["experienceLevel"]>[] = [
  { value: "BEGINNER", label: "Ainda não programo" },
  { value: "BASIC", label: "Já fiz exercícios simples" },
  { value: "INTERMEDIATE", label: "Já fiz projetos pequenos" },
  { value: "ADVANCED", label: "Programo com frequência" },
];

/** Os códigos ficam no banco: dá para mudar os textos, mas não os códigos. */
export const GOALS: Option[] = [
  { value: "faculdade", label: "Ir bem na faculdade" },
  { value: "primeiro-emprego", label: "Conseguir estágio ou emprego" },
  { value: "projeto-proprio", label: "Criar um projeto meu" },
  { value: "revisar", label: "Relembrar o que já estudei" },
  { value: "curiosidade", label: "Aprender por curiosidade" },
];

export const SUBJECTS: Option[] = [
  { value: "logica", label: "Lógica de programação" },
  { value: "git", label: "Git e GitHub" },
  { value: "web", label: "Fundamentos da web" },
  { value: "sql", label: "SQL e PostgreSQL" },
  { value: "java", label: "Java e orientação a objetos" },
];

export const DAILY_MINUTES = [5, 10, 15, 20, 30, 45, 60, 90, 120];

const DEFAULT_TIMEZONE = "America/Sao_Paulo";

export function browserTimezone(): string {
  return Intl.DateTimeFormat().resolvedOptions().timeZone || DEFAULT_TIMEZONE;
}

export function timezones(current: string): string[] {
  return [...new Set([current, DEFAULT_TIMEZONE, ...Intl.supportedValuesOf("timeZone")])].sort();
}
