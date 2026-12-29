import { useMutation } from "@tanstack/react-query";
import { api, unwrap } from "../api.ts";
import { type Profile, useUpdateUser } from "../session/session.ts";

/** onSaved roda antes de a tela trocar. */
export function useSaveProfile(onSaved?: (profile: Profile) => void) {
  const updateUser = useUpdateUser();
  return useMutation({
    mutationFn: (data: FormData) => unwrap(api.PUT("/me/profile", { body: toProfile(data) })),
    onSuccess: (profile) => {
      onSaved?.(profile);
      updateUser({ profile });
    },
  });
}

/** Uma pergunta sem resposta vai como null, e a API devolve o erro no campo certo. */
function toProfile(data: FormData): Profile {
  const startingPoint = data.get("startingPoint") as Profile["startingPoint"];
  const fromScratch = startingPoint === "FROM_SCRATCH";
  return {
    universityCourse: String(data.get("universityCourse")).trim() || null,
    startingPoint,
    experienceLevel: fromScratch ? "BEGINNER" : (data.get("experienceLevel") as Profile["experienceLevel"]),
    goals: data.getAll("goals").map(String),
    priorKnowledge: data.getAll("priorKnowledge").map(String),
    timezone: String(data.get("timezone")),
    dailyGoalMinutes: Number(data.get("dailyGoalMinutes")),
  };
}
