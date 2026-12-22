import { useEffect, type ReactNode } from 'react'

/** Janela sobre a tela. Esc ou clique no fundo fecham. */
export function Modal({
  title,
  onClose,
  wide,
  children,
}: {
  title: string
  onClose: () => void
  wide?: boolean
  children: ReactNode
}) {
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])

  return (
    <div data-system="loopo" className="fixed inset-0 z-50 flex items-end justify-center p-4 sm:items-center">
      <button type="button" aria-label="Fechar" className="absolute inset-0 cursor-default bg-fu-scrim" onClick={onClose} />
      <div
        role="dialog"
        aria-modal="true"
        aria-label={title}
        className={`relative max-h-full w-full ${wide ? 'max-w-3xl' : 'max-w-md'} overflow-y-auto rounded-[20px] bg-fu-surface p-5 text-fu-body shadow-xl ring-1 ring-inset ring-fu-line`}
      >
        <h2 className="mb-4 text-lg font-normal text-fu-ink">{title}</h2>
        {children}
      </div>
    </div>
  )
}
