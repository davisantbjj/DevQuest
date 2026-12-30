import { Button } from "../ui/Button.tsx";
import { useLogout } from "./session.ts";

export function LogoutButton() {
  const { mutate, error, isPending } = useLogout();
  return (
    <div className="flex flex-wrap items-center gap-3">
      {error && (
        <span role="alert" className="text-sm text-danger">
          Não deu para sair. Tente de novo.
        </span>
      )}
      <Button variant="secondary" pending={isPending} onClick={() => mutate()}>
        Sair
      </Button>
    </div>
  );
}
