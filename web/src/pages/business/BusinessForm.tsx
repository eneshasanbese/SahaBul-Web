import { useEffect, useState, type FormEvent } from 'react'
import { useBlocker } from 'react-router'
import { hasCode } from '../../api/errors'
import { sendApplication, updateMyBusiness, type MyBusiness } from '../../api/myBusiness'
import type { Province } from '../../api/provinces'
import { Button } from '../../components/Button'
import { ConfirmDialog } from '../../components/ConfirmDialog'
import {
  BusinessPhoneField,
  FieldPair,
  SegmentedPicker,
  SelectField,
  TextAreaField,
  TextField,
} from '../../components/fields'
import { useStrip } from '../../components/StripProvider'
import { Tag } from '../../components/Tag'
import { businessRules, type PhoneType } from '../../forms/businessRules'
import { useForm } from '../../forms/useForm'
import { paths } from '../../routing/pages'

const phoneTypes = [
  { value: 'mobile' as const, label: 'Cep telefonu' },
  { value: 'landline' as const, label: 'Sabit hat / 0850' },
]

interface Values {
  name: string
  /** "+90"sız en çok 10 hane. */
  phone: string
  provinceId: string
  districtId: string
  address: string
  taxNumber: string
}

const emptyValues: Values = { name: '', phone: '', provinceId: '', districtId: '', address: '', taxNumber: '' }

interface Props {
  /** Backend'deki son hâli; başvuru hiç gönderilmediyse `null`. */
  saved: MyBusiness | null
  provinces: Province[]
  onSaved: (business: MyBusiness) => void
  /** Başvuru başka bir cihazdan gönderilmiş veya sonuçlanmış; son hâli yüklenir. */
  onOutdated: () => Promise<void>
}

/** Başvuru formu; onaylı işletmede bilgileri değiştirme formu. */
export function BusinessForm({ saved, provinces, onSaved, onOutdated }: Props) {
  const [values, setValues] = useState(() => valuesOf(saved))
  const [phoneType, setPhoneType] = useState(() => phoneTypeOf(saved))
  const [base, setBase] = useState(saved)
  const { formRef, errors, busy, send, clearErrors } = useForm()
  const { showInfo } = useStrip()
  const approved = saved?.status === 'APPROVED'

  // Sayfa arkada yenilenince, kişi bir şey değiştirmediyse form yeni bilgileri gösterir
  if (saved !== base) {
    setBase(saved)
    if (isSame(values, valuesOf(base))) {
      setValues(valuesOf(saved))
      setPhoneType(phoneTypeOf(saved))
    }
  }

  const change = (changes: Partial<Values>, ...fields: string[]) => {
    setValues((current) => ({ ...current, ...changes }))
    clearErrors(...fields)
  }

  const submit = (event: FormEvent) => {
    event.preventDefault()
    const phone = `+90${values.phone}`
    void send({
      checks: {
        name: businessRules.name(values.name),
        phone: businessRules.phone(phone, phoneType),
        districtId: businessRules.place(values.provinceId, values.districtId),
        address: businessRules.address(values.address),
        taxNumber: approved ? null : businessRules.taxNumber(values.taxNumber),
      },
      request: async () => {
        const info = {
          name: values.name.trim(),
          phone,
          districtId: Number(values.districtId),
          address: values.address.trim(),
        }
        if (approved) return updateMyBusiness(info)
        try {
          return await sendApplication({ ...info, taxNumber: values.taxNumber.trim() })
        } catch (error) {
          if (!hasCode(error, 'APPLICATION_NOT_EDITABLE')) throw error
          await onOutdated()
          return null
        }
      },
      onSuccess: (business) => {
        if (business === null) return
        onSaved(business)
        if (approved) showInfo('Değişiklikler kaydedildi.')
      },
    })
  }

  const districts = provinces.find((province) => String(province.id) === values.provinceId)?.districts
  const placeError = errors.districtId

  return (
    <div className="my-business-columns">
      {saved === null && (
        <p className="my-business-intro">
          İşletmeni tanıt. Yönetici onaylayınca saha ekleyip rezervasyon almaya başlarsın.
        </p>
      )}
      {saved?.status === 'REJECTED' && (
        <section className="card my-business-status" data-testid="application-status">
          <Tag tone="negative">Reddedildi</Tag>
          <p>
            <strong>Gerekçe:</strong> {saved.rejectionReason}
          </p>
        </section>
      )}
      <form ref={formRef} className="card my-business-form" onSubmit={submit} noValidate data-testid="business-form">
        <TextField
          name="name"
          label="İşletme adı"
          placeholder="Örn. Merkez Halı Saha"
          autoComplete="organization"
          value={values.name}
          onChange={(name) => change({ name }, 'name')}
          error={errors.name}
        />
        <div className="field">
          <span className="field-title">İşletme telefonu</span>
          <SegmentedPicker
            name="phoneType"
            label="İşletme telefonu"
            options={phoneTypes}
            value={phoneType}
            onChange={(type) => {
              setPhoneType(type)
              clearErrors('phone')
            }}
          />
        </div>
        <BusinessPhoneField
          name="phone"
          label="Numara"
          placeholder={phoneType === 'mobile' ? '5XX XXX XX XX' : '2XX XXX XX XX'}
          value={values.phone}
          onChange={(phone) => change({ phone }, 'phone')}
          error={errors.phone}
        />
        <FieldPair name="districtId" error={placeError}>
          <SelectField
            name="provinceId"
            label="İl"
            value={values.provinceId}
            onChange={(provinceId) => change({ provinceId, districtId: '' }, 'districtId')}
            options={provinces.map(toOption)}
            error={placeError !== undefined && values.provinceId === '' ? '' : undefined}
          />
          <SelectField
            name="districtId"
            label="İlçe"
            value={values.districtId}
            onChange={(districtId) => change({ districtId }, 'districtId')}
            options={districts?.map(toOption) ?? []}
            error={placeError !== undefined && values.provinceId !== '' ? '' : undefined}
            disabled={districts === undefined}
          />
        </FieldPair>
        <TextAreaField
          name="address"
          label="Açık adres"
          placeholder="Mahalle, cadde veya sokak, numara"
          maxLength={500}
          value={values.address}
          onChange={(address) => change({ address }, 'address')}
          error={errors.address}
        />
        <TextField
          name="taxNumber"
          label="Vergi numarası"
          placeholder="Yalnız rakam"
          inputMode="numeric"
          autoComplete="off"
          helper={approved ? 'Vergi numarası değiştirilemez.' : 'En çok 30 hane, boşluksuz.'}
          disabled={approved}
          value={values.taxNumber}
          onChange={(taxNumber) => change({ taxNumber }, 'taxNumber')}
          error={errors.taxNumber}
        />
        <Button type="submit" busy={busy} data-testid="submit">
          {approved ? 'Kaydet' : saved === null ? 'Başvuruyu gönder' : 'Yeniden gönder'}
        </Button>
      </form>
      {approved && <LeaveGuard dirty={!isSame(values, valuesOf(saved))} busy={busy} />}
    </div>
  )
}

/** Kaydedilmemiş değişiklik varken sayfadan çıkmadan önce sorar; kaydetme sürerken çıkılmaz. */
function LeaveGuard({ dirty, busy }: { dirty: boolean; busy: boolean }) {
  const blocker = useBlocker(
    ({ currentLocation, nextLocation }) =>
      (dirty || busy) &&
      nextLocation.pathname !== currentLocation.pathname &&
      // Oturumu kapanan kişi Giriş'e gider
      nextLocation.pathname !== paths.login,
  )
  useEffect(() => {
    if (blocker.state === 'blocked' && busy) blocker.reset()
  }, [blocker, busy])

  if (blocker.state !== 'blocked' || busy) return null
  return (
    <ConfirmDialog
      title="Kaydetmeden çıkılsın mı?"
      text="İşletme bilgilerinde yaptığın değişiklik silinir."
      confirmLabel="Kaydetmeden çık"
      cancelLabel="Düzenlemeye devam et"
      onConfirm={async () => blocker.proceed()}
      onCancel={() => blocker.reset()}
    />
  )
}

const toOption = ({ id, name }: { id: number; name: string }) => ({ value: String(id), label: name })

function valuesOf(business: MyBusiness | null): Values {
  if (business === null) return emptyValues
  return {
    name: business.name,
    phone: business.phone.slice('+90'.length),
    provinceId: String(business.provinceId),
    districtId: String(business.districtId),
    address: business.address,
    taxNumber: business.taxNumber,
  }
}

function phoneTypeOf(business: MyBusiness | null): PhoneType {
  return business === null || business.phone.startsWith('+905') ? 'mobile' : 'landline'
}

/** Kenardaki boşluk kaydedilmediği için değişiklik sayılmaz. */
function isSame(first: Values, second: Values): boolean {
  return (Object.keys(first) as (keyof Values)[]).every((field) => first[field].trim() === second[field].trim())
}
