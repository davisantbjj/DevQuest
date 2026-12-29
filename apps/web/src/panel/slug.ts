/** "Lógica de programação" vira "logica-de-programacao". */
export function toSlug(title: string): string {
  return title
    .normalize("NFD")
    .replace(/\p{M}/gu, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .slice(0, 80)
    .replace(/^-|-$/g, "");
}

/** Os valores dos campos de TitleFields. */
export function titleValues(data: FormData) {
  return {
    title: String(data.get("title")),
    slug: String(data.get("slug")),
    description: String(data.get("description")),
  };
}
