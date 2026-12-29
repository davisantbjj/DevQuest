import { useState } from "react";
import type { Profile } from "../session/session.ts";
import { CheckboxGroup, RadioGroup, SelectField, TextField } from "../ui/fields.tsx";
import { fieldError } from "../ui/Form.tsx";
import { browserTimezone, DAILY_MINUTES, GOALS, LEVELS, STARTING_POINTS, SUBJECTS, timezones } from "./options.ts";

/** Perguntas da configuração inicial, usadas também para editar o perfil. */
export function StudyFields({ profile, error }: { profile: Profile | null; error: Error | null }) {
  const [start, setStart] = useState<string | undefined>(profile?.startingPoint);
  const timezone = profile?.timezone ?? browserTimezone();
  const timezoneError = fieldError(error, "timezone");
  const minutes = profile?.dailyGoalMinutes ?? 10;

  return (
    <>
      <RadioGroup
        legend="Como você quer começar?"
        name="startingPoint"
        options={STARTING_POINTS}
        value={start}
        onChange={setStart}
        error={fieldError(error, "startingPoint")}
      />
      {start && start !== "FROM_SCRATCH" && (
        <>
          <RadioGroup
            legend="Quanto você já programa?"
            name="experienceLevel"
            options={LEVELS}
            defaultValue={profile?.experienceLevel}
            error={fieldError(error, "experienceLevel")}
          />
          <CheckboxGroup
            legend="O que você já estudou?"
            hint="Pode deixar em branco."
            name="priorKnowledge"
            options={SUBJECTS}
            defaultValues={profile?.priorKnowledge}
          />
        </>
      )}
      <CheckboxGroup
        legend="Quais são seus objetivos?"
        hint="Marque quantos quiser."
        name="goals"
        options={GOALS}
        defaultValues={profile?.goals}
      />
      <SelectField
        label="Quanto tempo você quer estudar por dia?"
        name="dailyGoalMinutes"
        defaultValue={String(minutes)}
        options={[...new Set([minutes, ...DAILY_MINUTES])]
          .sort((a, b) => a - b)
          .map((value) => ({ value: String(value), label: `${value} minutos` }))}
        error={fieldError(error, "dailyGoalMinutes")}
      />
      <TextField
        label="Seu curso (opcional)"
        name="universityCourse"
        maxLength={120}
        defaultValue={profile?.universityCourse ?? ""}
        error={fieldError(error, "universityCourse")}
      />
      {/* Na primeira vez o fuso vem do navegador; a lista só aparece se a API não o aceitar. */}
      {profile || timezoneError ? (
        <SelectField
          label="Fuso horário"
          hint="Define quando o seu dia de estudo começa e termina. Uma mudança vale para os próximos dias."
          name="timezone"
          defaultValue={timezone}
          options={timezones(timezone).map((value) => ({ value, label: value.replaceAll("_", " ") }))}
          error={timezoneError}
        />
      ) : (
        <input type="hidden" name="timezone" value={timezone} />
      )}
    </>
  );
}
