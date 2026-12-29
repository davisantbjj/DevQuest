import { Button } from "../ui/Button.tsx";
import { useLogout } from "./session.ts";

export function LogoutButton() {
  const { mutate, error, isPending } = useLogout();
  return (
    <div className="flex items-center gap-3">
      {error && (
        <span role="alert" className="text-sm text-red-700">
          Não deu para sair. Tente de novo.
        </span>
      )}
      <Button variant="secondary" pending={isPending} onClick={() => mutate()}>
        Sair
      </Button>
    </div>
  );
}
