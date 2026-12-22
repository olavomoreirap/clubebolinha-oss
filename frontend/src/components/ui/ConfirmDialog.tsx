import { useState } from 'react'
import { Alert, AlertDescription } from './Alert'
import { Button } from './Button'
import { Modal } from './Modal'

/** Janela de confirmação: um clique no botão da ação confirma; `onConfirm` que falha mantém a janela aberta com o erro. */
export function ConfirmDialog({
  title,
  text,
  confirmLabel,
  onConfirm,
  onClose,
}: {
  title: string
  text: string
  confirmLabel: string
  onConfirm: () => Promise<void>
  onClose: () => void
}) {
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  // Enquanto salva, nada fecha a janela: um erro não pode sumir sem ser visto.
  const close = () => {
    if (!saving) onClose()
  }
  const confirm = async () => {
    setSaving(true)
    setError(null)
    try {
      await onConfirm()
      onClose()
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Algo deu errado.')
      setSaving(false)
    }
  }

  return (
    <Modal title={title} onClose={close}>
      <p className="mb-4 text-sm text-fu-body">{text}</p>
      {error && (
        <Alert variant="destructive" className="mb-4">
          <AlertDescription>{error}</AlertDescription>
        </Alert>
      )}
      <div className="flex items-center justify-end gap-2">
        <Button variant="ghost" autoFocus disabled={saving} onClick={onClose}>
          Voltar
        </Button>
        <Button variant="danger" disabled={saving} onClick={() => void confirm()}>
          {confirmLabel}
        </Button>
      </div>
    </Modal>
  )
}
