/** O erro de um conjunto de campos, como uma lista vazia. O de um campo só vai no próprio campo. */
export function FieldAlert({ children }: { children?: string }) {
  return children ? (
    <p role="alert" className="text-sm font-medium text-danger">
      {children}
    </p>
  ) : null;
}
