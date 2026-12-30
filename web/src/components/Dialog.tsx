import { X } from 'lucide-react'
import { useId, useLayoutEffect, useRef, type ReactNode } from 'react'
import './dialog.css'

interface Props {
  title: string
  /** Çarpıya, karartılmış yere veya Esc'ye basınca çağrılır; pencereyi sayfa kaldırır. */
  onClose: () => void
  children: ReactNode
  testId?: string
}

/** Sayfanın üstünde açılan pencere. Açıkken arkadaki sayfa kullanılamaz, kapanınca odak eski yerine döner. */
export function Dialog({ title, onClose, children, testId = 'dialog' }: Props) {
  const dialog = useRef<HTMLDialogElement>(null)
  const pressedOutside = useRef(false)
  const titleId = useId()

  useLayoutEffect(() => {
    const element = dialog.current!
    element.showModal()
    return () => element.close()
  }, [])

  return (
    <dialog
      ref={dialog}
      className="dialog"
      aria-labelledby={titleId}
      data-testid={testId}
      onCancel={(event) => {
        event.preventDefault()
        onClose()
      }}
      // Tarayıcının kendisi kapattıysa
      onClose={() => {
        if (dialog.current?.open === false) onClose()
      }}
      // Yazı seçerken dışarıda bırakılan fare pencereyi kapatmaz; basış da dışarıda başlamalıdır
      onPointerDown={(event) => {
        pressedOutside.current = event.target === dialog.current
      }}
      onClick={(event) => {
        if (event.target === dialog.current && pressedOutside.current) onClose()
      }}
    >
      <div className="dialog-body">
        <header className="dialog-header">
          <h2 id={titleId}>{title}</h2>
          <button type="button" className="dialog-close" onClick={onClose} aria-label="Kapat">
            <X size={20} aria-hidden />
          </button>
        </header>
        {children}
      </div>
    </dialog>
  )
}
