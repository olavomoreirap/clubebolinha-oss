import { useCallback, useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { Alert, AlertDescription } from '../components/ui/Alert'
import { AvatarGroup, PlayerAvatar } from '../components/ui/Avatar'
import { Button } from '../components/ui/Button'
import { ConfirmDialog } from '../components/ui/ConfirmDialog'
import { BodeBlock, type Bode } from '../components/ui/BodeBlock'
import { Badge } from '../components/ui/Badge'
import { cx } from '../components/ingot/cx'
import { GameStrip } from '../components/ui/GameStrip'
import { Modal } from '../components/ui/Modal'
import { NumberTicker } from '../components/ui/NumberTicker'
import { Skeleton } from '../components/ui/Skeleton'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/Table'
import { toast } from '../components/ui/Toast'
import { api } from '../lib/api'
import { useHashTarget } from '../lib/useHashTarget'
import { ChampionIcon, ItemRow } from '../components/ui/BuildIcons'
import { ChampionRow } from '../components/ui/ChampionRow'
import { GameForm, type GameInput, type GamePlayer } from './GameForm'
import { SeriesStatusBadge, type SeriesStatus } from './seriesShared'

interface Member {
  userId: number
  name: string
  gameName: string | null
  tagLine: string | null
  profileIconId: number | null
}

interface Detail {
  id: number
  format: number
  winsNeeded: number
  status: SeriesStatus
  creatorName: string
  winsA: number
  winsB: number
  canCancel: boolean
  canFinish: boolean
  canSubstitute: boolean
  changes: Change[]
  teamA: Member[]
  teamB: Member[]
  canRecord: boolean
  canCorrect: boolean
  games: Game[]
  bode: Bode | null
}

interface Change {
  afterGame: number
  kind: 'ENTROU' | 'SAIU'
  userId: number
  name: string
  team: 'A' | 'B'
}

interface Game {
  number: number
  winner: 'A' | 'B'
  durationSeconds: number | null
  source: 'MANUAL' | 'PROGRAMINHA'
  createdByName: string | null
  ddragonVersion: string | null
  players: GamePlayer[]
}

type Dialog = { kind: 'new' } | { kind: 'swap' } | { kind: 'finish' } | { kind: 'cancel' } | { kind: 'edit'; game: Game } | { kind: 'delete'; game: Game } | null

const card = 'rounded-[20px] bg-fu-surface p-5 ring-1 ring-inset ring-fu-line'

export function SeriesDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [data, setData] = useState<Detail | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [dialog, setDialog] = useState<Dialog>(null)
  const [busy, setBusy] = useState(false)

  const load = useCallback(async () => {
    try {
      setData(await api<Detail>(`/api/series/${id}`))
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Não consegui carregar a série.')
    }
  }, [id])

  useEffect(() => {
    void load()
  }, [load])
  useHashTarget(data !== null)

  const saveGame = async (path: string, method: 'POST' | 'PUT', input: GameInput) => {
    setData(await api<Detail>(path, { method, body: input }))
    setDialog(null)
    toast.success(method === 'POST' ? 'Jogo salvo' : 'Jogo corrigido')
  }

  const removeGame = async (number: number) => {
    setBusy(true)
    setError(null)
    try {
      setData(await api<Detail>(`/api/series/${id}/games/${number}`, { method: 'DELETE' }))
      setDialog(null)
      toast.success('Jogo apagado')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Não consegui apagar o jogo.')
    } finally {
      setBusy(false)
    }
  }

  if (!data) {
    return error ? (
      <div className="p-4 sm:p-5">
        <Alert variant="destructive">
          <AlertDescription>{error}</AlertDescription>
        </Alert>
      </div>
    ) : (
      <DetailSkeleton />
    )
  }

  const results = data.games.map((g) => g.winner)

  return (
    <div className="flex flex-col gap-4 p-4 sm:p-5">
      <section className={card}>
        <div className="flex flex-wrap items-center justify-between gap-x-3 gap-y-1">
          <div className="flex items-center gap-2">
            <h2 className="text-base font-medium text-fu-ink">
              Série #{data.id} · MD{data.format}
            </h2>
            <SeriesStatusBadge status={data.status} />
          </div>
          <p className="text-xs text-fu-muted">
            Vence quem chegar a {data.winsNeeded} · criada por {data.creatorName}
          </p>
        </div>

        <div className="mt-4 grid grid-cols-2 items-center gap-3 sm:grid-cols-[1fr_auto_1fr]">
          <TeamBox label="Time A" members={data.teamA} last={data.games[data.games.length - 1]} />
          <div className="order-first col-span-2 text-center sm:order-none sm:col-span-1" role="img" aria-label={`Placar ${data.winsA} a ${data.winsB}`}>
            <div aria-hidden className="flex items-baseline justify-center gap-2 text-[40px] leading-none font-medium text-fu-ink tabular-nums">
              <NumberTicker value={data.winsA} />
              <span className="text-fu-faint">–</span>
              <NumberTicker value={data.winsB} />
            </div>
          </div>
          <TeamBox label="Time B" members={data.teamB} last={data.games[data.games.length - 1]} />
        </div>

        <GameStrip format={data.format} results={results} labels={['Time A', 'Time B']} thick className="mt-4" />

        {error && (
          <Alert variant="destructive" className="mt-4">
            <AlertDescription>{error}</AlertDescription>
          </Alert>
        )}

        <div className="mt-4 flex flex-wrap items-center gap-2">
          {data.canRecord && (
            <Button variant="primary" onClick={() => setDialog({ kind: 'new' })}>
              Lançar jogo
            </Button>
          )}
          {data.canSubstitute && (
            <Button variant="ghost" onClick={() => setDialog({ kind: 'swap' })}>
              Trocar jogador
            </Button>
          )}
          {data.canFinish && (
            <Button variant="ghost" onClick={() => setDialog({ kind: 'finish' })}>
              Encerrar agora
            </Button>
          )}
          {data.canCancel && (
            <Button variant="ghost" onClick={() => setDialog({ kind: 'cancel' })}>
              Cancelar série
            </Button>
          )}
          <Button variant="ghost" onClick={() => navigate('/series')}>
            Voltar
          </Button>
        </div>
        {data.status === 'ENCERRADA_ANTES' && (
          <p className="mt-2 text-xs text-fu-muted">Encerrada antes da hora. O placar fica como estava.</p>
        )}
      </section>

      <section className={cx(card, 'grid gap-5 md:grid-cols-2')} aria-label="Times">
        <TeamList title="Time A" members={data.teamA} />
        <TeamList title="Time B" members={data.teamB} />
      </section>

      {data.bode && <BodeBlock key={data.bode.id} bode={data.bode} onChange={load} className={card} />}

      <section className="flex flex-col gap-3">
        <h2 className="text-base font-normal text-fu-ink">Jogos</h2>
        {data.games.length === 0 && <p className={cx(card, 'text-sm text-fu-muted')}>Nenhum jogo ainda.</p>}
        <ChangeNotes changes={data.changes.filter((c) => c.afterGame === 0)} />
        {data.games.map((g) => (
          <div key={g.number} className="flex flex-col gap-3">
            <GameCard
              game={g}
              canCorrect={data.canCorrect}
              onEdit={() => setDialog({ kind: 'edit', game: g })}
              onDelete={() => setDialog({ kind: 'delete', game: g })}
            />
            <ChangeNotes changes={data.changes.filter((c) => c.afterGame === g.number)} />
          </div>
        ))}
        <ChangeNotes changes={data.changes.filter((c) => c.afterGame > data.games.length)} />
      </section>

      {(dialog?.kind === 'finish' || dialog?.kind === 'cancel') && (
        <ConfirmDialog
          title={dialog.kind === 'finish' ? 'Encerrar agora' : 'Cancelar série'}
          text={dialog.kind === 'finish' ? 'Encerrar a série agora? O placar fica como está.' : 'Cancelar a série? Não dá para reabrir.'}
          confirmLabel={dialog.kind === 'finish' ? 'Encerrar agora' : 'Cancelar série'}
          onClose={() => setDialog(null)}
          onConfirm={async () => {
            setData(await api<Detail>(`/api/series/${id}/${dialog.kind}`, { method: 'POST' }))
            toast.success(dialog.kind === 'finish' ? 'Série encerrada' : 'Série cancelada')
          }}
        />
      )}
      {dialog?.kind === 'new' && (
        <Modal title={`Lançar jogo ${data.games.length + 1}`} wide onClose={() => setDialog(null)}>
          <GameForm
            teamA={data.teamA}
            teamB={data.teamB}
            submitLabel="Lançar jogo"
            onCancel={() => setDialog(null)}
            onSubmit={(input) => saveGame(`/api/series/${id}/games`, 'POST', input)}
          />
        </Modal>
      )}
      {dialog?.kind === 'swap' && (
        <Modal title="Trocar jogador" onClose={() => setDialog(null)}>
          <SwapForm
            teams={[...data.teamA.map((m) => ({ ...m, team: 'A' })), ...data.teamB.map((m) => ({ ...m, team: 'B' }))]}
            onCancel={() => setDialog(null)}
            onSubmit={async (leavingId, enteringId) => {
              setData(await api<Detail>(`/api/series/${id}/substitute`, { method: 'POST', body: { leavingId, enteringId } }))
              setDialog(null)
              toast.success('Jogador trocado')
            }}
          />
        </Modal>
      )}
      {dialog?.kind === 'edit' && (
        <Modal title={`Corrigir jogo ${dialog.game.number}`} wide onClose={() => setDialog(null)}>
          <GameForm
            teamA={data.teamA}
            teamB={data.teamB}
            initial={dialog.game}
            submitLabel="Salvar correção"
            onCancel={() => setDialog(null)}
            onSubmit={(input) => saveGame(`/api/series/${id}/games/${dialog.game.number}`, 'PUT', input)}
          />
        </Modal>
      )}
      {dialog?.kind === 'delete' && (
        <Modal title={`Apagar jogo ${dialog.game.number}?`} onClose={() => setDialog(null)}>
          <p className="mb-4 text-sm text-fu-body">O placar é recalculado e a série pode voltar a ficar aberta.</p>
          {error && (
            <Alert variant="destructive" className="mb-3">
              <AlertDescription>{error}</AlertDescription>
            </Alert>
          )}
          <div className="flex justify-end gap-2">
            <Button variant="ghost" onClick={() => setDialog(null)}>
              Voltar
            </Button>
            <Button disabled={busy} onClick={() => void removeGame(dialog.game.number)}>
              Apagar jogo
            </Button>
          </div>
        </Modal>
      )}
    </div>
  )
}

function DetailSkeleton() {
  return (
    <div className="flex flex-col gap-4 p-4 sm:p-5" aria-busy aria-label="Carregando a série">
      <div className={card}>
        <Skeleton className="h-5 w-48" />
        <div className="mt-4 grid grid-cols-[1fr_auto_1fr] items-center gap-3">
          <Skeleton className="h-[104px]" />
          <Skeleton className="h-10 w-24" />
          <Skeleton className="h-[104px]" />
        </div>
        <Skeleton className="mt-4 h-2" />
        <div className="mt-4 flex gap-2">
          <Skeleton className="h-9 w-28" />
          <Skeleton className="h-9 w-32" />
        </div>
      </div>
      <Skeleton className="h-[240px]" />
      <Skeleton className="h-[200px]" />
    </div>
  )
}

function TeamBox({ label, members, last }: { label: string; members: Member[]; last: Game | undefined }) {
  // Com jogo lançado: os campeões do último jogo (iguais ao card "Agora"). Sem jogo: os avatares dos jogadores.
  const picks = last
    ? members.flatMap((m) => {
        const p = last.players.find((x) => x.userId === m.userId)
        return p ? [{ key: m.userId, championId: p.championId ?? null, champion: p.champion, player: m.name }] : []
      })
    : []
  return (
    <div className="min-w-0 rounded-2xl bg-fu-sunken p-3 ring-1 ring-inset ring-fu-line">
      <p className="mb-2 text-xs font-medium text-fu-ink">{label}</p>
      {picks.length > 0 ? (
        <ChampionRow items={picks} version={last?.ddragonVersion ?? null} />
      ) : (
        <AvatarGroup max={5} size="md">
          {members.map((m) => (
            <PlayerAvatar key={m.userId} name={m.name} size="md" iconId={m.profileIconId} />
          ))}
        </AvatarGroup>
      )}
    </div>
  )
}

function TeamList({ title, members }: { title: string; members: Member[] }) {
  return (
    <div className="min-w-0">
      <h3 className="mb-3 text-sm font-medium text-fu-ink">{title}</h3>
      <ul className="flex flex-col gap-2">
        {members.map((m) => (
          <li key={m.userId} className="flex items-center gap-2.5 text-sm">
            <PlayerAvatar name={m.name} size={28} iconId={m.profileIconId} />
            <span className="min-w-0 flex-1">
              <span className="block truncate text-fu-ink">{m.name}</span>
              {m.gameName && (
                <span className="block truncate text-xs text-fu-muted">
                  {m.gameName}#{m.tagLine}
                </span>
              )}
            </span>
          </li>
        ))}
      </ul>
    </div>
  )
}

function GameCard({
  game,
  canCorrect,
  onEdit,
  onDelete,
}: {
  game: Game
  canCorrect: boolean
  onEdit: () => void
  onDelete: () => void
}) {
  const minutes = game.durationSeconds ? ` · ${Math.round(game.durationSeconds / 60)} min` : ''
  return (
    <div id={`jogo-${game.number}`} className={cx(card, 'flex scroll-mt-20 flex-col gap-3')}>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="text-sm text-fu-ink">
          Jogo {game.number}
          <span className="text-fu-muted">
            {minutes} · {game.source === 'MANUAL' ? 'lançado à mão' : 'enviado pelo programinha'}
            {game.createdByName ? ` por ${game.createdByName}` : ''}
          </span>
        </p>
        {canCorrect && (
          <div className="flex gap-2">
            <Button variant="ghost" onClick={onEdit}>
              Corrigir
            </Button>
            <Button variant="ghost" onClick={onDelete}>
              Apagar
            </Button>
          </div>
        )}
      </div>
      <div className="grid gap-3 lg:grid-cols-2">
        {(['A', 'B'] as const).map((team) => (
          <TeamTable key={team} team={team} won={game.winner === team} game={game} />
        ))}
      </div>
    </div>
  )
}

function TeamTable({ team, won, game }: { team: 'A' | 'B'; won: boolean; game: Game }) {
  const players = game.players.filter((p) => p.team === team)
  return (
    <section aria-label={`Time ${team}, ${won ? 'vitória' : 'derrota'}`} className="min-w-0">
      <div className="mb-2 flex items-center justify-between">
        <h4 className="text-sm font-medium text-fu-ink">Time {team}</h4>
        <Badge dot variant={won ? 'success' : 'destructive'}>
          {won ? 'Vitória' : 'Derrota'}
        </Badge>
      </div>
      <Table className="ui-table-compact">
        <TableHeader>
          <TableRow>
            <TableHead>Jogador</TableHead>
            <TableHead className="max-md:hidden lg:max-xl:hidden">Itens</TableHead>
            <TableHead align="right">K/D/A</TableHead>
            <TableHead align="right" className="max-sm:hidden">
              CS · Nv
            </TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {players.map((p) => (
            <TableRow key={p.userId}>
              <TableCell>
                <span className="flex items-center gap-2">
                  <ChampionIcon championId={p.championId ?? null} name={p.champion} version={game.ddragonVersion} />
                  <span className="min-w-0">
                    <span className="block truncate text-fu-ink">{p.name}</span>
                    <span className="block truncate text-xs text-fu-muted">{p.champion}</span>
                  </span>
                </span>
              </TableCell>
              <TableCell className="max-md:hidden lg:max-xl:hidden">
                <ItemRow items={p.items ?? []} version={game.ddragonVersion} />
              </TableCell>
              <TableCell align="right" className="tabular-nums text-fu-ink">
                {p.kills}/{p.deaths}/{p.assists}
              </TableCell>
              <TableCell align="right" className="tabular-nums text-fu-muted max-sm:hidden">
                {p.cs ?? '–'} · {p.level ?? '–'}
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </section>
  )
}

function ChangeNotes({ changes }: { changes: Change[] }) {
  if (changes.length === 0) return null
  return (
    <ul className="flex flex-col gap-1 rounded-[14px] bg-fu-surface px-4 py-2.5 text-sm text-fu-body ring-1 ring-inset ring-fu-line">
      {changes.map((c) => (
        <li key={`${c.kind}-${c.userId}`}>
          <span className="text-fu-muted">Time {c.team}:</span> {c.name}{' '}
          <span className={c.kind === 'ENTROU' ? 'text-fu-positive-text' : 'text-fu-negative-text'}>
            {c.kind === 'ENTROU' ? 'entrou' : 'saiu'}
          </span>
        </li>
      ))}
    </ul>
  )
}

interface PlayerOption {
  userId: number
  name: string
  gameName: string
  tagLine: string
}

function SwapForm({
  teams,
  onCancel,
  onSubmit,
}: {
  teams: (Member & { team: string })[]
  onCancel: () => void
  onSubmit: (leavingId: number, enteringId: number) => Promise<void>
}) {
  const [players, setPlayers] = useState<PlayerOption[]>([])
  const [leaving, setLeaving] = useState('')
  const [entering, setEntering] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    api<PlayerOption[]>('/api/players')
      .then(setPlayers)
      .catch(() => setError('Não consegui carregar os jogadores.'))
  }, [])

  const inSeries = new Set(teams.map((m) => m.userId))
  const candidates = players.filter((p) => !inSeries.has(p.userId))
  const cls =
    'h-10 w-full rounded-[12px] bg-fu-surface px-3 text-sm text-fu-ink ring-1 ring-inset ring-fu-line focus:outline-none focus:ring-2 focus:ring-fu-accent'

  const submit = async () => {
    setBusy(true)
    setError(null)
    try {
      await onSubmit(Number(leaving), Number(entering))
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Não consegui trocar.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="flex flex-col gap-3">
      <label className="flex flex-col gap-1 text-sm text-fu-body">
        Quem sai
        <select className={cls} value={leaving} onChange={(e) => setLeaving(e.target.value)} aria-label="Quem sai">
          <option value="">Escolha…</option>
          {teams.map((m) => (
            <option key={m.userId} value={m.userId}>
              {m.name} (time {m.team})
            </option>
          ))}
        </select>
      </label>
      <label className="flex flex-col gap-1 text-sm text-fu-body">
        Quem entra
        <select className={cls} value={entering} onChange={(e) => setEntering(e.target.value)} aria-label="Quem entra">
          <option value="">Escolha…</option>
          {candidates.map((p) => (
            <option key={p.userId} value={p.userId}>
              {p.name} ({p.gameName}#{p.tagLine})
            </option>
          ))}
        </select>
      </label>
      <p className="text-xs text-fu-muted">Quem entra assume o time de quem sai. Os jogos já feitos continuam como foram.</p>
      {error && (
        <p role="alert" className="text-sm text-fu-negative">
          {error}
        </p>
      )}
      <div className="flex justify-end gap-2">
        <Button variant="ghost" onClick={onCancel}>
          Voltar
        </Button>
        <Button disabled={busy || !leaving || !entering} onClick={() => void submit()}>
          Trocar
        </Button>
      </div>
    </div>
  )
}
