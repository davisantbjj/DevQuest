import { expect, type Page } from "@playwright/test";

/** Chama a API do painel com a sessão da página. Os outros testes já montam tudo pela tela. */
async function send<T>(page: Page, method: "POST" | "PUT", path: string, data: unknown): Promise<T> {
  const token = (await page.context().cookies()).find((cookie) => cookie.name === "XSRF-TOKEN")?.value ?? "";
  const response = await page.request.fetch(`/api/v1/admin${path}`, {
    method,
    data,
    headers: { "X-XSRF-TOKEN": token },
  });
  expect(response.ok(), `${method} ${path}: ${await response.text()}`).toBe(true);
  return (await response.json()) as T;
}

type Created = { id: string };

const option = (id: string, content: string) => ({ id, content });

const QUESTIONS = [
  {
    type: "SINGLE_CHOICE",
    prompt: "Qual tipo guarda um número inteiro?",
    body: { options: [option("a", "`int`"), option("b", "`String`"), option("c", "`boolean`")] },
    answerKey: { correctOptionIds: ["a"], feedbackByOption: { b: "`String` guarda texto." } },
    hint: "O nome vem de *integer*.",
    explanation: "`int` é a abreviação de *integer*.",
    skillIds: [],
  },
  {
    type: "FILL_BLANK",
    prompt: "Crie a variável `idade` com o valor 20.",
    body: { template: "{{1}} idade = {{2}};", language: "java", blanks: [{ id: "1" }, { id: "2" }] },
    answerKey: { blanks: { 1: { accepted: ["int"] }, 2: { accepted: ["20"] } } },
    hint: "Comece pelo tipo.",
    explanation: "Primeiro o tipo, depois o nome e o valor.",
    skillIds: [],
  },
  {
    type: "ORDER_BLOCKS",
    prompt: "Ponha o programa em ordem.",
    body: { blocks: [option("x", "int a = 1;"), option("y", "a = a + 1;"), option("z", "print(a);")], language: "java" },
    answerKey: { acceptedOrders: [["x", "y", "z"]] },
    explanation: "A variável precisa existir antes de mudar.",
    skillIds: [],
  },
];

const TWO_LESSONS = [{ title: "Primeiros passos", lessons: ["Caixas com nome", "Fazendo contas"] }];

/** Uma trilha no ar, dentro de uma jornada. */
export async function seedJourney(admin: Page, code: string, modules = TWO_LESSONS) {
  const area = await send<Created>(admin, "POST", "/areas", {
    slug: `area-${code}`,
    title: `Área ${code}`,
    status: "PUBLISHED",
  });
  const path = await send<Created>(admin, "POST", "/learning-paths", {
    areaId: area.id,
    slug: `trilha-${code}`,
    title: `Lógica ${code}`,
    difficulty: "BEGINNER",
    prerequisitePathIds: [],
  });
  for (const module of modules) {
    const { id: moduleId } = await send<Created>(admin, "POST", `/learning-paths/${path.id}/modules`, { title: module.title });
    const unit = await send<Created>(admin, "POST", `/modules/${moduleId}/units`, { title: "Valores" });
    for (const title of module.lessons) {
      const lesson = await send<{ versions: Created[] }>(admin, "POST", `/units/${unit.id}/lessons`, { title });
      const version = `/lesson-versions/${lesson.versions[0]!.id}`;
      await send(admin, "PUT", version, {
        lockVersion: 0,
        title,
        objective: "Guardar um valor e usar depois.",
        estimatedMinutes: 5,
        xpReward: 20,
        content: [
          { type: "TEXT", markdown: "Uma **variável** é uma caixa com nome. Você guarda um valor e usa depois." },
          { type: "CODE", language: "java", code: "int idade = 20;" },
        ],
        references: [],
        questions: QUESTIONS,
      });
      await send(admin, "POST", `${version}/submission`, {});
      for (let stage = 0; stage < 2; stage++) await send(admin, "POST", `${version}/reviews`, { decision: "APPROVED" });
      await send(admin, "POST", `${version}/publication`, {});
    }
  }
  await send(admin, "PUT", `/learning-paths/${path.id}/status`, { status: "PUBLISHED" });
  await send(admin, "POST", "/journeys", {
    slug: `jornada-${code}`,
    title: `Do zero ${code}`,
    description: "Para quem nunca programou.",
    status: "PUBLISHED",
    pathIds: [path.id],
  });
}
