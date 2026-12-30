import ReactMarkdown, { type Components } from "react-markdown";
import remarkGfm from "remark-gfm";

const LINK =
  "rounded font-semibold text-link underline underline-offset-4 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus";
const HEADING = "font-bold text-balance";

/** O título da lição é h2, por isso os do texto começam em h3. */
const COMPONENTS: Components = {
  h1: ({ children }) => <h3 className={`text-xl ${HEADING}`}>{children}</h3>,
  h2: ({ children }) => <h4 className={`text-lg ${HEADING}`}>{children}</h4>,
  h3: ({ children }) => <h5 className={HEADING}>{children}</h5>,
  h4: ({ children }) => <h6 className={HEADING}>{children}</h6>,
  h5: ({ children }) => <h6 className={HEADING}>{children}</h6>,
  a: ({ href, children }) => (
    <a href={href} target="_blank" rel="noreferrer" className={LINK}>
      {children}
    </a>
  ),
  ul: ({ children }) => <ul className="list-disc space-y-1 pl-6">{children}</ul>,
  ol: ({ children, start }) => (
    <ol start={start} className="list-decimal space-y-1 pl-6">
      {children}
    </ol>
  ),
  blockquote: ({ children }) => <blockquote className="space-y-3 border-l-4 border-line pl-4">{children}</blockquote>,
  code: ({ children }) => <code className="rounded bg-surface px-1.5 py-0.5 font-mono text-[0.9em]">{children}</code>,
  pre: ({ children }) => (
    // tabIndex: quem usa teclado precisa conseguir rolar o código para o lado.
    <pre tabIndex={0} className={`${CODE_BOX} [&_code]:bg-transparent [&_code]:p-0`}>
      {children}
    </pre>
  ),
  table: ({ children }) => (
    <div tabIndex={0} className="overflow-x-auto focus-visible:outline-2 focus-visible:outline-focus">
      <table className="border-collapse text-left">{children}</table>
    </div>
  ),
  th: ({ children }) => <th className="border border-line bg-surface px-3 py-2">{children}</th>,
  td: ({ children }) => <td className="border border-line px-3 py-2">{children}</td>,
  hr: () => <hr className="border-line" />,
};

export const CODE_BOX =
  "overflow-x-auto rounded-xl bg-code p-4 text-on-code sm:p-5 font-mono text-[0.95rem] leading-relaxed focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus";

/** HTML aparece como texto, nunca como página, e imagem só entra por bloco próprio. */
export function Markdown({ children }: { children: string }) {
  return (
    <div className="space-y-3 leading-relaxed break-words">
      <ReactMarkdown remarkPlugins={[remarkGfm]} disallowedElements={["img"]} components={COMPONENTS}>
        {children}
      </ReactMarkdown>
    </div>
  );
}
