import type { useCountdown } from '../../forms/useCountdown'

interface Props {
  /** Yeni kod istenebilmesine kalan süre. */
  countdown: ReturnType<typeof useCountdown>
  busy: boolean
  onClick: () => void
}

/** "Yeni kod iste (0:45)"; süre bitince basılır. */
export function NewCodeButton({ countdown, busy, onClick }: Props) {
  const waiting = countdown.seconds > 0
  return (
    <p className="auth-centered">
      <button
        type="button"
        className="auth-link-button"
        disabled={busy || waiting}
        onClick={onClick}
        data-testid="new-code"
      >
        {waiting ? `Yeni kod iste (${countdown.label})` : 'Yeni kod iste'}
      </button>
    </p>
  )
}
