import { expect, test } from "@playwright/test";

test("a página inicial mostra que a API e o banco respondem", async ({ page }) => {
  await page.goto("/");

  await expect(page.getByRole("heading", { name: "Programar se aprende fazendo. Bora?" })).toBeVisible();
  await expect(page.getByText("Respondendo")).toHaveCount(2);

  const overflow = await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth);
  expect(overflow).toBe(false);
});

test("dá para verificar de novo só com o teclado", async ({ page }) => {
  await page.goto("/");
  await expect(page.getByText("Respondendo")).toHaveCount(2);

  // Antes dele vêm "Criar conta", "Entrar" e "Ver as trilhas".
  for (let i = 0; i < 4; i++) await page.keyboard.press("Tab");
  await expect(page.getByRole("button", { name: "Verificar de novo" })).toBeFocused();

  const check = page.waitForResponse("**/api/actuator/health");
  await page.keyboard.press("Enter");
  expect((await check).status()).toBe(200);
});

test("um endereço inexistente leva de volta ao início", async ({ page }) => {
  await page.goto("/nao-existe");

  await page.getByRole("link", { name: "Voltar ao início" }).click();
  await expect(page.getByRole("heading", { name: "Programar se aprende fazendo. Bora?" })).toBeVisible();
});
