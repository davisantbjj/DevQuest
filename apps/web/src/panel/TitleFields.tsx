import { useState } from "react";
import { TextField } from "../ui/fields.tsx";
import { fieldError } from "../ui/Form.tsx";
import { TextArea } from "../ui/TextArea.tsx";
import { toSlug } from "./slug.ts";

type TitleFieldsProps = {
  item?: { title: string; slug: string; description: string };
  /** Começo do endereço público, como /trilhas/. */
  address: string;
  error: Error | null;
};

/** Título, endereço e descrição. Em um item novo, o endereço acompanha o título até a pessoa mexer nele. */
export function TitleFields({ item, address, error }: TitleFieldsProps) {
  const [slug, setSlug] = useState(item?.slug ?? "");
  const [follows, setFollows] = useState(!item);
  return (
    <>
      <TextField
        label="Título"
        name="title"
        maxLength={160}
        defaultValue={item?.title}
        onChange={(event) => {
          if (follows) setSlug(toSlug(event.target.value));
        }}
        error={fieldError(error, "title")}
      />
      <TextField
        label="Endereço"
        hint={`Fica em ${address}${slug || "…"}. ${item ? "Se mudar, os links antigos param de funcionar." : "Use letras minúsculas, números e hífen."}`}
        name="slug"
        maxLength={80}
        autoCapitalize="none"
        spellCheck={false}
        value={slug}
        onChange={(event) => {
          setFollows(false);
          setSlug(event.target.value);
        }}
        error={fieldError(error, "slug")}
      />
      <TextArea
        label="Descrição (opcional)"
        name="description"
        maxLength={2000}
        defaultValue={item?.description}
        error={fieldError(error, "description")}
      />
    </>
  );
}
