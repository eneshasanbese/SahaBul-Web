import type { AdRow } from '../../api/ads'
import { feePerPersonText, levelTexts, positionTexts } from './adTexts'

interface Props {
  rows: AdRow[]
  /** İlan sahibinde "dolan/aranan", diğerlerinde kalan yer yazar. */
  own: boolean
  selectedId?: number
  /** Verilirse dolmamış satır seçilir; seçili satıra yeniden basınca seçim kalkar. */
  onSelect?: (rowId: number) => void
}

/** İlanda aranan oyuncular. */
export function WantedPlayers({ rows, own, selectedId, onSelect }: Props) {
  return (
    <div className="card">
      {rows.map((row) => {
        const full = row.openCount === 0
        const content = (
          <>
            <span className="wanted-text">
              <strong>{positionTexts[row.position]}</strong>
              <span>
                {levelTexts[row.level]} · {feePerPersonText(row.feePerPerson)}
              </span>
            </span>
            <strong className="wanted-place">{placeOf(row, own)}</strong>
          </>
        )
        const className = full ? 'wanted wanted-full' : 'wanted'
        const testId = `position-${row.id}`
        if (!onSelect) {
          return (
            <div key={row.id} className={className} data-testid={testId}>
              {content}
            </div>
          )
        }
        return (
          <button
            key={row.id}
            type="button"
            className={className}
            onClick={() => onSelect(row.id)}
            disabled={full}
            aria-pressed={row.id === selectedId}
            data-testid={testId}
          >
            <span className="wanted-ring" aria-hidden />
            {content}
          </button>
        )
      })}
    </div>
  )
}

function placeOf({ neededCount, openCount }: AdRow, own: boolean): string {
  if (own) return `${neededCount - openCount}/${neededCount}`
  return openCount === 0 ? 'Doldu' : `${openCount} yer`
}
