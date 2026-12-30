import { Check, ChevronLeft, Timer, TimerOff, TriangleAlert, WifiOff } from 'lucide-react'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, Navigate, useBlocker, useLocation, useNavigate, useParams } from 'react-router'
import { loadPaymentResult, payBooking, releaseHold, type PaymentResult, type SlotHold } from '../../api/bookings'
import { ApiError, type AppError } from '../../api/errors'
import { BookingCard } from '../../components/BookingCard'
import { Button } from '../../components/Button'
import { ConfirmDialog } from '../../components/ConfirmDialog'
import { CheckField, CvvField, DigitField, FieldMessage, FieldPair, TextField } from '../../components/fields'
import { StatusView } from '../../components/StatusView'
import { dayDate, hourRange, money } from '../../format/formats'
import { turkeyDay, turkeyHour, turkeyToday } from '../../format/hourOptions'
import { cardRules } from '../../forms/cardRules'
import { useCountdown } from '../../forms/useCountdown'
import { useForm } from '../../forms/useForm'
import { paths } from '../../routing/pages'
import { TestCardsDialog } from './TestCardsDialog'
import './payment.css'

/** Sonuç bu kadar süre, bu aralıklarla kendiliğinden sorulur (FR-38). */
const ASK_FOR_MS = 30_000
const ASK_EVERY_MS = 3_000

const declineTexts: Record<string, string> = {
  INSUFFICIENT_FUNDS: 'Bakiye yetersiz. Başka bir kartla dene.',
  CARD_DECLINED: 'Kart reddedildi. Başka bir kartla dene.',
  NOT_TEST_CARD: 'Bu kart test kartı değil. Test kartlarından birini kullan.',
}

/**
 * - `form`: kart bilgileri yazılıyor veya ödeme isteği sürüyor
 * - `asking`: bağlantı koptu, sonuç soruluyor
 * - `unknown`: sonuç öğrenilemedi
 * - `expired`: ayrılan süre doldu
 * - `paid`: rezervasyon kesinleşti
 */
type Step = 'form' | 'asking' | 'unknown' | 'expired' | 'paid'

/** Ekran 10: Ödeme. Ayrılan saatin bilgisi tarayıcı geçmişindedir; bilgi yoksa Saha arama açılır. */
export function PaymentPage() {
  const { bookingId } = useParams()
  const { state } = useLocation()
  const hold = state?.hold as SlotHold | undefined
  if (hold === undefined || String(hold.id) !== bookingId) return <Navigate to={paths.pitches} replace />
  return <Payment key={hold.id} hold={hold} alreadyPaid={state.paid === true} />
}

function Payment({ hold, alreadyPaid }: { hold: SlotHold; alreadyPaid: boolean }) {
  const [step, setStep] = useState<Step>(alreadyPaid ? 'paid' : 'form')
  const [cardHolder, setCardHolder] = useState('')
  const [cardNumber, setCardNumber] = useState('')
  const [expiry, setExpiry] = useState('')
  const [cvv, setCvv] = useState('')
  const [accepted, setAccepted] = useState(false)
  /** Sayfa açıkken 3 saatin altına inildiyse backend onay ister (FR-29). */
  const [acceptanceAsked, setAcceptanceAsked] = useState(false)
  const [showTestCards, setShowTestCards] = useState(false)
  const [releasing, setReleasing] = useState(false)
  const { formRef, errors, busy, send, showFieldErrors, clearErrors } = useForm()
  const countdown = useCountdown(hold.expiresAt)
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const needsAcceptance = hold.nonRefundable || acceptanceAsked

  // Süre ödeme veya bırakma isteği sürerken biterse önce sonuç beklenir
  useEffect(() => {
    if (countdown.seconds > 0 || step !== 'form' || busy || releasing) return
    setShowTestCards(false)
    setStep('expired')
  }, [countdown.seconds, step, busy, releasing])

  const acceptance = useRef<HTMLInputElement>(null)
  useEffect(() => {
    if (acceptanceAsked) acceptance.current?.focus()
  }, [acceptanceAsked])

  const showPaid = () => {
    setStep('paid')
    // Sayfa yenilenirse yeniden form açılmasın
    void navigate(pathname, { replace: true, state: { hold, paid: true } })
  }

  /** Ödeme alınmadı: süre varsa form girilen bilgilerle geri gelir. */
  const backToForm = () => {
    const expired = Date.now() >= hold.expiresAt
    setStep(expired ? 'expired' : 'form')
    return !expired
  }

  const showResult = ({ status, declineReason }: PaymentResult | { status: 'UNKNOWN'; declineReason: null }) => {
    if (status === 'SUCCEEDED') showPaid()
    else if (status === 'UNKNOWN') setStep('unknown')
    else if (backToForm()) {
      showFieldErrors({ cardNumber: declineTexts[declineReason ?? ''] ?? declineTexts.CARD_DECLINED! })
    }
  }

  const showFailure = (error: AppError) => {
    const code = error instanceof ApiError ? error.code : null
    if (code === 'BOOKING_ALREADY_PAID') {
      showPaid()
      return true
    }
    if (code === 'HOLD_EXPIRED') {
      setStep('expired')
      return true
    }
    // Oturum düştüyse Giriş zaten açıldı
    if (error instanceof ApiError && error.status === 401) return true
    if (!backToForm()) return true
    if (code === 'NON_REFUNDABLE_NOT_ACCEPTED') {
      setAcceptanceAsked(true)
      return true
    }
    return false
  }

  const open = useRef(true)
  useEffect(() => {
    open.current = true
    return () => {
      open.current = false
    }
  }, [])

  /** Son denemenin kimliği; sonuç hep bununla sorulur. */
  const requestId = useRef('')

  const askResult = async () => {
    setStep('asking')
    const started = Date.now()
    while (open.current) {
      try {
        return await loadPaymentResult(hold.id, requestId.current)
      } catch (error) {
        if (error instanceof ApiError) throw error
        if (Date.now() - started >= ASK_FOR_MS) break
        await new Promise((resolve) => setTimeout(resolve, ASK_EVERY_MS))
      }
    }
    return { status: 'UNKNOWN' as const, declineReason: null }
  }

  const outcome = { onSuccess: showResult, onError: showFailure, stripText: () => 'Ödeme alınmadı.' }

  const pay = (event: FormEvent) => {
    event.preventDefault()
    void send({
      checks: {
        cardHolder: cardRules.holder(cardHolder),
        cardNumber: cardRules.number(cardNumber),
        expiry: cardRules.expiry(expiry, turkeyToday()),
        cvv: cardRules.cvv(cvv),
        nonRefundableAccepted: needsAcceptance && !accepted ? 'Ödemek için bu kutuyu işaretle.' : null,
      },
      request: async () => {
        requestId.current = crypto.randomUUID()
        try {
          return await payBooking(hold.id, {
            requestId: requestId.current,
            cardHolder: cardHolder.trim(),
            cardNumber: cardNumber.replaceAll(' ', ''),
            expiry,
            cvv,
            nonRefundableAccepted: needsAcceptance && accepted,
          })
        } catch (error) {
          if (error instanceof ApiError) throw error
          // Ödeme alınmış olabilir; yeniden ödenmez, sonucu sorulur
          return askResult()
        }
      },
      ...outcome,
    })
  }

  // Sonuç belli olana kadar sayfadan çıkılmaz; formdayken çıkmak için onay istenir
  const undecided = step === 'form' || step === 'asking' || step === 'unknown'
  const blocker = useBlocker(
    ({ currentLocation, nextLocation }) =>
      undecided && nextLocation.pathname !== currentLocation.pathname && nextLocation.pathname !== paths.login,
  )
  const askingToLeave = blocker.state === 'blocked' && (releasing || (step === 'form' && !busy))
  useEffect(() => {
    if (blocker.state === 'blocked' && !askingToLeave) blocker.reset()
  }, [blocker, askingToLeave])

  const unsettled = step === 'asking' || step === 'unknown' || busy
  useEffect(() => {
    if (!unsettled) return
    const warn = (event: BeforeUnloadEvent) => event.preventDefault()
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [unsettled])

  const release = async () => {
    setReleasing(true)
    try {
      await releaseHold(hold.id)
      // Tarayıcının ileri düğmesi bırakılmış saatin ödemesini açmasın
      window.history.replaceState({ ...window.history.state, usr: null }, '')
      blocker.proceed?.()
    } catch (error) {
      if (!(error instanceof ApiError && error.code === 'BOOKING_ALREADY_PAID')) throw error
      showPaid()
    } finally {
      setReleasing(false)
    }
  }

  const start = `${dayDate(turkeyDay(hold.startsAt))}, ${hourRange(turkeyHour(hold.startsAt))}`
  const goBack = () => void navigate(-1)

  return (
    <div className="payment-page">
      <header className="payment-header">
        {(step === 'form' || step === 'expired') && (
          <button
            type="button"
            className="payment-back"
            onClick={goBack}
            disabled={busy}
            aria-label="Geri"
            data-testid="back"
          >
            <ChevronLeft size={22} aria-hidden />
          </button>
        )}
        <h1>Ödeme</h1>
      </header>

      {step === 'form' && (
        <div className="payment-columns">
          <p className="info-box payment-warning">
            <TriangleAlert size={18} aria-hidden />
            <span>
              <strong>Test ortamıdır, gerçek kart girmeyin.</strong>{' '}
              <button
                type="button"
                className="payment-link"
                onClick={() => setShowTestCards(true)}
                disabled={busy}
                data-testid="test-cards"
              >
                Test kartları
              </button>
            </span>
          </p>
          <form id="payment-form" ref={formRef} onSubmit={pay} noValidate data-testid="payment-form">
            <fieldset className="payment-fields" disabled={busy}>
              <h2 className="section-title">Kart bilgileri</h2>
              <TextField
                name="cardHolder"
                label="Kart üzerindeki isim"
                autoComplete="off"
                value={cardHolder}
                onChange={(value) => {
                  setCardHolder(value)
                  clearErrors('cardHolder')
                }}
                error={errors.cardHolder}
              />
              <DigitField
                name="cardNumber"
                label="Kart numarası"
                placeholder="0000 0000 0000 0000"
                digits={16}
                group={4}
                separator=" "
                value={cardNumber}
                onChange={(value) => {
                  setCardNumber(value)
                  clearErrors('cardNumber')
                }}
                error={errors.cardNumber}
              />
              <div>
                <FieldPair name="expiry" error={errors.expiry}>
                  <DigitField
                    name="expiry"
                    label="Son kullanma"
                    placeholder="AA/YY"
                    digits={4}
                    group={2}
                    separator="/"
                    value={expiry}
                    onChange={(value) => {
                      setExpiry(value)
                      clearErrors('expiry')
                    }}
                    error={errors.expiry === undefined ? undefined : ''}
                  />
                  <CvvField
                    name="cvv"
                    label="CVV"
                    placeholder="3 hane"
                    value={cvv}
                    onChange={(value) => {
                      setCvv(value)
                      clearErrors('cvv')
                    }}
                    error={errors.cvv === undefined ? undefined : ''}
                  />
                </FieldPair>
                <FieldMessage name="cvv" error={errors.cvv} />
              </div>
              {needsAcceptance && (
                <div>
                  <p className="info-box" data-testid="non-refundable">
                    <strong>Maça 3 saatten az kaldı.</strong> Bu rezervasyon iptal ve iade edilemez.
                  </p>
                  <CheckField
                    ref={acceptance}
                    name="nonRefundableAccepted"
                    label="İptal ve iade edilemeyeceğini anladım."
                    checked={accepted}
                    onChange={(value) => {
                      setAccepted(value)
                      clearErrors('nonRefundableAccepted')
                    }}
                    error={errors.nonRefundableAccepted}
                  />
                </div>
              )}
            </fieldset>
          </form>
          <div className="payment-side">
            <div className="payment-booking">
              <BookingCard {...hold} />
            </div>
            <div className="pay-bar">
              <p className="pay-bar-text">
                <span className="pay-bar-time" role="timer">
                  <Timer size={16} aria-hidden />
                  Kalan süre <strong data-testid="remaining">{countdown.label}</strong>
                </span>
                <strong className="pay-bar-price">{money(hold.price)}</strong>
              </p>
              <Button type="submit" form="payment-form" busy={busy} data-testid="submit">
                Öde
              </Button>
            </div>
          </div>
        </div>
      )}

      {step === 'asking' && (
        <StatusView
          testId="payment-asking"
          title="Ödemenin sonucunu soruyoruz"
          text="Bağlantı koptu. Bağlantı gelince sonucu öğreneceğiz…"
        />
      )}
      {step === 'unknown' && (
        <StatusView
          testId="payment-unknown"
          icon={WifiOff}
          title="Ödemenin sonucu öğrenilemedi"
          text="İnternetini kontrol edip yeniden sor."
        >
          <Button onClick={() => void send({ request: askResult, ...outcome })} data-testid="ask-again">
            Yeniden sor
          </Button>
        </StatusView>
      )}
      {step === 'expired' && (
        <StatusView
          testId="payment-expired"
          icon={TimerOff}
          title="Süre doldu"
          text="Ayırdığın saat boşaldı. Hâlâ boşsa yeniden seçebilirsin."
        >
          <Button onClick={goBack} data-testid="back-to-pitch">
            Saha sayfasına dön
          </Button>
        </StatusView>
      )}
      {step === 'paid' && (
        <StatusView
          testId="payment-paid"
          icon={Check}
          title="Rezervasyonun kesinleşti"
          text={
            <>
              {hold.businessName} · {hold.pitchName}
              <br />
              {start}
            </>
          }
        >
          <Button
            onClick={() => void navigate(`${paths.bookings}/${hold.id}`, { replace: true })}
            data-testid="open-booking"
          >
            Rezervasyonu gör
          </Button>
          <Link to={paths.pitches} replace className="payment-other" data-testid="open-pitches">
            Sahalara dön
          </Link>
        </StatusView>
      )}

      {showTestCards && (
        <TestCardsDialog
          onSelect={(number) => {
            setCardNumber(number)
            clearErrors('cardNumber')
            setShowTestCards(false)
          }}
          onClose={() => setShowTestCards(false)}
        />
      )}
      {askingToLeave && (
        <ConfirmDialog
          title="Ödemeden çıkılsın mı?"
          text="Saati senin için 5 dakikalığına ayırdık. Çıkarsan saat hemen boşalır ve başkası alabilir."
          confirmLabel="Saati bırak"
          cancelLabel="Ödemeye devam et"
          onConfirm={release}
          onCancel={() => blocker.reset?.()}
        />
      )}
    </div>
  )
}
