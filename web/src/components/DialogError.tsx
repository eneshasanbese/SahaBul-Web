/** Penceredeki işlemin hatası; düğmesinin üstünde durur. */
export function DialogError({ text }: { text: string | null }) {
  if (text === null) return null
  return (
    <p className="field-error" role="alert" data-testid="dialog-error">
      {text}
    </p>
  )
}
