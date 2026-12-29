import type { components } from "@devquest/api-contracts";

/** Versões mostradas em /termos e /privacidade. As mesmas de devquest.consents no application.yml da API. */
export const CURRENT_CONSENTS: components["schemas"]["Consent"][] = [
  { document: "TERMS", version: "0.1" },
  { document: "PRIVACY", version: "0.3" },
];

export function currentVersion(document: "TERMS" | "PRIVACY"): string {
  return CURRENT_CONSENTS.find((consent) => consent.document === document)!.version;
}
