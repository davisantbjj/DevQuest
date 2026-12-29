import { Outlet } from "react-router";
import { useSendPending } from "./offline/downloads.ts";
import { useOnline } from "./offline/useOnline.ts";
import { TextLink } from "./ui/Button.tsx";
import { Icon } from "./ui/Icon.tsx";

/** Em volta de todas as páginas: avisa quando falta internet e envia as respostas guardadas quando ela volta. */
export function AppFrame() {
  const online = useOnline();
  useSendPending();
  return (
    <>
      {!online && (
        <div role="status" className="border-b border-line bg-surface px-6 py-3">
          <p className="mx-auto flex max-w-2xl items-center gap-3">
            <Icon name="offline" />
            <span>
              Você está sem internet. <TextLink to="/baixadas">Ver lições baixadas</TextLink>
            </span>
          </p>
        </div>
      )}
      <Outlet />
    </>
  );
}
