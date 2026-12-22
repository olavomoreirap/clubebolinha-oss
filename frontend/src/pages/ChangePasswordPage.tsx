import { useState, type FormEvent } from 'react'
import { AuthCard } from '../components/layout/AuthCard'
import { Button } from '../components/ui/Button'
import { Alert } from '../components/ui/Alert'
import { PasswordField } from '../components/ui/PasswordField'
import { PASSWORD_RULES } from '../lib/password'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'

/** Tela obrigatória enquanto a senha for provisória. */
export function ChangePasswordPage() {
  const { user, refresh, logout } = useAuth()
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [confirm, setConfirm] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const allOk = PASSWORD_RULES.every((r) => r.test(next))
  const matches = confirm !== '' && confirm === next

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (!allOk) return setError('A nova senha ainda não cumpre todas as regras.')
    if (next !== confirm) return setError('A confirmação não bate com a nova senha.')
    setBusy(true)
    setError(null)
    try {
      await api('/api/auth/change-password', { body: { currentPassword: current, newPassword: next } })
      await refresh()
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Não foi possível trocar a senha.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthCard
      title="Crie sua senha"
      subtitle={`Olá, ${user?.username ?? ''}. A senha provisória só serve para o primeiro acesso.`}
    >
      <form onSubmit={(e) => void submit(e)} className="flex flex-col gap-4">
        <PasswordField
          label="Senha provisória"
          value={current}
          onChange={(e) => setCurrent(e.target.value)}
          autoComplete="current-password"
          required
          autoFocus
        />
        <PasswordField
          label="Nova senha"
          value={next}
          onChange={(e) => setNext(e.target.value)}
          autoComplete="new-password"
          showRules
          required
        />
        <div className="flex flex-col gap-1.5">
          <PasswordField
            label="Repita a nova senha"
            value={confirm}
            onChange={(e) => setConfirm(e.target.value)}
            autoComplete="new-password"
            required
          />
          {confirm !== '' && !matches && <p className="text-xs text-fu-negative-text">As senhas não batem.</p>}
        </div>
        {error && <Alert variant="destructive">{error}</Alert>}
        <Button type="submit" disabled={busy || !current || !allOk || !matches} className="w-full">
          {busy ? 'Salvando…' : 'Salvar nova senha'}
        </Button>
        <Button variant="ghost" onClick={logout} className="w-full">
          Sair
        </Button>
      </form>
    </AuthCard>
  )
}
