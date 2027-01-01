import { Calendar, Plus, X } from 'lucide-react'
import { useRef, useState, type FormEvent } from 'react'
import { generatePath, Navigate, useNavigate, useParams } from 'react-router'
import { openAd, type NewAd, type PlayerLevel, type PlayerPosition } from '../../api/ads'
import { loadBooking, type BookingDetail } from '../../api/bookings'
import { ApiError, hasCode, isNotFound, ServerError } from '../../api/errors'
import { useLoad } from '../../api/useLoad'
import { BookingCard } from '../../components/BookingCard'
import { Button } from '../../components/Button'
import { ErrorView } from '../../components/ErrorView'
import { DigitField, FieldPair, PriceField, SegmentedPicker, SelectField, TextAreaField } from '../../components/fields'
import { LeaveGuard } from '../../components/LeaveGuard'
import { PageHeader } from '../../components/PageHeader'
import { Skeleton } from '../../components/Skeleton'
import { StatusView } from '../../components/StatusView'
import { useStrip } from '../../components/StripProvider'
import { parsePrice } from '../../format/price'
import { adRules, MAX_AD_ROWS, playerPairError } from '../../forms/adRules'
import { useForm, type FieldErrors } from '../../forms/useForm'
import { paths } from '../../routing/pages'
import { useGoBack } from '../../routing/useGoBack'
import { levels, levelTexts, positions, positionTexts } from './adTexts'
import './ads.css'

const MAX_NOTE = 500

/** İlanın artık açılamama nedeni → şeritte yazan. */
const closedTexts: Record<string, string> = {
  AD_WINDOW_CLOSED: 'Maça 30 dakikadan az kaldığı için ilan açılamaz.',
  BOOKING_ALREADY_CANCELLED: 'Rezervasyon iptal edildiği için ilan açılamaz.',
}

/** Ekran 15: İlan aç (FR-48). */
export function NewAdPage() {
  const { bookingId = '' } = useParams()
  const id = /^[1-9]\d{0,17}$/.test(bookingId) ? Number(bookingId) : 0
  const goBack = useGoBack(generatePath(paths.booking, { bookingId }))
  return (
    <div className="ad-page">
      <PageHeader title="İlan aç" onBack={goBack} />
      <NewAdContent key={id} bookingId={id} onClosed={goBack} />
    </div>
  )
}

function NewAdContent({ bookingId, onClosed }: { bookingId: number; onClosed: () => void }) {
  const { load, reload } = useLoad(`new-ad ${bookingId}`, () => loadBooking(bookingId))
  if (load.status === 'loading') {
    return (
      <div className="ad-detail" role="status" aria-label="Yükleniyor">
        <Skeleton height={86} />
        <Skeleton height={260} />
      </div>
    )
  }
  if (load.status === 'error') {
    if (!isNotFound(load.error)) return <ErrorView error={load.error} onRetry={reload} />
    return (
      <StatusView
        testId="booking-missing"
        icon={Calendar}
        title="Rezervasyon bulunamadı"
        text="Rezervasyonlarını listeden açabilirsin."
      />
    )
  }
  const { ad, adAllowed } = load.data
  // Adresi yazılarak açıldıysa ilan zaten açık veya açılamaz olabilir
  if (ad !== null) return <Navigate to={adPath(ad.id)} replace />
  if (!adAllowed) return <Navigate to={generatePath(paths.booking, { bookingId: String(bookingId) })} replace />
  return <NewAdForm booking={load.data} onClosed={onClosed} />
}

interface RowValues {
  /** Satırın formdaki kimliği; başka satır silinince değişmez. */
  key: number
  position: PlayerPosition | ''
  count: string
  level: PlayerLevel
  fee: string
}

const emptyRow = (key: number): RowValues => ({ key, position: '', count: '', level: 'INTERMEDIATE', fee: '' })

const levelOptions = levels.map((value) => ({ value, label: levelTexts[value] }))
const positionOptions = positions.map((value) => ({ value, label: positionTexts[value] }))

function NewAdForm({ booking, onClosed }: { booking: BookingDetail; onClosed: () => void }) {
  const [rows, setRows] = useState([emptyRow(1)])
  const nextKey = useRef(2)
  const [note, setNote] = useState('')
  const { formRef, errors, busy, send, clearErrors } = useForm()
  const { showInfo } = useStrip()
  const navigate = useNavigate()
  const leaving = useRef(false)

  const changeRow = (key: number, changes: Partial<RowValues>) => {
    setRows((current) => current.map((row) => (row.key === key ? { ...row, ...changes } : row)))
    clearErrors(...Object.keys(changes).map((field) => `${field}-${key}`))
  }

  const submit = (event: FormEvent) => {
    event.preventDefault()
    const checks: Record<string, string | null> = {}
    for (const { key, position, count, fee } of rows) {
      checks[`position-${key}`] = adRules.position(position)
      checks[`count-${key}`] = adRules.count(count)
      checks[`fee-${key}`] = adRules.fee(fee)
    }
    void send({
      checks,
      request: () =>
        openOrFind({
          bookingId: booking.id,
          note: note.trim() || null,
          positions: rows.map(({ position, count, level, fee }) => ({
            position: position as PlayerPosition,
            level,
            neededCount: Number(count),
            feePerPerson: Number(parsePrice(fee) ?? 0),
          })),
        }),
      onSuccess: (adId) => {
        leaving.current = true
        void navigate(adPath(adId), { replace: true })
      },
      onError: (error) => {
        const text = error instanceof ApiError ? closedTexts[error.code] : undefined
        if (text === undefined) return false
        leaving.current = true
        onClosed()
        showInfo(text)
        return true
      },
      fieldErrorsOf: (error) => fieldErrorsOf(error, rows),
    })
  }

  const first = rows[0]!
  const dirty =
    rows.length > 1 ||
    note !== '' ||
    first.position !== '' ||
    first.count !== '' ||
    first.fee !== '' ||
    first.level !== 'INTERMEDIATE'
  return (
    <>
      <form ref={formRef} className="ad-detail" onSubmit={submit} noValidate data-testid="ad-form">
        <BookingCard
          businessName={booking.businessName}
          pitchName={booking.pitchName}
          districtName={booking.districtName}
          startsAt={booking.startsAt}
        />
        <h2 className="section-title">Aranan oyuncular</h2>
        {rows.map((row, index) => (
          <RowForm
            key={row.key}
            row={row}
            number={index + 1}
            errors={errors}
            onChange={(changes) => changeRow(row.key, changes)}
            onRemove={
              rows.length > 1 ? () => setRows((current) => current.filter(({ key }) => key !== row.key)) : undefined
            }
          />
        ))}
        {rows.length < MAX_AD_ROWS && (
          <button
            type="button"
            className="link-button ad-add-row"
            onClick={() => {
              const key = nextKey.current++
              setRows((current) => [...current, emptyRow(key)])
            }}
            data-testid="add-row"
          >
            <Plus size={18} aria-hidden />
            Satır ekle
          </button>
        )}
        <TextAreaField
          name="note"
          label="Not (isteğe bağlı)"
          placeholder="Örn. maçtan 15 dakika önce sahada olalım."
          maxLength={MAX_NOTE}
          value={note}
          onChange={(value) => {
            setNote(value)
            clearErrors('note')
          }}
          error={errors.note}
        />
        <p className="info-box">
          İsteğini kabul ettiğin oyuncularla birbirinizin telefon numarasını görürsünüz.
        </p>
        <Button type="submit" busy={busy} data-testid="submit">
          İlanı yayınla
        </Button>
      </form>
      <LeaveGuard dirty={dirty} busy={busy} text="Yazdığın bilgiler silinir." leaving={leaving} />
    </>
  )
}

interface RowFormProps {
  row: RowValues
  number: number
  errors: FieldErrors
  onChange: (changes: Partial<RowValues>) => void
  /** Tek satır silinmez. */
  onRemove?: () => void
}

function RowForm({ row, number, errors, onChange, onRemove }: RowFormProps) {
  const { key } = row
  const positionError = errors[`position-${key}`]
  const countError = errors[`count-${key}`]
  return (
    <section className="card ad-row-form" aria-label={`${number}. satır`}>
      <header>
        <h3>{number}. satır</h3>
        {onRemove && (
          <button type="button" onClick={onRemove} aria-label={`${number}. satırı sil`} data-testid={`remove-row-${key}`}>
            <X size={18} aria-hidden />
          </button>
        )}
      </header>
      <FieldPair name={`player-${key}`} error={playerPairError(positionError, countError)}>
        <SelectField
          name={`position-${key}`}
          label="Mevki"
          value={row.position}
          onChange={(value) => onChange({ position: positions.find((position) => position === value) ?? '' })}
          options={positionOptions}
          error={positionError === undefined ? undefined : ''}
        />
        <DigitField
          name={`count-${key}`}
          label="Kaç kişi"
          placeholder="1"
          digits={3}
          value={row.count}
          onChange={(count) => onChange({ count })}
          error={countError === undefined ? undefined : ''}
        />
      </FieldPair>
      <div className="field">
        <span className="field-title">Seviye</span>
        <SegmentedPicker
          name={`level-${key}`}
          label="Seviye"
          options={levelOptions}
          value={row.level}
          onChange={(level) => onChange({ level })}
        />
      </div>
      <PriceField
        name={`fee-${key}`}
        label="Kişi başı ücret"
        helper="Yalnız bilgidir; uygulama tahsil etmez."
        value={row.fee}
        onChange={(fee) => onChange({ fee })}
        error={errors[`fee-${key}`]}
      />
    </section>
  )
}

/** İlanı açar. Zaten açık ilan varsa (ör. önceki isteğin cevabı yolda kayboldu) onun kimliğini bulur. */
async function openOrFind(ad: NewAd): Promise<number> {
  try {
    return (await openAd(ad)).id
  } catch (error) {
    if (!hasCode(error, 'AD_ALREADY_OPEN')) throw error
    const booking = await loadBooking(ad.bookingId)
    if (booking.ad === null) throw new ServerError()
    return booking.ad.id
  }
}

/** Backend'in alan adı → formdaki adı. */
const rowFields: Record<string, string> = { position: 'position', neededCount: 'count', feePerPerson: 'fee' }

/** Backend'in "positions[1].feePerPerson" gibi hatalarını satırlara dağıtır; formda yeri olmayanı atlar. */
function fieldErrorsOf(error: ApiError, rows: RowValues[]): FieldErrors {
  const result: FieldErrors = {}
  for (const [field, message] of Object.entries(error.fieldErrors)) {
    const match = /^positions\[(\d+)\]\.(\w+)$/.exec(field)
    const row = match ? rows[Number(match[1])] : undefined
    const rowField = match ? rowFields[match[2]!] : undefined
    if (field === 'note') result.note = message
    else if (row && rowField) result[`${rowField}-${row.key}`] = message
  }
  return result
}

const adPath = (id: number) => generatePath(paths.ad, { adId: String(id) })
