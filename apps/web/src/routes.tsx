import { lazy, type ReactNode, Suspense } from "react";
import type { RouteObject } from "react-router";
import { ConfirmEmailPage } from "./account/ConfirmEmailPage.tsx";
import { ForgotPasswordPage } from "./account/ForgotPasswordPage.tsx";
import { LoginPage } from "./account/LoginPage.tsx";
import { NewPasswordPage } from "./account/NewPasswordPage.tsx";
import { AccountDeletedPage, OwnDataPage } from "./account/OwnDataPage.tsx";
import { RegisterPage } from "./account/RegisterPage.tsx";
import { AppFrame } from "./AppFrame.tsx";
import { CatalogPage } from "./catalog/CatalogPage.tsx";
import { JourneyPage } from "./catalog/JourneyPage.tsx";
import { PathPage } from "./catalog/PathPage.tsx";
import { HomePage } from "./HomePage.tsx";
import { PrivacyPage, TermsPage } from "./legal/LegalPages.tsx";
import { NotFoundPage } from "./NotFoundPage.tsx";
import { DownloadsPage } from "./offline/DownloadsPage.tsx";
import { AreaPage, AreasPage } from "./panel/AreasPage.tsx";
import { AuditPage } from "./panel/AuditPage.tsx";
import { JourneyFormPage, JourneysPage } from "./panel/JourneysPage.tsx";
import { PathEditorPage } from "./panel/PathEditorPage.tsx";
import { NewPathPage, PathsPage } from "./panel/PathsPage.tsx";
import { ReviewQueuePage } from "./panel/ReviewQueuePage.tsx";
import { SkillPage, SkillsPage } from "./panel/SkillsPage.tsx";
import { UserPage, UsersPage } from "./panel/UsersPage.tsx";
import { RequireProfile } from "./profile/OnboardingPage.tsx";
import { ProfilePage } from "./profile/ProfilePage.tsx";
import { RequireSession } from "./session/RequireSession.tsx";
import { ADMIN, STAFF } from "./session/session.ts";
import { StartPage } from "./StartPage.tsx";
import { AchievementsPage } from "./study/AchievementsPage.tsx";
import { HistoryPage } from "./study/HistoryPage.tsx";
import { SkillsPage as StudentSkillsPage } from "./study/SkillsPage.tsx";

/** Baixadas só por quem abre uma lição, a revisão ou um teste: o Markdown pesa e o visitante não precisa dele. */
const LessonPage = lazy(async () => ({ default: (await import("./panel/LessonPage.tsx")).LessonPage }));
const ReviewPage = lazy(async () => ({ default: (await import("./study/ReviewPage.tsx")).ReviewPage }));
const StudyPage = lazy(async () => ({ default: (await import("./study/StudyPage.tsx")).StudyPage }));
const AssessmentPage = lazy(async () => ({ default: (await import("./study/AssessmentPage.tsx")).AssessmentPage }));
const ModuleTestPage = lazy(async () => ({ default: (await import("./study/ModuleTestPage.tsx")).ModuleTestPage }));

const later = (page: ReactNode) => <Suspense fallback={<p className="p-6 text-muted">Carregando…</p>}>{page}</Suspense>;

const pages: RouteObject[] = [
  { path: "/", element: <HomePage /> },
  { path: "/cadastro", element: <RegisterPage /> },
  { path: "/confirmar-email", element: <ConfirmEmailPage /> },
  { path: "/entrar", element: <LoginPage /> },
  { path: "/recuperar-senha", element: <ForgotPasswordPage /> },
  { path: "/nova-senha", element: <NewPasswordPage /> },
  { path: "/conta-excluida", element: <AccountDeletedPage /> },
  { path: "/termos", element: <TermsPage /> },
  { path: "/privacidade", element: <PrivacyPage /> },
  { path: "/trilhas", element: <CatalogPage /> },
  { path: "/trilhas/:slug", element: <PathPage /> },
  { path: "/jornadas/:slug", element: <JourneyPage /> },
  {
    element: <RequireSession offline />,
    children: [
      {
        element: <RequireProfile />,
        children: [
          { path: "/licoes/:lessonId", element: later(<StudyPage />) },
          { path: "/baixadas", element: <DownloadsPage /> },
        ],
      },
    ],
  },
  { element: <RequireSession withoutTerms />, children: [{ path: "/meus-dados", element: <OwnDataPage /> }] },
  {
    element: <RequireSession />,
    children: [
      {
        element: <RequireProfile />,
        children: [
          { path: "/inicio", element: <StartPage /> },
          { path: "/revisao", element: later(<ReviewPage />) },
          { path: "/nivelamento", element: later(<AssessmentPage />) },
          { path: "/modulos/:moduleId/teste", element: later(<ModuleTestPage />) },
          { path: "/desempenho", element: <StudentSkillsPage /> },
          { path: "/historico", element: <HistoryPage /> },
          { path: "/conquistas", element: <AchievementsPage /> },
          { path: "/perfil", element: <ProfilePage /> },
        ],
      },
    ],
  },
  {
    element: <RequireSession roles={STAFF} />,
    children: [
      { path: "/painel", element: <PathsPage /> },
      { path: "/painel/trilhas/nova", element: <NewPathPage /> },
      { path: "/painel/trilhas/:id", element: <PathEditorPage /> },
      { path: "/painel/licoes/:id", element: later(<LessonPage />) },
      { path: "/painel/revisao", element: <ReviewQueuePage /> },
      { path: "/painel/areas", element: <AreasPage /> },
      { path: "/painel/areas/nova", element: <AreaPage key="nova" /> },
      { path: "/painel/areas/:id", element: <AreaPage /> },
      { path: "/painel/habilidades", element: <SkillsPage /> },
      { path: "/painel/habilidades/nova", element: <SkillPage key="nova" /> },
      { path: "/painel/habilidades/:id", element: <SkillPage /> },
      { path: "/painel/jornadas", element: <JourneysPage /> },
      { path: "/painel/jornadas/nova", element: <JourneyFormPage key="nova" /> },
      { path: "/painel/jornadas/:id", element: <JourneyFormPage /> },
    ],
  },
  {
    element: <RequireSession roles={ADMIN} />,
    children: [
      { path: "/painel/usuarios", element: <UsersPage /> },
      { path: "/painel/usuarios/:id", element: <UserPage /> },
      { path: "/painel/auditoria", element: <AuditPage /> },
    ],
  },
  { path: "*", element: <NotFoundPage /> },
];

export const routes: RouteObject[] = [{ element: <AppFrame />, children: pages }];
