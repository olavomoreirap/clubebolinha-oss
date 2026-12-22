import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Alert, AlertDescription } from '../components/ui/Alert'
import { Button } from '../components/ui/Button'
import { DataTable, type Column } from '../components/ui/DataTable'
import { Skeleton } from '../components/ui/Skeleton'
import { Tabs } from '../components/ui/Tabs'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { DeleteDialog, plural } from './DeleteDialog'
import { ArenaStatusBadge, type ArenaStatus } from './arenaShared'

interface Summary {
  id: number
  status: ArenaStatus
  creatorName: string
  createdAt: string
  players: number
  rounds: number
  matches: number
}

type Filter = 'abertas' | 'encerradas' | 'todas'

const matches = (s: Summary, f: Filter) => (f === 'todas' ? true : f === 'abertas' ? s.status === 'ABERTA' : s.status !== 'ABERTA')
const when = (iso: string) => new Date(iso).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })
const whenShort = (iso: string) =>
  new Date(iso).toLocaleString('pt-BR', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' })

export function ArenaListPage() {
  const navigate = useNavigate()
  const isAdmin = useAuth().user?.role === 'ADMIN'
  const [deleting, setDeleting] = useState<Summary | null>(null)
  const [rows, setRows] = useState<Summary[] | null>(null)
  const [filter, setFilter] = useState<Filter>('todas')
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    api<Summary[]>('/api/arena')
      .then(setRows)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : 'Não consegui carregar as noites.'))
  }, [])

  const visible = useMemo(() => (rows ?? []).filter((s) => matches(s, filter)), [rows, filter])
  const count = (f: Filter) => (rows ?? []).filter((s) => matches(s, f)).length

  const columns: Column<Summary>[] = [
    {
      key: 'noite',
      header: 'Noite',
      render: (s) => (
        <span className="block">
          <span className="text-fu-ink">#{s.id}</span>
          <span className="block whitespace-nowrap text-xs text-fu-muted sm:hidden">{whenShort(s.createdAt)}</span>
          <span className="mt-1 block sm:hidden">
            <ArenaStatusBadge status={s.status} />
          </span>
        </span>
      ),
    },
    { key: 'rounds', header: 'Rodadas', render: (s) => <span className="tabular-nums">{s.rounds}</span> },
    { key: 'players', header: 'Jogadores', hideOnMobile: true, render: (s) => <span className="tabular-nums">{s.players}</span> },
    { key: 'partidas', header: 'Partidas', hideOnMobile: true, render: (s) => <span className="tabular-nums">{s.matches}</span> },
    { key: 'status', header: 'Situação', hideOnMobile: true, render: (s) => <ArenaStatusBadge status={s.status} /> },
    { key: 'criador', header: 'Criada por', hideOnMobile: true, render: (s) => s.creatorName },
    { key: 'data', header: 'Quando', hideOnMobile: true, render: (s) => when(s.createdAt) },
    {
      key: 'abrir',
      header: '',
      align: 'right',
      render: (s) => (
        <span className="flex flex-col items-end sm:flex-row sm:justify-end sm:gap-1">
          <Button variant="ghost" onClick={() => navigate(`/arena/${s.id}`)}>
            Abrir
          </Button>
          {isAdmin && s.status !== 'ABERTA' && (
            <Button variant="ghost" aria-label={`Excluir a noite #${s.id}`} onClick={() => setDeleting(s)}>
              Excluir
            </Button>
          )}
        </span>
      ),
    },
  ]

  return (
    <div className="flex flex-col gap-4 p-4 sm:p-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <Tabs
          label="Filtrar noites"
          value={filter}
          onChange={setFilter}
          items={[
            { value: 'abertas', label: 'Abertas', count: count('abertas') },
            { value: 'encerradas', label: 'Encerradas', count: count('encerradas') },
            { value: 'todas', label: 'Todas', count: count('todas') },
          ]}
        />
        <Button variant="primary" onClick={() => navigate('/arena/nova')}>
          Nova noite
        </Button>
      </div>
      {error && (
        <Alert variant="destructive">
          <AlertDescription>{error}</AlertDescription>
        </Alert>
      )}
      {deleting && (
        <DeleteDialog
          path={`/api/arena/${deleting.id}`}
          title={`Excluir a noite #${deleting.id}?`}
          summary={`Somem ${plural(deleting.rounds, 'rodada', 'rodadas')} e ${plural(deleting.matches, 'partida', 'partidas')}, e elas deixam de contar no ranking.`}
          done={`Noite #${deleting.id} excluída`}
          onClose={() => setDeleting(null)}
          onDeleted={() => {
            setRows((all) => (all ?? []).filter((s) => s.id !== deleting.id))
            setDeleting(null)
          }}
        />
      )}
      {rows && (
        <DataTable
          tightOnMobile
          columns={columns}
          rows={visible}
          rowKey={(s) => s.id}
          empty={rows.length === 0 ? 'Nenhuma noite de Arena ainda. Crie a primeira.' : 'Nenhuma noite neste filtro.'}
        />
      )}
      {!rows && !error && (
        <div className="flex flex-col gap-2" aria-busy>
          <Skeleton className="h-12" />
          <Skeleton className="h-12" />
          <Skeleton className="h-12" />
        </div>
      )}
    </div>
  )
}
