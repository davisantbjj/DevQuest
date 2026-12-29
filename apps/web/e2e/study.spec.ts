import { expect, test } from "@playwright/test";
import { randomUUID } from "node:crypto";
import { EMAIL, expectNoSidewaysScroll, NEEDS_ADMIN, signInAsAdmin } from "./panel.ts";
import { seedJourney } from "./seed.ts";
import { createStudent, signIn } from "./student.ts";

test("segue a jornada, retoma em outro aparelho, conclui a lição e ganha XP", async ({ page, browser }) => {
  test.skip(!EMAIL, NEEDS_ADMIN);
  test.slow();
  const code = randomUUID().slice(0, 8);
  const adminContext = await browser.newContext();
  const admin = await adminContext.newPage();
  await signInAsAdmin(admin);
  await seedJourney(admin, code);
  await adminContext.close();
  const email = await createStudent(page);

  // O visitante é levado a entrar e volta para a jornada.
  await page.goto(`/jornadas/jornada-${code}`);
  await page.getByRole("link", { name: "Entrar para seguir esta jornada" }).click();
  await signIn(page, email);
  await page.getByRole("button", { name: "Seguir esta jornada" }).click();
  await expect(page.getByText("Próximo passo: Caixas com nome")).toBeVisible();
  await expectNoSidewaysScroll(page);

  // A primeira página de dentro pede a configuração inicial, e a lição abre em seguida.
  await page.getByRole("link", { name: "Começar a lição" }).click();
  await page.getByRole("radio", { name: "Do zero" }).check();
  await page.getByRole("button", { name: "Começar" }).click();
  await expect(page.getByRole("heading", { level: 1, name: "Caixas com nome" })).toBeVisible();
  await expectNoSidewaysScroll(page);
  await page.getByRole("button", { name: "Ir para as questões" }).click();

  const verdict = page.getByRole("main").getByRole("status");
  await page.getByRole("radio", { name: "String" }).check();
  await page.getByRole("button", { name: "Responder" }).click();
  await expect(verdict).toContainText("Ainda não. Tente de novo.");
  await expect(verdict).toContainText("String guarda texto.");
  await expect(verdict).toContainText("O nome vem de integer.");
  await expect(verdict).not.toContainText("abreviação");
  await expectNoSidewaysScroll(page);
  await page.getByRole("radio", { name: "int" }).check();
  await page.getByRole("button", { name: "Responder de novo" }).click();
  await expect(verdict).toContainText("Isso aí, você acertou!");
  await expect(verdict).toContainText("int é a abreviação de integer.");

  // Fecha no meio e continua em outro aparelho.
  const otherContext = await browser.newContext({ viewport: page.viewportSize() });
  const other = await otherContext.newPage();
  await page.close();
  await other.goto("/inicio");
  await signIn(other, email);
  await expect(other.getByRole("heading", { name: "Olá, Ana!" })).toBeVisible();
  await expectNoSidewaysScroll(other);
  await other.getByRole("link", { name: "Continuar a lição" }).first().click();
  await expect(other.getByRole("heading", { name: "Questão 2" })).toBeVisible();
  await expect(other.getByRole("progressbar")).toHaveAttribute("aria-valuetext", "1 de 3 questões resolvidas");

  const answer = other.getByRole("main").getByRole("status");
  await other.getByLabel("Lacuna 1").fill("int");
  await other.getByLabel("Lacuna 2").fill("20");
  await other.keyboard.press("Enter");
  await expect(answer).toContainText("Isso aí, você acertou!");
  await other.getByRole("button", { name: "Continuar" }).click();

  // Os blocos chegam fora de ordem; sobe cada um até o lugar certo.
  const blocks = other.getByRole("list", { name: "Resposta da questão 3" }).getByRole("listitem");
  for (const [target, text] of ["int a = 1;", "a = a + 1;", "print(a);"].entries()) {
    const up = other.getByRole("button", { name: `Subir ${text}`, exact: true });
    for (let turn = 0; turn < 3; turn++) {
      if ((await blocks.nth(target).innerText()).includes(text)) break;
      await up.click();
    }
  }
  await other.getByRole("button", { name: "Responder" }).click();
  await expect(other.getByText("Isso aí, você acertou!")).toBeVisible();
  await other.getByRole("button", { name: "Continuar" }).click();
  await expect(other.getByRole("heading", { name: "Você acertou todas as questões!" })).toBeVisible();
  await expectNoSidewaysScroll(other);

  // Errou a primeira das três questões: nota 66 e sem bônus.
  await other.getByRole("button", { name: "Concluir a lição" }).click();
  await expect(other.getByRole("heading", { name: "Lição concluída!" })).toBeVisible();
  await expect(other.getByText("Nota 66%")).toBeVisible();
  await expect(other.getByRole("list", { name: "XP ganho" }).getByRole("listitem")).toHaveText(["+20 XP · Lição concluída"]);
  await expect(other.getByRole("list", { name: "Missões cumpridas" })).toHaveText("+5 XP · Missão cumprida: Conclua 1 lição hoje");
  await expect(other.getByText("1 dia seguido")).toBeVisible();
  await expect(other.getByRole("list", { name: "Conquistas desbloqueadas" })).toContainText("Primeiro commit");
  await expect(other.getByText("Próxima lição: Fazendo contas")).toBeVisible();
  await expectNoSidewaysScroll(other);

  await other.getByRole("link", { name: "Voltar para a trilha" }).click();
  await expect(other.getByText("Concluída · 5 min · Melhor nota: 66%")).toBeVisible();
  await expect(other.getByRole("link", { name: "Começar: Fazendo contas" })).toBeVisible();
  await expectNoSidewaysScroll(other);

  await other.getByRole("link", { name: "25 XP. Ver histórico" }).click();
  const history = other.getByRole("list", { name: "Lições concluídas" }).getByRole("listitem");
  await expect(history).toHaveCount(1);
  await expect(history).toContainText("Caixas com nome");
  await expect(history).toContainText("+20 XP");
  await expectNoSidewaysScroll(other);

  await other.getByRole("link", { name: "Voltar ao início" }).click();
  const progress = other.getByRole("region", { name: "Seu progresso" });
  await expect(progress).toContainText("Faltam 25 XP para o nível 2.");
  await expect(progress).toContainText("Você já estudou hoje.");
  await expectNoSidewaysScroll(other);
  const missions = other.getByRole("list", { name: "Suas missões" }).getByRole("listitem");
  await expect(missions).toHaveCount(2);
  await expect(missions.first()).toContainText("Cumprida");
  await expect(missions.last().getByRole("progressbar")).toHaveAttribute("aria-valuetext", "1 de 5");

  // A questão errada só volta amanhã.
  await other.goto("/revisao");
  await expect(other.getByText(/Nada para revisar hoje/)).toBeVisible();
  await expectNoSidewaysScroll(other);
  await other.getByRole("link", { name: "Voltar ao início" }).click();
  await other.getByRole("link", { name: "Ver minhas conquistas" }).click();
  await expect(other.getByText("1 de 6 desbloqueadas")).toBeVisible();
  await expect(other.getByRole("progressbar", { name: "Progresso de Pegou o ritmo" })).toHaveAttribute(
    "aria-valuetext",
    "1 de 10",
  );
  await expectNoSidewaysScroll(other);
  await otherContext.close();
});
