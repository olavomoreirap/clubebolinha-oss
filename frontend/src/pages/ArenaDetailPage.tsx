import { useCallback, useEffect, useState } from 'react'
import { useLocation, useNavigate, useParams } from 'react-router-dom'
import { Alert, AlertDescription } from '../components/ui/Alert'
import { AvatarGroup, PlayerAvatar } from '../components/ui/Avatar'
import { Badge } from '../components/ui/Badge'
import { Button } from '../components/ui/Button'
import { ConfirmDialog } from '../components/ui/ConfirmDialog'
import { BodeBlock, type Bode } from '../components/ui/BodeBlock'
import { ChampionRow } from '../components/ui/ChampionRow'
import { Modal } from '../components/ui/Modal'
import { RevealTeams, type RevealTeam } from '../components/ui/RevealTeams'
import { Skeleton } from '../components/ui/Skeleton'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/Table'
import { ChampionIcon, ItemRow } from '../components/ui/BuildIcons'
import { toast } from '../components/ui/Toast'
import { api } from '../lib/api'
import { useHashTarget } from '../lib/useHashTarget'
import { cx } from '../components/ingot/cx'
import { ArenaStatusBadge, AugmentIcon, type ArenaStatus, type AugmentView } from './arenaShared'

interface Member {
  userId: number
  name: string
  gameName: string | null
  tagLine: string | null
  profileIconId: number | null
}

interface Change {
  kind: 'ENTROU' | 'SAIU'
  userId: number
  name: string
  team: number
  at: string
}

interface MatchPlayer {
  userId: number
  name: string
  team: number
  placement: number | null
  champion: string
  championId: string
  kills: number
  deaths: number
  assists: number
  damage: number | null
  healing: number | null
  items: (number | null)[]
  augments: (AugmentView | null)[]
}

interface Match {
  matchId: string
  startedAt: string
  durationSeconds: number | null
  ddragonVersion: string | null
  players: MatchPlayer[]
  bode: Bode | null
}

interface Round {
  number: number
  drawnAt: string
  status: 'AGUARDANDO' | 'JOGADA' | 'PULADA'
  teams: { number: number; members: Member[] }[]
  changes: Change[]
  match: Match | null
}

interface Detail {
  id: number
  status: ArenaStatus
  creatorName: string
  createdAt: string
  closedAt: string | null
  closesAt: string
  lastFetchedAt: string | null
  lastFetchNote: string | null
  canCancel: boolean
  canClose: boolean
  canSubstitute: boolean
  canFetch: boolean
  canDraw: boolean
  canSkip: boolean
  canEditList: boolean
  drawBlock: string | null
  roster: Member[]
  rounds: Round[]
  otherMatches: Match[]
}

type Action = 'fetch' | 'close' | 'cancel' | 'rounds' | 'rounds/skip'
type Dialog = 'swap' | 'skip' | 'close' | 'cancel' | null

const fmtTime = (iso: string) => new Date(iso).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })
const fmtNum = (n: number | null) => (n == null ? '—' : n.toLocaleString('pt-BR'))

const card = 'flex flex-col gap-3 rounded-[20px] bg-fu-surface p-5 ring-1 ring-inset ring-fu-line'

const ROUND_STATUS = {
  AGUARDANDO: { variant: 'warning', label: 'Aguardando partida' },
  JOGADA: { variant: 'success', label: 'Jogada' },
  PULADA: { variant: 'neutral', label: 'Pulada' },
} as const

function DetailSkeleton() {
  return (
    <div className="flex flex-col gap-4 p-4 sm:p-5" aria-busy>
      <Skeleton className="h-40 rounded-[20px]" />
      <Skeleton className="h-32 rounded-[20px]" />
      <Skeleton className="h-56 rounded-[20px]" />
    </div>
  )
}

export function ArenaDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [data, setData] = useState<Detail | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [dialog, setDialog] = useState<Dialog>(null)
  const [busy, setBusy] = useState(false)
  // Quem acabou de criar a noite chega com `justCreated`: a rodada 1 já veio sorteada e é revelada aqui.
  const location = useLocation()
  const justCreated = (location.state as { justCreated?: boolean } | null)?.justCreated === true
  const [revealing, setRevealing] = useState<number | null>(justCreated ? 1 : null)

  // O aviso vale uma vez: sem isto, recarregar ou voltar repetiria a animação.
  useEffect(() => {
    if (justCreated) navigate(location.pathname, { replace: true, state: null })
  }, [justCreated, location.pathname, navigate])

  const load = useCallback(async () => {
    try {
      setData(await api<Detail>(`/api/arena/${id}`))
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Não consegui carregar a noite.')
    }
  }, [id])

  useEffect(() => {
    void load()
  }, [load])
  useHashTarget(data !== null)

  const act = async (action: Action) => {
    setBusy(true)
    setError(null)
    try {
      const next = await api<Detail>(`/api/arena/${id}/${action}`, { method: 'POST' })
      setData(next)
      setDialog(null)
      if (action === 'fetch') toast.success('Partidas buscadas', { description: 'Veja as rodadas abaixo.' })
      if (action === 'rounds/skip') toast.success('Rodada pulada', { description: 'O próximo sorteio já está liberado.' })
      if (action === 'rounds') setRevealing(Math.max(0, ...next.rounds.map((r) => r.number)))
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Algo deu errado.')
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

  const open = data.status === 'ABERTA'
  const last = data.rounds[data.rounds.length - 1]

  return (
    <div className="flex flex-col gap-4 p-4 sm:p-5">
      <section className={card}>
        <div className="flex flex-wrap items-center gap-2">
          <h2 className="text-base font-normal text-fu-ink">Noite de Arena #{data.id}</h2>
          <ArenaStatusBadge status={data.status} />
        </div>
        <p className="text-xs text-fu-muted">
          Criada por {data.creatorName} em {fmtTime(data.createdAt)}
          {open ? ` · fecha sozinha às ${fmtTime(data.closesAt)}` : data.closedAt ? ` · fechada em ${fmtTime(data.closedAt)}` : ''}
          {data.lastFetchedAt ? ` · última busca na Riot ${fmtTime(data.lastFetchedAt)}${data.lastFetchNote ? ` (${data.lastFetchNote})` : ''}` : ''}
        </p>
        {error && (
          <Alert variant="destructive">
            <AlertDescription>{error}</AlertDescription>
          </Alert>
        )}
        {open && data.drawBlock && (
          <Alert variant="warning">
            <AlertDescription>Para sortear a próxima rodada: {data.drawBlock}</AlertDescription>
          </Alert>
        )}
        <div className="flex flex-wrap gap-2">
          {data.canFetch && (
            <Button variant={data.canDraw ? 'ghost' : 'primary'} disabled={busy} onClick={() => void act('fetch')}>
              {busy ? 'Buscando…' : 'Buscar partidas'}
            </Button>
          )}
          {data.canDraw && (
            <Button variant="primary" disabled={busy} onClick={() => void act('rounds')}>
              Sortear próxima rodada
            </Button>
          )}
          {data.canSkip && (
            <Button variant="ghost" disabled={busy} onClick={() => setDialog('skip')}>
              Pular rodada
            </Button>
          )}
          {data.canSubstitute && (
            <Button variant="ghost" onClick={() => setDialog('swap')}>
              Trocar jogador
            </Button>
          )}
          {data.canClose && (
            <Button variant="ghost" disabled={busy} onClick={() => setDialog('close')}>
              Fechar noite
            </Button>
          )}
          {data.canCancel && (
            <Button variant="ghost" disabled={busy} onClick={() => setDialog('cancel')}>
              Cancelar noite
            </Button>
          )}
          <Button variant="ghost" onClick={() => navigate('/arena')}>
            Voltar
          </Button>
        </div>
        {(data.canClose || data.canCancel) && (
          <p className="text-xs text-fu-muted">Jogaram? Feche a noite. Criou errado ou ninguém jogou? Cancele.</p>
        )}
        {(data.canSkip || data.canSubstitute) && (
          <ul className="flex flex-col gap-0.5 text-xs text-fu-muted">
            {data.canSkip && <li>Pular rodada: a partida não aconteceu; a rodada fica como pulada e libera o próximo sorteio.</li>}
            {data.canSubstitute && <li>Trocar jogador: vale só para a rodada atual; quem entra assume o time de quem sai.</li>}
          </ul>
        )}
      </section>

      <RosterCard data={data} onChange={setData} id={id} />

      <section className="flex flex-col gap-3">
        <h2 className="text-base font-normal text-fu-ink">Rodadas</h2>
        {data.rounds.length === 0 && <p className="text-sm text-fu-muted">Nenhuma rodada sorteada ainda.</p>}
        {[...data.rounds].reverse().map((r) => (
          <RoundCard key={r.number} round={r} onChange={load} reveal={revealing === r.number} onRevealed={() => setRevealing(null)} />
        ))}
      </section>

      {data.otherMatches.length > 0 && (
        <section className="flex flex-col gap-3 rounded-[20px] bg-fu-sunken/60 p-4 ring-1 ring-inset ring-fu-line">
          <div>
            <h2 className="text-base font-normal text-fu-body">Outras partidas da noite</h2>
            <p className="text-xs text-fu-muted">Partidas de Arena do grupo que não encaixaram em nenhuma rodada (uma partida por rodada).</p>
          </div>
          {data.otherMatches.map((m, i) => (
            <MatchTable key={m.matchId} match={m} title={`Partida ${i + 1}`} onChange={load} muted />
          ))}
        </section>
      )}

      {(dialog === 'close' || dialog === 'cancel') && (
        <ConfirmDialog
          title={dialog === 'close' ? 'Fechar noite' : 'Cancelar noite'}
          text={dialog === 'close'
              ? 'Busca as últimas partidas e encerra a noite. Não dá para reabrir.'
              : 'Encerra sem buscar mais partidas. As que já entraram continuam valendo no ranking. Não dá para reabrir.'}
          confirmLabel={dialog === 'close' ? 'Fechar noite' : 'Cancelar noite'}
          onClose={() => setDialog(null)}
          onConfirm={async () => {
            setData(await api<Detail>(`/api/arena/${id}/${dialog}`, { method: 'POST' }))
            toast.success(dialog === 'close' ? 'Noite fechada' : 'Noite cancelada')
          }}
        />
      )}
      {dialog === 'swap' && (
        <Modal title="Trocar jogador" onClose={() => setDialog(null)}>
          <SwapForm
            current={(last?.teams ?? []).flatMap((t) => t.members.map((m) => ({ ...m, trio: t.number })))}
            everIn={new Set([...(last?.teams ?? []).flatMap((t) => t.members.map((m) => m.userId)), ...(last?.changes ?? []).map((c) => c.userId)])}
            onCancel={() => setDialog(null)}
            onSubmit={async (leavingId, enteringId) => {
              setData(await api<Detail>(`/api/arena/${id}/substitute`, { method: 'POST', body: { leavingId, enteringId } }))
              setDialog(null)
              toast.success('Jogador trocado', { description: 'A rodada atual já está com o novo time.' })
            }}
          />
        </Modal>
      )}
      {dialog === 'skip' && (
        <Modal title="Pular a rodada?" onClose={() => setDialog(null)}>
          <p className="mb-4 text-sm text-fu-body">
            A partida dessa rodada não aconteceu. A rodada fica como pulada e libera o sorteio da próxima.
          </p>
          <div className="flex justify-end gap-2">
            <Button variant="ghost" onClick={() => setDialog(null)}>
              Voltar
            </Button>
            <Button variant="primary" disabled={busy} onClick={() => void act('rounds/skip')}>
              {busy ? 'Aguarde…' : 'Pular rodada'}
            </Button>
          </div>
        </Modal>
      )}
    </div>
  )
}

function MatchTable({ match, title, muted, onChange }: { match: Match; title: string; muted?: boolean; onChange: () => Promise<void> }) {
  const mins = match.durationSeconds ? Math.round(match.durationSeconds / 60) : null
  const items = (p: MatchPlayer) => p.items.map((it) => (it ? { id: it, count: 1 } : null))
  const augments = (p: MatchPlayer) => (
    <span className="inline-flex items-center gap-1" aria-label="Aumentos">
      {p.augments.map((a, i) => (
        <AugmentIcon key={i} augment={a} />
      ))}
    </span>
  )
  return (
    <article id={`partida-${match.matchId}`} className="flex scroll-mt-20 flex-col gap-2 rounded-xl">
      <header className="flex flex-wrap items-center justify-between gap-2 text-sm">
        <h3 className={cx('font-normal', muted ? 'text-fu-body' : 'text-fu-ink')}>{title}</h3>
        <span className="text-xs text-fu-muted">
          {fmtTime(match.startedAt)}
          {mins ? ` · ${mins} min` : ''}
        </span>
      </header>
      <Table className="ui-table-compact">
        <TableHeader>
          <TableRow>
            <TableHead>#</TableHead>
            <TableHead>Jogador</TableHead>
            <TableHead className="max-md:hidden">Build</TableHead>
            <TableHead className="max-lg:hidden">Aumentos</TableHead>
            <TableHead align="right" className="max-sm:hidden">
              K/D/A
            </TableHead>
            <TableHead align="right" className="max-xl:hidden">
              Dano
            </TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {match.players.map((p) => (
            <TableRow key={p.userId}>
              <TableCell className="tabular-nums text-fu-ink" aria-label={`Colocação ${p.placement ?? 'desconhecida'}`}>
                {p.placement != null ? `${p.placement}º` : '—'}
              </TableCell>
              <TableCell>
                <span className="flex items-center gap-2">
                  <ChampionIcon championId={p.championId} name={p.champion} version={match.ddragonVersion} />
                  <span className="min-w-0">
                    <span className="block truncate text-fu-ink">{p.name}</span>
                    <span className="block truncate text-xs text-fu-muted">
                      {p.champion}
                      {p.team > 0 ? ` · time ${p.team}` : ''}
                      <span className="tabular-nums text-fu-ink sm:hidden">
                        {' '}
                        · {p.kills}/{p.deaths}/{p.assists}
                      </span>
                    </span>
                    <span className="mt-1 flex flex-wrap items-center gap-x-3 gap-y-1 md:hidden">
                      <ItemRow items={items(p)} version={match.ddragonVersion} />
                      {augments(p)}
                    </span>
                  </span>
                </span>
              </TableCell>
              <TableCell className="max-md:hidden">
                <ItemRow items={items(p)} version={match.ddragonVersion} />
              </TableCell>
              <TableCell className="max-lg:hidden">{augments(p)}</TableCell>
              <TableCell align="right" className="tabular-nums text-fu-ink max-sm:hidden">
                {p.kills}/{p.deaths}/{p.assists}
              </TableCell>
              <TableCell align="right" className="tabular-nums text-fu-muted max-xl:hidden">
                {fmtNum(p.damage)}
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
      {match.bode && <BodeBlock key={match.bode.id} bode={match.bode} onChange={onChange} compact className="border-t border-fu-line pt-3" />}
    </article>
  )
}

function SwapForm({
  current,
  everIn,
  onCancel,
  onSubmit,
}: {
  current: (Member & { trio: number })[]
  everIn: Set<number>
  onCancel: () => void
  onSubmit: (leavingId: number, enteringId: number) => Promise<void>
}) {
  const [players, setPlayers] = useState<Member[]>([])
  const [leaving, setLeaving] = useState('')
  const [entering, setEntering] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    api<Member[]>('/api/players')
      .then(setPlayers)
      .catch(() => setError('Não consegui carregar os jogadores.'))
  }, [])

  const candidates = players.filter((p) => !everIn.has(p.userId))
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
          {current.map((m) => (
            <option key={m.userId} value={m.userId}>
              {m.name} (time {m.trio})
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
      <p className="text-xs text-fu-muted">
        Vale só para a rodada atual: quem entra assume o time de quem sai. Quem já esteve nessa rodada não entra de novo.
      </p>
      {error && (
        <Alert variant="destructive">
          <AlertDescription>{error}</AlertDescription>
        </Alert>
      )}
      <div className="flex justify-end gap-2">
        <Button variant="ghost" onClick={onCancel}>
          Voltar
        </Button>
        <Button variant="primary" disabled={busy || !leaving || !entering} onClick={() => void submit()}>
          Trocar
        </Button>
      </div>
    </div>
  )
}

function RoundCard({ round, reveal, onRevealed, onChange }: { round: Round; reveal: boolean; onRevealed: () => void; onChange: () => Promise<void> }) {
  const st = ROUND_STATUS[round.status]
  const revealTeams: RevealTeam[] = round.teams.map((t) => ({
    key: String(t.number),
    title: `Time ${t.number}`,
    members: t.members.map((m) => ({ key: m.userId, name: m.name, iconId: m.profileIconId })),
  }))
  return (
    <article className={card}>
      <header className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <h3 className="text-base font-normal text-fu-ink">Rodada {round.number}</h3>
          <Badge dot variant={st.variant}>
            {st.label}
          </Badge>
        </div>
        <span className="text-xs text-fu-muted">sorteada {fmtTime(round.drawnAt)}</span>
      </header>
      {reveal ? (
        <RevealTeams teams={revealTeams} onDone={onRevealed} className="sm:grid-cols-2 xl:grid-cols-4" />
      ) : (
        <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
          {round.teams.map((t) => {
            const played = round.match?.players.filter((p) => p.team === t.number) ?? []
            return (
              <section key={t.number} aria-label={`Time ${t.number}`} className="flex flex-col gap-2 rounded-xl p-3 ring-1 ring-inset ring-fu-line">
                <div className="flex items-center justify-between gap-2">
                  <h4 className="text-xs uppercase tracking-wide text-fu-muted">
                    Time {t.number} · {t.members.length}
                  </h4>
                  {played.length > 0 ? (
                    <ChampionRow
                      version={round.match?.ddragonVersion ?? null}
                      items={played.map((p) => ({ key: p.userId, championId: p.championId, champion: p.champion, player: p.name }))}
                    />
                  ) : (
                    <AvatarGroup size="sm" max={3}>
                      {t.members.map((m) => (
                        <PlayerAvatar key={m.userId} name={m.name} size="sm" iconId={m.profileIconId} />
                      ))}
                    </AvatarGroup>
                  )}
                </div>
                <ul className="flex flex-col gap-1.5">
                  {t.members.map((m) => (
                    <li key={m.userId} className="flex items-center gap-2 text-sm">
                      <PlayerAvatar name={m.name} size={22} iconId={m.profileIconId} />
                      <span className="min-w-0 flex-1 truncate text-fu-ink">{m.name}</span>
                    </li>
                  ))}
                </ul>
              </section>
            )
          })}
        </div>
      )}
      {round.changes.length > 0 && (
        <ul className="flex flex-col gap-1 text-xs text-fu-muted">
          {round.changes.map((c, i) => (
            <li key={i}>
              {c.kind === 'ENTROU' ? '↪' : '↩'} {c.name} {c.kind === 'ENTROU' ? 'entrou no' : 'saiu do'} time {c.team} · {fmtTime(c.at)}
            </li>
          ))}
        </ul>
      )}
      {round.match && <MatchTable match={round.match} title={`Partida da rodada ${round.number}`} onChange={onChange} />}
      {round.status === 'AGUARDANDO' && !round.match && !reveal && (
        <p className="text-xs text-fu-muted">Quando a partida acabar, use “Buscar partidas” para importar o resultado.</p>
      )}
    </article>
  )
}

function RosterCard({ data, id, onChange }: { data: Detail; id: string | undefined; onChange: (d: Detail) => void }) {
  const [players, setPlayers] = useState<Member[]>([])
  const [adding, setAdding] = useState('')
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (!data.canEditList) return
    api<Member[]>('/api/players')
      .then(setPlayers)
      .catch(() => setError('Não consegui carregar os jogadores.'))
  }, [data.canEditList])

  const call = async (path: string, method: 'POST' | 'DELETE', body?: { userId: number }) => {
    setError(null)
    try {
      onChange(await api<Detail>(`/api/arena/${id}/${path}`, body ? { method, body } : { method }))
      setAdding('')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Não consegui mudar a lista.')
    }
  }

  const inList = new Set(data.roster.map((m) => m.userId))
  const options = players.filter((p) => !inList.has(p.userId))
  return (
    <section className={card}>
      <div className="flex items-center justify-between gap-2">
        <h2 className="text-base font-normal text-fu-ink">Lista da noite</h2>
        <Badge variant="neutral" className="tabular-nums">
          {data.roster.length} de 4 a 16
        </Badge>
      </div>
      {data.canEditList && <p className="text-xs text-fu-muted">Quem entra ou sai da lista vale a partir do próximo sorteio.</p>}
      <ul className="flex flex-wrap gap-2">
        {data.roster.map((m) => (
          <li key={m.userId} className="flex items-center gap-2 rounded-full py-1 pl-1 pr-3 text-sm ring-1 ring-inset ring-fu-line">
            <PlayerAvatar name={m.name} size={24} iconId={m.profileIconId} />
            <span className="text-fu-ink">{m.name}</span>
            {data.canEditList && (
              <button
                type="button"
                aria-label={`Tirar ${m.name} da lista`}
                onClick={() => void call(`players/${m.userId}`, 'DELETE')}
                className="cursor-pointer text-fu-faint transition-colors duration-150 hover:text-fu-negative"
              >
                ×
              </button>
            )}
          </li>
        ))}
      </ul>
      {data.canEditList && (
        <div className="flex flex-wrap gap-2">
          <select
            aria-label="Adicionar à lista"
            value={adding}
            onChange={(e) => setAdding(e.target.value)}
            className="h-10 min-w-48 rounded-[12px] bg-fu-surface px-3 text-sm text-fu-ink ring-1 ring-inset ring-fu-line focus:outline-none focus:ring-2 focus:ring-fu-accent"
          >
            <option value="">Adicionar jogador…</option>
            {options.map((p) => (
              <option key={p.userId} value={p.userId}>
                {p.name}
              </option>
            ))}
          </select>
          <Button variant="ghost" disabled={!adding} onClick={() => void call('players', 'POST', { userId: Number(adding) })}>
            Adicionar
          </Button>
        </div>
      )}
      {error && (
        <Alert variant="destructive">
          <AlertDescription>{error}</AlertDescription>
        </Alert>
      )}
    </section>
  )
}
