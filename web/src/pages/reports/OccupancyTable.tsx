import type { OccupancyRow } from '../../api/reports'
import { hourText, WEEKDAYS_FROM_MONDAY } from '../../format/formats'

/** Gün ve saate göre doluluk yüzdeleri; altında renklerin ölçeği. */
export function OccupancyTable({ rows }: { rows: OccupancyRow[] }) {
  return (
    <div className="card occupancy">
      <table data-testid="occupancy">
        <thead>
          <tr>
            <td />
            {WEEKDAYS_FROM_MONDAY.map((weekday) => (
              <th key={weekday} scope="col">
                {weekday}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map(({ hour, percents }) => (
            <tr key={hour} data-testid={`hour-${hour}`}>
              <th scope="row">{hourText(hour)}</th>
              {percents.map((percent, index) => (
                <td
                  key={index}
                  className={percent === null ? 'occupancy-none' : `occupancy-${levelOf(percent)}`}
                  data-testid={`cell-${hour}-${index + 1}`}
                >
                  {percent ?? '–'}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
      <div className="occupancy-scale" aria-hidden>
        %0
        <span>
          {[1, 2, 3, 4, 5].map((level) => (
            <i key={level} className={`occupancy-${level}`} />
          ))}
        </span>
        %100
      </div>
    </div>
  )
}

/** %0–20 → 1, %21–40 → 2, …, %81–100 → 5 */
function levelOf(percent: number): number {
  return Math.max(1, Math.ceil(percent / 20))
}
