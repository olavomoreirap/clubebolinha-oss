import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react'
import { PlayerAvatar } from '../components/ui/Avatar'
import { Button } from '../components/ui/Button'
import { ConfirmDialog } from '../components/ui/ConfirmDialog'
import { DataTable, type Column } from '../components/ui/DataTable'
import { FilterPills } from '../components/ui/FilterPills'
import { Modal } from '../components/ui/Modal'
import { Alert } from '../components/ui/Alert'
import { Badge } from '../components/ui/Badge'
import { toast } from '../components/ui/Toast'
import { TextField } from '../components/ui/TextField'
import { api, generatePassword } from '../lib/api'
import { useAuth } from '../lib/auth'
import { useHealth } from '../lib/useHealth'

interface Account {
  id: number
  username: string
  role: 'PLAYER' | 'ADMIN'
  enabled: boolean
  mustChangePassword: boolean
  createdAt: string
  discordId: string | null
}

type Filter = 'todas' | 'ativas' | 'inativas'
type Dialog = { kind: 'create' } | { kind: 'reset'; account: Account } | { kind: 'disable'; account: Account } | { kind: 'discord'; account: Account } | null

export function AdminAccountsPage() {
  const { user } = useAuth()
  const health = useHealth()
  const [accounts, setAccounts] = useState<Account[]>([])
  const [filter, setFilter] = useState<Filter>('todas')
  const [dialog, setDialog] = useState<Dialog>(null)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(async () => {
    try {
      setAccounts(await api<Account[]>('/api/admin/users'))
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Não consegui carregar as contas.')
    }
  }, [])

  useEffect(() => {
    void load()
  }, [load])

  const visible = useMemo(
    () => accounts.filter((a) => (filter === 'todas' ? true : filter === 'ativas' ? a.enabled : !a.enabled)),
    [accounts, filter],
  )

  const patch = async (path: string, body: unknown) => {
    setError(null)
    try {
      await api(path, { method: 'PATCH', body })
      await load()
      return true
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Não foi possível salvar.')
      return false
    }
  }

  const columns: Column<Account>[] = [
    {
      key: 'user',
      header: 'Usuário',
      render: (a) => (
        <span className="flex items-center gap-2.5">
          <PlayerAvatar name={a.username} />
          <span>
            <span className="block text-fu-ink">{a.username}</span>
            {a.discordId && <span className="block text-xs tabular-nums text-fu-muted">Discord {a.discordId}</span>}
          </span>
        </span>
      ),
    },
    {
      key: 'role',
      header: 'Perfil',
      render: (a) => <Badge dot variant={a.role === 'ADMIN' ? 'accent' : 'neutral'}>{a.role === 'ADMIN' ? 'Admin' : 'Jogador'}</Badge>,
    },
    {
      key: 'status',
      header: 'Situação',
      render: (a) =>
        !a.enabled ? (
          <Badge dot variant="destructive">Desativada</Badge>
        ) : a.mustChangePassword ? (
          <Badge dot variant="warning">Troca de senha pendente</Badge>
        ) : (
          <Badge dot variant="success">Ativa</Badge>
        ),
    },
    {
      key: 'actions',
      header: 'Ações',
      align: 'right',
      render: (a) => {
        const self = a.username === user?.username
        return (
          <span className="inline-flex flex-wrap justify-end gap-1.5">
            <Button variant="ghost" className="h-8 px-2.5" onClick={() => setDialog({ kind: 'reset', account: a })}>
              Nova senha
            </Button>
            <Button variant="ghost" className="h-8 px-2.5" onClick={() => setDialog({ kind: 'discord', account: a })}>
              ID Discord
            </Button>
            <Button
              variant="ghost"
              className="h-8 px-2.5"
              disabled={self}
              onClick={() => void patch(`/api/admin/users/${a.id}/admin`, { admin: a.role !== 'ADMIN' })}
            >
              {a.role === 'ADMIN' ? 'Tirar admin' : 'Tornar admin'}
            </Button>
            {a.enabled ? (
              <Button
                variant="ghost"
                className="h-8 px-2.5"
                disabled={self}
                onClick={() => setDialog({ kind: 'disable', account: a })}
              >
                Desativar
              </Button>
            ) : (
              <Button
                variant="ghost"
                className="h-8 px-2.5"
                onClick={() =>
                  void patch(`/api/admin/users/${a.id}/enabled`, { enabled: true }).then(
                    (ok) => ok && toast.success('Conta ativada', { description: `"${a.username}" já pode entrar.` }),
                  )
                }
              >
                Ativar
              </Button>
            )}
          </span>
        )
      },
    },
  ]

  return (
    <section className="flex flex-col gap-4 p-4 sm:p-5">
      <p className="flex items-center gap-2 text-xs text-fu-muted">
        <span
          aria-hidden
          className={`size-1.5 rounded-full ${health === 'up' ? 'bg-fu-positive' : health === 'down' ? 'bg-fu-negative' : 'bg-fu-faint'}`}
        />
        {health === 'up' ? 'Servidor no ar' : health === 'down' ? 'Servidor sem resposta' : 'Verificando o servidor…'}
      </p>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <FilterPills
          label="Filtrar contas"
          value={filter}
          onChange={setFilter}
          options={[
            { value: 'todas', label: 'Todas', count: accounts.length },
            { value: 'ativas', label: 'Ativas', count: accounts.filter((a) => a.enabled).length },
            { value: 'inativas', label: 'Inativas', count: accounts.filter((a) => !a.enabled).length },
          ]}
        />
        <Button onClick={() => setDialog({ kind: 'create' })}>Nova conta</Button>
      </div>
      {error && <Alert variant="destructive">{error}</Alert>}
      <DataTable columns={columns} rows={visible} rowKey={(a) => a.id} empty="Nenhuma conta nesse filtro." />

      {dialog?.kind === 'create' && (
        <PasswordDialog
          title="Nova conta"
          askUsername
          submitLabel="Criar conta"
          onClose={() => setDialog(null)}
          onSubmit={async (username, password) => {
            await api('/api/admin/users', { body: { username, temporaryPassword: password } })
            toast.success('Conta criada', { description: `"${username}" já pode entrar com a senha provisória.` })
            await load()
          }}
        />
      )}
      {dialog?.kind === 'discord' && (
        <DiscordDialog
          account={dialog.account}
          onClose={() => setDialog(null)}
          onSubmit={async (discordId) => {
            await api(`/api/admin/users/${dialog.account.id}/discord`, { method: 'PATCH', body: { discordId } })
            toast.success(discordId ? 'ID do Discord salvo' : 'ID do Discord apagado', { description: `Conta "${dialog.account.username}".` })
            await load()
          }}
        />
      )}
      {dialog?.kind === 'disable' && (
        <ConfirmDialog
          title="Desativar conta"
          text={`Desativar "${dialog.account.username}"? Essa pessoa não entra mais até você reativar.`}
          confirmLabel="Desativar"
          onClose={() => setDialog(null)}
          onConfirm={async () => {
            await api(`/api/admin/users/${dialog.account.id}/enabled`, { method: 'PATCH', body: { enabled: false } })
            toast.success('Conta desativada', { description: `"${dialog.account.username}" não entra mais.` })
            await load()
          }}
        />
      )}
      {dialog?.kind === 'reset' && (
        <PasswordDialog
          title={`Nova senha para ${dialog.account.username}`}
          submitLabel="Redefinir senha"
          onClose={() => setDialog(null)}
          onSubmit={async (_username, password) => {
            await api(`/api/admin/users/${dialog.account.id}/reset-password`, { body: { temporaryPassword: password } })
            toast.success('Senha redefinida', { description: `"${dialog.account.username}" troca a senha no próximo login.` })
            await load()
          }}
        />
      )}
    </section>
  )
}

function DiscordDialog({
  account,
  onClose,
  onSubmit,
}: {
  account: Account
  onClose: () => void
  onSubmit: (discordId: string) => Promise<void>
}) {
  const [discordId, setDiscordId] = useState(account.discordId ?? '')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await onSubmit(discordId.trim())
      onClose()
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Não foi possível salvar.')
      setBusy(false)
    }
  }

  return (
    <Modal title={`Discord de ${account.username}`} onClose={onClose}>
      <form onSubmit={(e) => void submit(e)} className="flex flex-col gap-4">
        <TextField
          label="ID do Discord"
          value={discordId}
          onChange={(e) => setDiscordId(e.target.value)}
          inputMode="numeric"
          autoComplete="off"
          maxLength={20}
          hint="Só números, de 17 a 20 dígitos. Deixe vazio para apagar."
          autoFocus
        />
        {error && <Alert variant="destructive">{error}</Alert>}
        <div className="flex justify-end gap-2">
          <Button variant="ghost" onClick={onClose}>
            Cancelar
          </Button>
          <Button type="submit" disabled={busy || discordId.trim() === (account.discordId ?? '')}>
            {busy ? 'Salvando…' : 'Salvar'}
          </Button>
        </div>
      </form>
    </Modal>
  )
}

function PasswordDialog({
  title,
  askUsername = false,
  submitLabel,
  onClose,
  onSubmit,
}: {
  title: string
  askUsername?: boolean
  submitLabel: string
  onClose: () => void
  onSubmit: (username: string, password: string) => Promise<void>
}) {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState(() => generatePassword())
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await onSubmit(username.trim(), password)
      onClose()
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Não foi possível salvar.')
      setBusy(false)
    }
  }

  return (
    <Modal title={title} onClose={onClose}>
      <form onSubmit={(e) => void submit(e)} className="flex flex-col gap-4">
        {askUsername && (
          <TextField
            label="Usuário"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            autoCapitalize="none"
            autoComplete="off"
            hint="3 a 30 letras, números, ponto, hífen ou sublinhado."
            required
            autoFocus
          />
        )}
        <TextField
          label="Senha provisória"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          autoComplete="off"
          hint="A pessoa troca no primeiro acesso. Copie antes de fechar."
          required
          action={
            <button
              type="button"
              className="cursor-pointer text-xs text-fu-accent-text hover:underline"
              onClick={() => setPassword(generatePassword())}
            >
              Gerar outra
            </button>
          }
        />
        {error && <Alert variant="destructive">{error}</Alert>}
        <div className="flex justify-end gap-2">
          <Button variant="ghost" onClick={onClose}>
            Cancelar
          </Button>
          <Button type="submit" disabled={busy || password.length < 8 || (askUsername && username.trim().length < 3)}>
            {busy ? 'Salvando…' : submitLabel}
          </Button>
        </div>
      </form>
    </Modal>
  )
}
