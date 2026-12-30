import { Dialog } from '../../components/Dialog'

/** Ödeme modülünün tanıdığı kartlar (docs/03, 8. bölüm). */
const testCards = [
  { number: '4111 1111 1111 1111', result: 'Ödeme başarılı' },
  { number: '4000 0000 0000 9995', result: 'Bakiye yetersiz' },
  { number: '4000 0000 0000 0002', result: 'Kart reddedildi' },
]

interface Props {
  onSelect: (number: string) => void
  onClose: () => void
}

export function TestCardsDialog({ onSelect, onClose }: Props) {
  return (
    <Dialog title="Test kartları" onClose={onClose} testId="test-cards-dialog">
      <p className="payment-note">
        Birine dokununca numarası kart alanına yazılır. Son kullanma için geçmemiş bir tarih, CVV için 3 hane yaz.
      </p>
      <ul className="test-cards">
        {testCards.map(({ number, result }) => (
          <li key={number}>
            <button type="button" onClick={() => onSelect(number)} data-testid={`test-card-${number.slice(-4)}`}>
              <strong>{number}</strong>
              <span>{result}</span>
            </button>
          </li>
        ))}
      </ul>
    </Dialog>
  )
}
