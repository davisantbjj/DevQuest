import type { RouteObject } from "react-router";
import { ConfirmEmailPage } from "./account/ConfirmEmailPage.tsx";
import { ForgotPasswordPage } from "./account/ForgotPasswordPage.tsx";
import { LoginPage } from "./account/LoginPage.tsx";
import { NewPasswordPage } from "./account/NewPasswordPage.tsx";
import { RegisterPage } from "./account/RegisterPage.tsx";
import { HomePage } from "./HomePage.tsx";
import { PrivacyPage, TermsPage } from "./legal/LegalPages.tsx";
import { NotFoundPage } from "./NotFoundPage.tsx";
import { PanelPage } from "./panel/PanelPage.tsx";
import { RequireProfile } from "./profile/OnboardingPage.tsx";
import { ProfilePage } from "./profile/ProfilePage.tsx";
import { RequireSession } from "./session/RequireSession.tsx";
import { STAFF } from "./session/session.ts";
import { StartPage } from "./StartPage.tsx";

export const routes: RouteObject[] = [
  { path: "/", element: <HomePage /> },
  { path: "/cadastro", element: <RegisterPage /> },
  { path: "/confirmar-email", element: <ConfirmEmailPage /> },
  { path: "/entrar", element: <LoginPage /> },
  { path: "/recuperar-senha", element: <ForgotPasswordPage /> },
  { path: "/nova-senha", element: <NewPasswordPage /> },
  { path: "/termos", element: <TermsPage /> },
  { path: "/privacidade", element: <PrivacyPage /> },
  {
    element: <RequireSession />,
    children: [
      {
        element: <RequireProfile />,
        children: [
          { path: "/inicio", element: <StartPage /> },
          { path: "/perfil", element: <ProfilePage /> },
        ],
      },
    ],
  },
  { element: <RequireSession roles={STAFF} />, children: [{ path: "/painel", element: <PanelPage /> }] },
  { path: "*", element: <NotFoundPage /> },
];
