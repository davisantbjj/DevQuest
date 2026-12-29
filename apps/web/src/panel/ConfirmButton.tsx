import { useEffect, useId, useRef, useState } from "react";
import { Button } from "../ui/Button.tsx";

type ConfirmButtonProps = { label: string; question: string; confirm: string; pending: boolean; onConfirm: () => void };

/** Pergunta antes de fazer, no próprio lugar do botão. */
export function ConfirmButton({ label, question, confirm, pending, onConfirm }: ConfirmButtonProps) {
  const [asking, setAsking] = useState(false);
  const wasAsking = useRef(false);
  const id = useId();

  // Ao cancelar, o foco volta para o botão que abriu a pergunta.
  useEffect(() => {
    if (wasAsking.current && !asking) document.getElementById(id)?.focus();
    wasAsking.current = asking;
  }, [asking, id]);

  if (!asking) {
    return (
      <Button id={id} variant="secondary" onClick={() => setAsking(true)}>
        {label}
      </Button>
    );
  }
  return (
    <div role="group" aria-label={label} className="space-y-3 rounded-lg border border-field p-4">
      <p>{question}</p>
      <div className="flex flex-wrap gap-2">
        <Button variant="secondary" pending={pending} onClick={onConfirm}>
          {confirm}
        </Button>
        <Button variant="secondary" autoFocus onClick={() => setAsking(false)}>
          Cancelar
        </Button>
      </div>
    </div>
  );
}
