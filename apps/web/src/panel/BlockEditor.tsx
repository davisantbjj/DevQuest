import { useId, useState } from "react";
import { ApiError } from "../api.ts";
import { LANGUAGES } from "../lesson/languages.ts";
import { SelectField, TextField } from "../ui/fields.tsx";
import { fieldError } from "../ui/Form.tsx";
import { Notice } from "../ui/Notice.tsx";
import { SmallButton } from "../ui/SmallButton.tsx";
import { TextArea } from "../ui/TextArea.tsx";
import { BLOCK_NAMES, type DraftBlock } from "./draft.ts";
import { useUploadImage } from "./lessons.ts";

const MAX_IMAGE_BYTES = 2 * 1024 * 1024;
const MARKDOWN_HINT = "Aceita Markdown: **negrito**, *itálico*, `código`, listas, tabelas e [links](https://…).";
const TONE_OPTIONS = [
  { value: "TIP", label: "Dica" },
  { value: "INFO", label: "Saiba mais" },
  { value: "WARNING", label: "Atenção" },
];

type BlockEditorProps = {
  block: DraftBlock;
  index: number;
  count: number;
  lessonId: string;
  autoFocus: boolean;
  error: (field: string) => string | undefined;
  onChange: (block: DraftBlock) => void;
  onMove: (step: -1 | 1) => void;
  onRemove: () => void;
};

export function BlockEditor(props: BlockEditorProps) {
  const { block, index, count, onMove, onRemove } = props;
  const name = `bloco ${index + 1}`;
  return (
    <li>
      <fieldset className="min-w-0 space-y-4 rounded-lg border border-field p-4">
        <legend className="px-1 font-bold">
          Bloco {index + 1}: {BLOCK_NAMES[block.type]}
        </legend>
        <Fields {...props} />
        <div className="flex flex-wrap gap-2">
          <SmallButton aria-label={`Mover ${name} para cima`} inactive={index === 0} onClick={() => onMove(-1)}>
            ↑
          </SmallButton>
          <SmallButton aria-label={`Mover ${name} para baixo`} inactive={index === count - 1} onClick={() => onMove(1)}>
            ↓
          </SmallButton>
          <SmallButton aria-label={`Remover ${name}`} onClick={onRemove}>
            Remover
          </SmallButton>
        </div>
      </fieldset>
    </li>
  );
}

function Fields({ block, lessonId, autoFocus, error, onChange }: BlockEditorProps) {
  switch (block.type) {
    case "TEXT":
      return (
        <TextArea
          label="Texto"
          hint={MARKDOWN_HINT}
          rows={8}
          autoFocus={autoFocus}
          value={block.markdown}
          onChange={(event) => onChange({ ...block, markdown: event.target.value })}
          error={error("markdown")}
        />
      );
    case "CODE":
      return (
        <>
          <SelectField
            label="Linguagem"
            value={block.language}
            autoFocus={autoFocus}
            onChange={(event) => onChange({ ...block, language: event.target.value })}
            options={languageOptions(block.language)}
            error={error("language")}
          />
          <TextArea
            label="Código"
            code
            rows={8}
            value={block.code}
            onChange={(event) => onChange({ ...block, code: event.target.value })}
            error={error("code")}
          />
          <CaptionField block={block} error={error} onChange={onChange} />
        </>
      );
    case "CALLOUT":
      return (
        <>
          <SelectField
            label="Tipo de destaque"
            value={block.tone}
            autoFocus={autoFocus}
            onChange={(event) => onChange({ ...block, tone: event.target.value as typeof block.tone })}
            options={TONE_OPTIONS}
            error={error("tone")}
          />
          <TextArea
            label="Texto do destaque"
            hint={MARKDOWN_HINT}
            value={block.markdown}
            onChange={(event) => onChange({ ...block, markdown: event.target.value })}
            error={error("markdown")}
          />
        </>
      );
    case "IMAGE":
      if (!block.assetId) {
        return (
          <ImageUpload
            lessonId={lessonId}
            autoFocus={autoFocus}
            missing={error("assetId")}
            onUpload={(image) => onChange({ ...block, ...image })}
          />
        );
      }
      return (
        <>
          <img src={block.url} alt="" className="max-h-40 max-w-full rounded-lg bg-white" />
          <TextField
            label="Texto alternativo"
            hint="Diz o que a imagem mostra a quem não pode vê-la."
            maxLength={300}
            autoFocus={autoFocus}
            value={block.altText ?? ""}
            onChange={(event) => onChange({ ...block, altText: event.target.value })}
            error={error("altText") ?? error("assetId")}
          />
          <CaptionField block={block} error={error} onChange={onChange} />
        </>
      );
  }
}

/** Uma linguagem fora da lista, vinda de outro lugar, continua disponível. */
function languageOptions(current: string) {
  const extra = current in LANGUAGES ? {} : { [current]: current };
  return Object.entries({ ...LANGUAGES, ...extra }).map(([value, label]) => ({ value, label }));
}

type CaptionFieldProps = Pick<BlockEditorProps, "error" | "onChange"> & {
  block: Extract<DraftBlock, { type: "CODE" | "IMAGE" }>;
};

function CaptionField({ block, error, onChange }: CaptionFieldProps) {
  return (
    <TextField
      label="Legenda (opcional)"
      maxLength={300}
      value={block.caption ?? ""}
      onChange={(event) => onChange({ ...block, caption: event.target.value })}
      error={error("caption")}
    />
  );
}

type UploadedImage = { assetId: string; url: string; altText: string; caption: string };
type ImageUploadProps = {
  lessonId: string;
  autoFocus: boolean;
  missing?: string;
  onUpload: (image: UploadedImage) => void;
};

/** Fica dentro do formulário da lição, por isso não é um formulário próprio. */
function ImageUpload({ lessonId, autoFocus, missing, onUpload }: ImageUploadProps) {
  const id = useId();
  const [file, setFile] = useState<File | null>(null);
  const [altText, setAltText] = useState("");
  const [credit, setCredit] = useState("");
  const [problem, setProblem] = useState<string>();
  const { mutate, error, isPending } = useUploadImage(lessonId);
  const fileError = problem ?? fieldError(error, "file") ?? missing;
  const generalError = error && !(error instanceof ApiError && Object.keys(error.fields).length > 0);

  function upload() {
    if (!file) return setProblem("Escolha uma imagem.");
    if (file.size > MAX_IMAGE_BYTES) return setProblem("A imagem precisa ter até 2 MB.");
    setProblem(undefined);
    mutate(
      { file, altText, credit },
      {
        // O crédito vai para a legenda, que é onde o aluno o vê.
        onSuccess: (asset) =>
          onUpload({ assetId: asset.id, url: asset.url, altText: asset.altText, caption: asset.credit }),
      },
    );
  }

  return (
    <div
      className="space-y-4"
      onKeyDown={(event) => {
        // Enter em um destes campos envia a imagem, e não a lição.
        if (event.key !== "Enter" || !(event.target instanceof HTMLInputElement) || event.target.type === "file") return;
        event.preventDefault();
        if (!isPending) upload();
      }}
    >
      {generalError && <Notice tone="error">{error.message}</Notice>}
      <div className="space-y-1.5">
        <label htmlFor={id} className="block font-semibold">
          Imagem
        </label>
        <p id={`${id}-hint`} className="text-sm text-muted">
          PNG, JPEG ou WebP, até 2 MB.
        </p>
        <input
          id={id}
          type="file"
          accept="image/png,image/jpeg,image/webp"
          autoFocus={autoFocus}
          aria-invalid={fileError ? true : undefined}
          aria-describedby={fileError ? `${id}-hint ${id}-error` : `${id}-hint`}
          onChange={(event) => {
            setFile(event.target.files?.[0] ?? null);
            setProblem(undefined);
          }}
          className="block w-full rounded-lg border border-field bg-page p-2 text-base file:mr-3 file:min-h-9 file:rounded file:border-0 file:bg-surface file:px-3 file:font-semibold file:text-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus aria-invalid:border-danger"
        />
        {fileError && (
          <p id={`${id}-error`} className="text-sm font-medium text-danger">
            {fileError}
          </p>
        )}
      </div>
      <TextField
        label="Texto alternativo"
        hint="Diz o que a imagem mostra a quem não pode vê-la."
        maxLength={300}
        value={altText}
        onChange={(event) => setAltText(event.target.value)}
        error={fieldError(error, "altText")}
      />
      <TextField
        label="Autoria e licença (opcional)"
        hint="Preencha se a imagem não for sua. Aparece na legenda."
        maxLength={300}
        value={credit}
        onChange={(event) => setCredit(event.target.value)}
        error={fieldError(error, "credit")}
      />
      <SmallButton inactive={isPending} onClick={upload}>
        {isPending ? "Enviando…" : "Enviar imagem"}
      </SmallButton>
    </div>
  );
}
