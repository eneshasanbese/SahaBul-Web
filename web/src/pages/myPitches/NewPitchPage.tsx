import { generatePath, useNavigate } from 'react-router'
import { addPitch } from '../../api/myPitches'
import { PageHeader } from '../../components/PageHeader'
import { paths } from '../../routing/pages'
import { useGoBack } from '../../routing/useGoBack'
import { PitchForm } from './PitchForm'
import './my-pitches.css'

/** Ekran 19'un yeni saha hâli. Eklenen sahanın düzenleme sayfası, çalışma saatleriyle açılır. */
export function NewPitchPage() {
  const navigate = useNavigate()
  const goBack = useGoBack(paths.myPitches)
  return (
    <div className="my-pitches">
      <PageHeader title="Saha ekle" onBack={goBack} />
      <p className="pitch-edit-intro">
        Önce bilgileri kaydet. Fotoğraf, çalışma saati ve fiyatları sonra eklersin.
      </p>
      <PitchForm
        saved={null}
        submitLabel="Sahayı ekle"
        leaveText="Yazdığın bilgiler silinir."
        request={addPitch}
        onSaved={({ id }) => {
          const address = generatePath(paths.editPitch, { pitchId: String(id) })
          void navigate(`${address}?tab=hours`, { replace: true })
        }}
      />
    </div>
  )
}
