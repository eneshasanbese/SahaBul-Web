import './quote-box.css'

/** Birinin yazdığı metinden alıntı; en çok 2 satır görünür. */
export function QuoteBox({ author, text }: { author: string; text: string }) {
  return (
    <span className="quote-box" data-testid="quote">
      <span>
        <strong>{author}</strong> {text}
      </span>
    </span>
  )
}
