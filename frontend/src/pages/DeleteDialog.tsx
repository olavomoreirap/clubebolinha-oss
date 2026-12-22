import { ConfirmDialog } from '../components/ui/ConfirmDialog'
import { toast } from '../components/ui/Toast'
import { api } from '../lib/api'

export const plural = (n: number, one: string, many: string) => `${n} ${n === 1 ? one : many}`

/** Confirmação de exclusão definitiva (só admin): diz o que some antes de excluir. */
export function DeleteDialog({
  path,
  title,
  summary,
  done,
  onClose,
  onDeleted,
}: {
  path: string
  title: string
  summary: string
  done: string
  onClose: () => void
  onDeleted: () => void
}) {
  const remove = async () => {
    await api(path, { method: 'DELETE' })
    onDeleted()
    toast.success(done)
  }

  return (
    <ConfirmDialog
      title={title}
      text={`${summary} Não dá para desfazer.`}
      confirmLabel="Excluir"
      onConfirm={remove}
      onClose={onClose}
    />
  )
}
