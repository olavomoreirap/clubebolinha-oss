import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Alert, AlertDescription } from '../components/ui/Alert'
import { AvatarGroup, PlayerAvatar } from '../components/ui/Avatar'
import { Button } from '../components/ui/Button'
import { DataTable, type Column } from '../components/ui/DataTable'
import { Skeleton } from '../components/ui/Skeleton'
import { Tabs } from '../components/ui/Tabs'
import { cx } from '../components/ingot/cx'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { DeleteDialog, plural } from './DeleteDialog'
import { SeriesStatusBadge, type SeriesStatus } from './seriesShared'

interface TeamMember {
  userId: number
  name: string
  profileIconId: number | null
}

interface Summary {
  id: number
  format: number
  status: SeriesStatus
  creatorName: string
  createdAt: string
  winsA: number
  winsB: number
  teamA: TeamMember[]
  teamB: TeamMember[]
}

type Filter = 'abertas' | 'encerradas' | 'todas'

const matches = (s: Summary, f: Filter) => (f === 'todas' ? true : f === 'abertas' ? s.status === 'ABERTA' : s.status !== 'ABERTA')
const when = (iso: string) => new Date(iso).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })
const whenShort = (iso: string) =>
  new Date(iso).toLocaleString('pt-BR', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' })

/** Os dois times lado a lado (A × B). O nome do jogador aparece ao passar o mouse e no foco do teclado. */
function Teams({ s }: { s: Summary }) {
  const group = (label: string, members: TeamMember[]) => (
    <span role="group" aria-label={`Time ${label}`} className="inline-flex items-center gap-1.5">
      <span aria-hidden className="w-3 text-xs text-fu-faint sm:hidden">
        {label}
      </span>
      <AvatarGroup size="sm" max={5}>
        {members.map((m) => (
          <span key={m.userId} tabIndex={0} aria-label={m.name} title={m.name} className="rounded-full outline-offset-2 focus-visible:outline-2 focus-visible:outline-fu-primary">
            <PlayerAvatar name={m.name} size="sm" iconId={m.profileIconId} />
          </span>
        ))}
      </AvatarGroup>
    </span>
  )
  return (
    <span className="inline-flex flex-col items-start gap-1 sm:flex-row sm:items-center sm:gap-2">
      {group('A', s.teamA)}
      <span aria-hidden className="text-xs text-fu-faint max-sm:hidden">
        ×
      </span>
      {group('B', s.teamB)}
    </span>
  )
}

export function SeriesListPage() {
  const navigate = useNavigate()
  const isAdmin = useAuth().user?.role === 'ADMIN'
  const [deleting, setDeleting] = useState<Summary | null>(null)
  const [rows, setRows] = useState<Summary[] | null>(null)
  const [filter, setFilter] = useState<Filter>('todas')
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    api<Summary[]>('/api/series')
      .then(setRows)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : 'Não consegui carregar as séries.'))
  }, [])

  const visible = useMemo(() => (rows ?? []).filter((s) => matches(s, filter)), [rows, filter])
  const count = (f: Filter) => (rows ?? []).filter((s) => matches(s, f)).length

  const columns: Column<Summary>[] = [
    {
      key: 'serie',
      header: 'Série',
      render: (s) => (
        <span className="block">
          <span className="text-fu-ink">
            #{s.id} · MD{s.format}
          </span>
          <span className="flex items-center gap-2 whitespace-nowrap text-xs text-fu-muted sm:hidden">
            {whenShort(s.createdAt)}
            <SeriesStatusBadge status={s.status} />
          </span>
          <span className="mt-1.5 block sm:hidden">
            <Teams s={s} />
          </span>
        </span>
      ),
    },
    {
      key: 'placar',
      header: 'Placar',
      render: (s) => (
        <span className="tabular-nums">
          <span className={cx(s.winsA >= s.winsB ? 'text-fu-ink' : 'text-fu-muted')}>{s.winsA}</span>
          <span className="px-1 text-fu-faint">–</span>
          <span className={cx(s.winsB >= s.winsA ? 'text-fu-ink' : 'text-fu-muted')}>{s.winsB}</span>
        </span>
      ),
    },
    { key: 'times', header: 'Times', hideOnMobile: true, render: (s) => <Teams s={s} /> },
    { key: 'status', header: 'Situação', hideOnMobile: true, render: (s) => <SeriesStatusBadge status={s.status} /> },
    { key: 'criador', header: 'Criada por', hideOnMobile: true, render: (s) => s.creatorName },
    { key: 'data', header: 'Quando', hideOnMobile: true, render: (s) => when(s.createdAt) },
    {
      key: 'abrir',
      header: '',
      align: 'right',
      render: (s) => (
        <span className="flex flex-col items-end sm:flex-row sm:justify-end sm:gap-1">
          <Button variant="ghost" onClick={() => navigate(`/series/${s.id}`)}>
            Abrir
          </Button>
          {isAdmin && s.status !== 'ABERTA' && (
            <Button variant="ghost" aria-label={`Excluir a série #${s.id}`} onClick={() => setDeleting(s)}>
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
          label="Filtrar séries"
          value={filter}
          onChange={setFilter}
          items={[
            { value: 'abertas', label: 'Abertas', count: count('abertas') },
            { value: 'encerradas', label: 'Encerradas', count: count('encerradas') },
            { value: 'todas', label: 'Todas', count: count('todas') },
          ]}
        />
        <Button variant="primary" onClick={() => navigate('/series/nova')}>
          Nova série
        </Button>
      </div>
      {error && (
        <Alert variant="destructive">
          <AlertDescription>{error}</AlertDescription>
        </Alert>
      )}
      {deleting && (
        <DeleteDialog
          path={`/api/series/${deleting.id}`}
          title={`Excluir a série #${deleting.id}?`}
          summary={
            deleting.winsA + deleting.winsB === 0
              ? 'A série não tem jogos.'
              : deleting.winsA + deleting.winsB === 1
                ? 'Some 1 jogo, e ele deixa de contar no ranking.'
                : `Somem ${plural(deleting.winsA + deleting.winsB, 'jogo', 'jogos')}, e eles deixam de contar no ranking.`
          }
          done={`Série #${deleting.id} excluída`}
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
          empty={rows.length === 0 ? 'Nenhuma série ainda. Crie a primeira.' : 'Nenhuma série neste filtro.'}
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
