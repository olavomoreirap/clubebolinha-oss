import { useEffect, useState, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { Alert, AlertDescription, AlertTitle } from '../components/ui/Alert'
import { PlayerAvatar } from '../components/ui/Avatar'
import { Badge } from '../components/ui/Badge'
import { ChampionIcon } from '../components/ui/BuildIcons'
import { ChampionRow } from '../components/ui/ChampionRow'
import { InsightCard } from '../components/ui/InsightCard'
import { NumberTicker } from '../components/ui/NumberTicker'
import { GameStrip } from '../components/ui/GameStrip'
import { FallbackPrizeIcon, PRIZE_ICON } from '../components/ui/PrizeIcons'
import { ResultStrip } from '../components/ui/ResultStrip'
import { Skeleton } from '../components/ui/Skeleton'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/Table'
import { Tabs } from '../components/ui/Tabs'
import { cx } from '../components/ingot/cx'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { useCatalog } from '../lib/ddragon'
import { n1, n2, prizeValue } from '../lib/prizes'

interface Member {
  userId: number
  name: string
  profileIconId: number | null
  champion: string | null
}
interface SeriesNow {
  id: number
  format: number
  winsNeeded: number
  scoreA: number
  scoreB: number
  currentGame: number
  creator: string
  createdAt: string
  myTeam: 'A' | 'B' | null
  teams: { team: 'A' | 'B'; members: Member[] }[]
  results: ('A' | 'B')[]
}
interface ArenaNow {
  id: number
  creator: string
  createdAt: string
  round: number
  players: number
  myTeam: number | null
  teams: { team: number; members: Member[] }[]
}
interface MonthStats {
  games: number
  wins: number
  winPct: number
  kills: number
  deaths: number
  assists: number
  kda: number
}
export interface Jogo {
  at: string
  mode: 'MAYHEM' | 'ARENA'
  label: string
  champion: string
  won: boolean | null
  placement: number | null
  kills: number
  deaths: number
  assists: number
  seriesId: number | null
  nightId: number | null
  gameNumber: number | null
  matchId: string | null
}
interface MayhemTop {
  userId: number
  name: string
  profileIconId: number | null
  games: number
  winPct: number
}
interface ArenaTop {
  userId: number
  name: string
  profileIconId: number | null
  matches: number
  avgPlacement: number
}
interface Prize {
  key: string
  title: string
  hint: string
  name: string
  profileIconId: number | null
  value: number
  unit: string
  detail: string | null
}
interface Inicio {
  month: string
  programinha: { warn: boolean; reason: 'SEM_CHAVE' | 'PARADA' | null; gamesLast7Days: number }
  agora: { series: SeriesNow[]; arenas: ArenaNow[] }
  meuMes: { atual: MonthStats; anterior: MonthStats; last5: boolean[]; rankPos: number | null }
  ultimosJogos: Jogo[]
  top3: { mayhem: MayhemTop[]; arena: ArenaTop[] }
  premios: Prize[]
  votacoes: { id: number; mode: 'MAYHEM' | 'ARENA'; seriesId: number | null; nightId: number | null }[]
  ultimaNoite: { id: number; at: string; rounds: number; matches: number; bestNames: string[]; bestFirsts: number } | null
}

const TZ = 'America/Sao_Paulo'
const MONTHS = ['janeiro', 'fevereiro', 'março', 'abril', 'maio', 'junho', 'julho', 'agosto', 'setembro', 'outubro', 'novembro', 'dezembro']

function monthName(ym: string, shift = 0): { name: string; year: number } {
  const [y, m] = ym.split('-').map(Number) as [number, number]
  const idx = (((m - 1 + shift) % 12) + 12) % 12
  return { name: MONTHS[idx] ?? '', year: y + Math.floor((m - 1 + shift) / 12) }
}

const hhmm = (iso: string) => new Date(iso).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit', timeZone: TZ })
const dayKey = (d: Date) => d.toLocaleDateString('en-CA', { timeZone: TZ })

function when(iso: string, now = new Date()): string {
  const d = new Date(iso)
  const diff = (new Date(dayKey(now)).getTime() - new Date(dayKey(d)).getTime()) / 86_400_000
  if (diff === 0) return `hoje ${hhmm(iso)}`
  if (diff === 1) return `ontem ${hhmm(iso)}`
  return d.toLocaleDateString('pt-BR', { day: 'numeric', month: 'numeric', timeZone: TZ })
}

function Card({ title, aside, children, className }: { title: string; aside?: ReactNode; children: ReactNode; className?: string }) {
  return (
    <section aria-label={title} className={cx('rounded-[20px] bg-fu-surface p-4 ring-1 ring-inset ring-fu-line', className)}>
      <header className="mb-3 flex items-center justify-between gap-2">
        <h3 className="text-sm font-medium text-fu-ink">{title}</h3>
        {aside}
      </header>
      {children}
    </section>
  )
}

const linkCls = 'text-sm text-fu-accent-text hover:underline'
const btnBase =
  'inline-flex h-9 items-center justify-center rounded-[10px] px-3.5 text-sm font-medium transition-colors'

function Empty({ children }: { children: ReactNode }) {
  return <p className="rounded-xl bg-fu-sunken px-3 py-4 text-sm text-fu-muted">{children}</p>
}

// ---------- Agora

function TeamBox({ label, members, mine }: { label: string; members: Member[]; mine: boolean }) {
  const names = members.slice(0, 2).map((m) => m.name).join(', ')
  const rest = members.length - 2
  return (
    <div className={cx('min-w-0 rounded-2xl p-3 ring-1 ring-inset', mine ? 'bg-fu-positive-soft ring-fu-positive/40' : 'bg-fu-sunken ring-fu-line')}>
      <div className="mb-2 flex items-center justify-between gap-2 text-xs text-fu-muted">
        <span className="font-medium text-fu-ink">{label}</span>
        {mine && <Badge variant="success">Tu</Badge>}
      </div>
      <ChampionRow
        items={members.map((m) => ({
          key: m.userId,
          championId: m.champion,
          champion: m.champion ?? 'Sem campeão',
          player: m.name,
        }))}
      />
      <p className="mt-2 truncate text-xs text-fu-muted">
        {names}
        {rest > 0 ? ` +${rest}` : ''}
      </p>
    </div>
  )
}

function SeriesNowCard({ s, extra }: { s: SeriesNow; extra: number }) {
  const mine = s.myTeam ? (s.myTeam === 'A' ? 'Time 1' : 'Time 2') : null
  return (
    <Card
      title="Agora"
      aside={
        <Link to={`/series/${s.id}`} data-press className={linkCls}>
          Abrir série
        </Link>
      }
    >
      <div className="mb-3 flex items-center gap-2">
        <Badge variant="success" dot>
          Série em andamento
        </Badge>
        {extra > 0 && (
          <Link to="/series" className="text-xs text-fu-muted hover:underline">
            +{extra} {extra === 1 ? 'aberta' : 'abertas'}
          </Link>
        )}
      </div>
      <h4 className="text-lg font-medium text-fu-ink">
        MD{s.format} · jogo {s.currentGame}
      </h4>
      <p className="mt-0.5 text-sm text-fu-muted">
        Criada por {s.creator} às {hhmm(s.createdAt)}
        {mine ? ` · Tu estás no ${mine}` : ''}
      </p>

      <div className="mt-4 grid grid-cols-2 items-center gap-3 sm:grid-cols-[1fr_auto_1fr]">
        {s.teams[0] && <TeamBox label="Time 1" members={s.teams[0].members} mine={s.myTeam === 'A'} />}
        <div className="order-first col-span-2 text-center sm:order-none sm:col-span-1">
          <div className="flex items-baseline justify-center gap-1.5 text-[32px] leading-none font-medium text-fu-ink tabular-nums">
            <NumberTicker value={s.scoreA} />
            <span className="text-fu-faint">–</span>
            <NumberTicker value={s.scoreB} />
          </div>
          <p className="mt-1.5 text-xs text-fu-muted">
            jogo {s.currentGame} de {s.format}
          </p>
        </div>
        {s.teams[1] && <TeamBox label="Time 2" members={s.teams[1].members} mine={s.myTeam === 'B'} />}
      </div>

      <GameStrip format={s.format} results={s.results} className="mt-4" />
    </Card>
  )
}

function NothingOpen() {
  return (
    <Card title="Agora">
      <Empty>Nada aberto agora. Abre uma série ou uma noite de Arena para os jogos entrarem aqui.</Empty>
    </Card>
  )
}

// ---------- Teu mês

function diffHint(now: number, before: number, prevMonth: string): string {
  if (before === 0) return `Sem jogos em ${prevMonth}`
  const d = now - before
  if (d === 0) return `Igual a ${prevMonth}`
  return `${Math.abs(d)} ${d > 0 ? 'a mais' : 'a menos'} que em ${prevMonth}`
}

function MeuMesCard({ data }: { data: Inicio }) {
  const { atual, anterior, last5, rankPos } = data.meuMes
  const prev = monthName(data.month, -1).name
  const hasPrev = anterior.games > 0
  const dPct = Math.round(atual.winPct) - Math.round(anterior.winPct)
  const g = Math.max(1, atual.games)
  return (
    <Card title="Teu mês">
      {atual.games === 0 ? (
        <Empty>
          Nenhum jogo este mês. <Link to="/series/nova" className="text-fu-accent-text hover:underline">Abre uma série.</Link>
        </Empty>
      ) : (
        <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
          <InsightCard
            label="Jogos"
            value={<NumberTicker value={atual.games} />}
            {...(hasPrev && atual.games !== anterior.games
              ? { trend: { value: Math.abs(atual.games - anterior.games), direction: atual.games > anterior.games ? 'up' : 'down', unit: '' } as const }
              : {})}
            hint={diffHint(atual.games, anterior.games, prev)}
          />
          <InsightCard
            label="Vitórias"
            value={
              <>
                <NumberTicker value={Math.round(atual.winPct)} />%
              </>
            }
            {...(hasPrev && dPct !== 0 ? { trend: { value: Math.abs(dPct), direction: dPct > 0 ? 'up' : 'down', unit: ' pts' } as const } : {})}
            hint={`${atual.wins} de ${atual.games} jogos`}
          />
          <InsightCard
            label="KDA"
            value={n2(atual.kda)}
            hint={`${n1(atual.kills / g)} / ${n1(atual.deaths / g)} / ${n1(atual.assists / g)} por jogo`}
          />
          <InsightCard
            label="Últimos 5"
            value={<ResultStrip results={last5} slots={5} />}
            hint={rankPos ? `${rankPos}º no ranking do mês` : 'Fora do ranking do mês'}
          />
        </div>
      )}
    </Card>
  )
}

// ---------- Últimos jogos

const jogoHref = (j: Jogo) => (j.mode === 'MAYHEM' ? `/series/${j.seriesId}#jogo-${j.gameNumber}` : `/arena/${j.nightId}#partida-${j.matchId}`)

/** Estica o link na célula: a linha inteira abre o jogo (e abre em aba nova), com um só link para o teclado. */
function RowOverlay({ to }: { to: string }) {
  return <Link to={to} tabIndex={-1} aria-hidden className="absolute inset-0" />
}

export function UltimosJogos({ jogos }: { jogos: Jogo[] }) {
  const catalog = useCatalog()
  return (
    <Card
      title="Últimos jogos"
      aside={
        <Link to="/series" className={linkCls}>
          Ver séries
        </Link>
      }
    >
      {jogos.length === 0 ? (
        <Empty>Ainda não há jogos teus. Quando jogares uma série ou uma noite de Arena, eles aparecem aqui.</Empty>
      ) : (
        <Table className="ui-table-compact" aria-label="Teus últimos jogos">
          <TableHeader>
            <TableRow>
              <TableHead className="hidden sm:table-cell">Quando</TableHead>
              <TableHead>Modo</TableHead>
              <TableHead>Teu campeão</TableHead>
              <TableHead>Resultado</TableHead>
              <TableHead align="right">K/D/A</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {jogos.map((j, i) => {
              const to = jogoHref(j)
              return (
              <TableRow key={i}>
                <TableCell className="relative hidden whitespace-nowrap sm:table-cell">
                  {when(j.at)}
                  <RowOverlay to={to} />
                </TableCell>
                <TableCell className="relative">
                  <Link to={to} className="whitespace-nowrap after:absolute after:inset-0">
                    {j.mode === 'MAYHEM' ? 'Mayhem' : 'Arena'}
                    {j.label ? ` · ${j.label}` : ''}
                    <span className="sr-only">, abrir {when(j.at)}</span>
                  </Link>
                  <span className="block text-xs text-fu-muted sm:hidden">{when(j.at)}</span>
                </TableCell>
                <TableCell className="relative">
                  <span className="flex items-center gap-2">
                    <ChampionIcon championId={j.champion} name={j.champion} version={null} size="size-7" />
                    <span className="hidden truncate sm:inline">{catalog?.champions[j.champion] ?? j.champion}</span>
                  </span>
                  <RowOverlay to={to} />
                </TableCell>
                <TableCell className="relative">
                  {j.mode === 'MAYHEM' ? (
                    <Badge variant={j.won ? 'success' : 'destructive'}>{j.won ? 'Vitória' : 'Derrota'}</Badge>
                  ) : (
                    <Badge variant={j.placement === 1 ? 'success' : 'neutral'}>{j.placement ? `${j.placement}º lugar` : 'Sem colocação'}</Badge>
                  )}
                  <RowOverlay to={to} />
                </TableCell>
                <TableCell align="right" className="relative">
                  <span className="tabular-nums">
                    {j.kills}/{j.deaths}/{j.assists}
                  </span>
                  <RowOverlay to={to} />
                </TableCell>
              </TableRow>
              )
            })}
          </TableBody>
        </Table>
      )}
    </Card>
  )
}

// ---------- coluna direita

function Top3Card({ top }: { top: Inicio['top3'] }) {
  const [tab, setTab] = useState<'mayhem' | 'arena'>('mayhem')
  const rows =
    tab === 'mayhem'
      ? top.mayhem.map((r) => ({ id: r.userId, name: r.name, icon: r.profileIconId, line: `${Math.round(r.winPct)}% · ${r.games} ${r.games === 1 ? 'jogo' : 'jogos'}` }))
      : top.arena.map((r) => ({ id: r.userId, name: r.name, icon: r.profileIconId, line: `${n1(r.avgPlacement)}º em média · ${r.matches} ${r.matches === 1 ? 'partida' : 'partidas'}` }))
  return (
    <Card
      title="Top 3 do mês"
      aside={
        <Link to="/ranking" className={linkCls}>
          Ranking
        </Link>
      }
    >
      <Tabs
        label="Modo do top 3"
        variant="segment"
        value={tab}
        onChange={setTab}
        items={[
          { value: 'mayhem', label: 'Mayhem' },
          { value: 'arena', label: 'Arena' },
        ]}
      />
      <ol className="mt-3 flex min-h-[132px] flex-col gap-2">
        {rows.length === 0 && <Empty>Ninguém pontuou este mês ainda.</Empty>}
        {rows.map((r, i) => (
          <li key={r.id} className="flex items-center gap-3">
            <span className="w-4 text-sm text-fu-faint tabular-nums">{i + 1}</span>
            <PlayerAvatar name={r.name} size="sm" iconId={r.icon} />
            <span className="min-w-0 flex-1">
              <span className="block truncate text-sm text-fu-ink">{r.name}</span>
              <span className="block text-xs text-fu-muted tabular-nums">{r.line}</span>
            </span>
          </li>
        ))}
      </ol>
    </Card>
  )
}

function PremiosCard({ premios }: { premios: Prize[] }) {
  return (
    <Card
      title="Prêmios do mês"
      aside={
        <Link to="/ranking" className={linkCls}>
          Ver todos
        </Link>
      }
    >
      {premios.length === 0 ? (
        <Empty>Os prêmios aparecem quando o mês tiver jogos.</Empty>
      ) : (
        <ul className="flex flex-col gap-3">
          {premios.map((p) => {
            const I = PRIZE_ICON[p.key] ?? FallbackPrizeIcon
            return (
              <li key={p.key} className="flex items-center gap-3">
                <span className="flex size-8 shrink-0 items-center justify-center rounded-lg bg-fu-sunken text-fu-muted">
                  <I />
                </span>
                <span className="min-w-0 flex-1">
                  <span className="block truncate text-sm text-fu-ink">{p.title}</span>
                  <span className="block truncate text-xs text-fu-muted">
                    {p.name} · {prizeValue(p)}
                  </span>
                </span>
                <PlayerAvatar name={p.name} size="sm" iconId={p.profileIconId} />
              </li>
            )
          })}
        </ul>
      )}
    </Card>
  )
}

function ArenaCard({ data }: { data: Inicio }) {
  const night = data.agora.arenas[0]
  const last = data.ultimaNoite
  if (night) {
    const mine = night.myTeam
    return (
      <Card
        title="Noite de Arena"
        aside={
          <Link to={`/arena/${night.id}`} data-press className={linkCls}>
            Abrir noite
          </Link>
        }
      >
        <Badge variant="success" dot>
          Noite aberta
        </Badge>
        <p className="mt-2 text-sm text-fu-ink">
          Rodada {night.round || 1} · {night.players} {night.players === 1 ? 'jogador' : 'jogadores'}
        </p>
        <p className="mt-0.5 text-sm text-fu-muted">
          Criada por {night.creator} às {hhmm(night.createdAt)}
          {mine != null ? ` · Tu estás no time ${mine}` : ''}
        </p>
        <div className="mt-3 flex flex-wrap gap-2">
          {night.teams.map((t) => (
            <span key={t.team} className={cx('rounded-lg px-2 py-1 text-xs ring-1 ring-inset', t.team === mine ? 'bg-fu-positive-soft ring-fu-positive/40 text-fu-ink' : 'bg-fu-sunken ring-fu-line text-fu-muted')}>
              Time {t.team}: {t.members.map((m) => m.name).join(', ')}
            </span>
          ))}
        </div>
      </Card>
    )
  }
  let summary = 'Nenhuma noite aberta e nenhuma noite ainda. Começa a primeira.'
  if (last) {
    const d = new Date(last.at)
    const day = d.toLocaleDateString('pt-BR', { weekday: 'long', timeZone: TZ })
    const date = d.toLocaleDateString('pt-BR', { day: 'numeric', month: 'numeric', timeZone: TZ })
    const who = last.bestNames.length ? `${last.bestNames.join(' e ')} ficaram em 1º ${last.bestFirsts} ${last.bestFirsts === 1 ? 'vez' : 'vezes'}` : ''
    summary = `Nenhuma noite aberta. A última foi ${day}, ${date}: ${last.rounds} ${last.rounds === 1 ? 'rodada' : 'rodadas'}${who ? `, ${who}` : ''}.`
  }
  return (
    <Card title="Noite de Arena">
      <p className="text-sm text-fu-muted">{summary}</p>
      <Link to="/arena/nova" className={cx(btnBase, 'mt-3 text-fu-body ring-1 ring-inset ring-fu-line hover:bg-fu-hover')} data-press>
        Nova noite de Arena
      </Link>
    </Card>
  )
}

// ---------- página

function ProgramAlert({ p }: { p: Inicio['programinha'] }) {
  if (!p.warn) return null
  const semChave = p.reason === 'SEM_CHAVE'
  return (
    <Alert variant="warning">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <AlertTitle>{semChave ? 'O programinha ainda não está ligado' : 'O programinha não manda nada há 7 dias'}</AlertTitle>
          <AlertDescription>
            {semChave
              ? 'Gera tua chave no Perfil para os jogos entrarem sozinhos.'
              : `Tu jogaste ${p.gamesLast7Days} ${p.gamesLast7Days === 1 ? 'jogo' : 'jogos'} nesse tempo. Confere se ele está aberto.`}
          </AlertDescription>
        </div>
        <Link to="/perfil" className={linkCls}>
          Ver no Perfil
        </Link>
      </div>
    </Alert>
  )
}

function VoteAlert({ votacoes }: { votacoes: Inicio['votacoes'] }) {
  const v = votacoes[0]
  if (!v) return null
  return (
    <Alert>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <AlertTitle>Falta o seu voto: quem foi o bode expiatório?</AlertTitle>
        <Link to={v.seriesId != null ? `/series/${v.seriesId}` : `/arena/${v.nightId}`} className={linkCls}>
          Votar
        </Link>
      </div>
    </Alert>
  )
}

function HomeSkeleton() {
  return (
    <div role="status" aria-label="Carregando o início" className="grid gap-4 lg:grid-cols-[minmax(0,1fr)_340px]">
      <div className="flex flex-col gap-4">
        <Skeleton className="h-[340px] w-full rounded-[20px]" />
        <Skeleton className="h-[200px] w-full rounded-[20px]" />
        <Skeleton className="h-[316px] w-full rounded-[20px]" />
      </div>
      <div className="flex flex-col gap-4">
        <Skeleton className="h-[290px] w-full rounded-[20px]" />
        <Skeleton className="h-[196px] w-full rounded-[20px]" />
        <Skeleton className="h-[140px] w-full rounded-[20px]" />
      </div>
    </div>
  )
}

/** Título da barra de cima: mês corrente em America/Sao_Paulo. */
export function homeTitle(now = new Date()): string {
  const ym = now.toLocaleDateString('en-CA', { timeZone: TZ }).slice(0, 7)
  const m = monthName(ym)
  return `Início · ${m.name.charAt(0).toUpperCase()}${m.name.slice(1)} de ${m.year}`
}

export function HomePage() {
  const { user } = useAuth()
  const [data, setData] = useState<Inicio | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let alive = true
    api<Inicio>('/api/inicio')
      .then((d) => alive && setData(d))
      .catch((e: unknown) => alive && setError(e instanceof Error ? e.message : 'Não deu para carregar o início.'))
    return () => {
      alive = false
    }
  }, [])

  const first = data?.agora.series[0]
  return (
    <section className="flex flex-col gap-4 p-4 sm:p-5">
      <div className="flex flex-wrap items-center justify-end gap-3">
        <div className="flex gap-2">
          <Link to="/arena/nova" data-press className={cx(btnBase, 'text-fu-body ring-1 ring-inset ring-fu-line hover:bg-fu-hover')}>
            Nova noite de Arena
          </Link>
          <Link to="/series/nova" data-press className={cx(btnBase, 'bg-fu-primary text-white shadow-fu-button outline-fu-primary hover:bg-fu-primary-hover focus-visible:outline-2 focus-visible:outline-offset-2')}>
            Nova série
          </Link>
        </div>
      </div>

      {error && (
        <p role="alert" className="text-sm text-fu-negative">
          {error}
        </p>
      )}
      {!data && !error && <HomeSkeleton />}

      {data && (
        <>
          <VoteAlert votacoes={data.votacoes} />
          {user?.role === 'ADMIN' && <ProgramAlert p={data.programinha} />}
          <div className="grid gap-4 lg:grid-cols-[minmax(0,1fr)_340px]">
            <div className="flex min-w-0 flex-col gap-4">
              {first ? <SeriesNowCard s={first} extra={data.agora.series.length - 1} /> : <NothingOpen />}
              <MeuMesCard data={data} />
              <UltimosJogos jogos={data.ultimosJogos} />
            </div>
            <div className="flex min-w-0 flex-col gap-4">
              <Top3Card top={data.top3} />
              <PremiosCard premios={data.premios} />
              <ArenaCard data={data} />
            </div>
          </div>
        </>
      )}
    </section>
  )
}

