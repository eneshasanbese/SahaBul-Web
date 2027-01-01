import { Image, Plus, Trash2 } from 'lucide-react'
import { useState } from 'react'
import { photoUrl, thumbnailUrl } from '../../api/pitches'
import { ConfirmDialog } from '../../components/ConfirmDialog'
import { Dialog } from '../../components/Dialog'
import { ActionRow, DangerRow, RowCard } from '../../components/RowCard'
import { Spinner } from '../../components/Spinner'
import { MAX_PHOTOS, type usePitchPhotos } from './usePitchPhotos'

interface Props {
  photoIds: number[]
  photos: ReturnType<typeof usePitchPhotos>
}

/** Sahanın fotoğrafları; ilki kapaktır (FR-15). */
export function PitchPhotos({ photoIds, photos }: Props) {
  const [dialog, setDialog] = useState<{ kind: 'photo' | 'delete'; photoId: number } | null>(null)
  const { running } = photos
  const close = () => setDialog(null)

  return (
    <section className="pitch-photos">
      <header>
        <h2 className="section-title">Fotoğraflar</h2>
        <span data-testid="photo-count">
          {photoIds.length}/{MAX_PHOTOS}
        </span>
      </header>
      <ul>
        {photoIds.map((photoId, index) => (
          <li key={photoId}>
            <button
              type="button"
              className="pitch-photo"
              disabled={running !== null}
              onClick={() => setDialog({ kind: 'photo', photoId })}
              aria-label={index === 0 ? 'Kapak fotoğrafı' : `Fotoğraf ${index + 1}`}
              data-testid={`photo-${index + 1}`}
            >
              <img src={thumbnailUrl(photoId)} alt="" />
              {index === 0 && <span>Kapak</span>}
            </button>
          </li>
        ))}
        {running === 'upload' ? (
          <li className="pitch-photo pitch-photo-uploading" data-testid="photo-uploading">
            <Spinner size={20} />
          </li>
        ) : (
          photoIds.length < MAX_PHOTOS && (
            <li>
              <label className="pitch-photo pitch-photo-add" data-testid="add-photo">
                <Plus size={20} aria-hidden />
                Ekle
                <input
                  type="file"
                  accept="image/*"
                  aria-label="Fotoğraf ekle"
                  disabled={running !== null}
                  onChange={({ currentTarget }) => {
                    const file = currentTarget.files?.[0]
                    // Aynı dosya yeniden seçilebilsin
                    currentTarget.value = ''
                    if (file) void photos.add(file)
                  }}
                  data-testid="field-photo"
                />
              </label>
            </li>
          )
        )}
      </ul>
      {dialog?.kind === 'photo' && (
        <Dialog title="Fotoğraf" onClose={close} testId="photo-dialog">
          <img src={photoUrl(dialog.photoId)} alt="" className="pitch-photo-large" />
          <RowCard>
            {dialog.photoId !== photoIds[0] && (
              <ActionRow
                icon={Image}
                label="Kapak fotoğrafı yap"
                testId="make-cover"
                onClick={() => {
                  close()
                  void photos.setCover(dialog.photoId)
                }}
              />
            )}
            <DangerRow
              icon={Trash2}
              label="Fotoğrafı sil"
              testId="delete-photo"
              onClick={() => setDialog({ ...dialog, kind: 'delete' })}
            />
          </RowCard>
        </Dialog>
      )}
      {dialog?.kind === 'delete' && (
        <ConfirmDialog
          title="Fotoğraf silinsin mi?"
          text=""
          confirmLabel="Sil"
          cancelLabel="Vazgeç"
          onConfirm={async () => {
            await photos.remove(dialog.photoId)
            close()
          }}
          onCancel={close}
        />
      )}
    </section>
  )
}
