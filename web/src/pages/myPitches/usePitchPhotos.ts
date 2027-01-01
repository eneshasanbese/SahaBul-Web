import { useEffect, useRef, useState } from 'react'
import { hasCode, type AppError } from '../../api/errors'
import { addPhoto, deletePhoto, makeCover, type MyPitch } from '../../api/myPitches'
import type { useLiveLoad } from '../../api/useLiveLoad'
import { useStrip } from '../../components/StripProvider'
import { toJpeg } from './photoFile'

export const MAX_PHOTOS = 5

const UNREADABLE = 'Bu fotoğraf açılamadı. Başka bir fotoğraf seç.'

/** Sahanın fotoğraf işlemleri. Aynı anda yalnız biri yapılır; sekme değişse de sürer. */
export function usePitchPhotos(pitchId: number, page: ReturnType<typeof useLiveLoad<MyPitch>>) {
  const [running, setRunning] = useState<'upload' | 'change' | null>(null)
  const { showInfo, showError } = useStrip()
  const open = useRef(false)
  useEffect(() => {
    open.current = true
    return () => {
      open.current = false
    }
  }, [])

  const show = (photoIds: number[]) => page.setData((pitch) => ({ ...pitch, photoIds }))

  /** Sayfa kapandıysa veya sahibin askıya alındığı anlaşıldıysa şerit çıkmaz. */
  const isHandled = (error: unknown) => {
    if (!open.current) return true
    if (!hasCode(error, 'OWNER_SUSPENDED')) return false
    page.setError(error)
    return true
  }

  const upload = async (jpeg: Blob) => {
    setRunning('upload')
    try {
      show(await addPhoto(pitchId, jpeg))
    } catch (error) {
      if (isHandled(error)) return
      // Cevabı gelmeyen fotoğraf yüklenmiş, başka cihazdan da fotoğraf eklenmiş olabilir
      page.refresh()
      if (hasCode(error, 'INVALID_PHOTO')) showInfo(UNREADABLE)
      else if (hasCode(error, 'PHOTO_LIMIT_REACHED')) showInfo(`Bir sahaya en çok ${MAX_PHOTOS} fotoğraf eklenir.`)
      else showError(error as AppError, () => void upload(jpeg), 'Fotoğraf yüklenemedi.')
    } finally {
      setRunning(null)
    }
  }

  const add = async (file: File) => {
    setRunning('upload')
    let jpeg: Blob
    try {
      jpeg = await toJpeg(file)
    } catch {
      setRunning(null)
      if (open.current) showInfo(UNREADABLE)
      return
    }
    await upload(jpeg)
  }

  /** Sıra hemen değişir; işlem yapılamazsa eski sıra geri gelir. */
  const setCover = async (photoId: number) => {
    const old = page.dataNow()?.photoIds ?? []
    setRunning('change')
    show([photoId, ...old.filter((id) => id !== photoId)])
    try {
      show(await makeCover(pitchId, photoId))
    } catch (error) {
      if (isHandled(error)) return
      show(old)
      page.refresh()
      showError(error as AppError, () => void setCover(photoId))
    } finally {
      setRunning(null)
    }
  }

  /** Hatayı onay penceresi gösterir. Başka cihazdan silinmiş fotoğraf silinmiş sayılır. */
  const remove = async (photoId: number) => {
    try {
      show(await deletePhoto(pitchId, photoId))
    } catch (error) {
      if (isHandled(error)) return
      if (!hasCode(error, 'NOT_FOUND')) throw error
      page.refresh()
    }
  }

  return { running, add, setCover, remove }
}
