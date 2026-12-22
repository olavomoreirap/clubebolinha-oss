import { useEffect, useMemo, useState, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { Alert, AlertDescription } from '../components/ui/Alert'
import { PlayerAvatar } from '../components/ui/Avatar'
import { NumberTicker } from '../components/ui/NumberTicker'
import { ACHIEVEMENT_ICON, FallbackPrizeIcon, PRIZE_ICON } from '../components/ui/PrizeIcons'
import { Skeleton } from '../components/ui/Skeleton'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/Table'
import { Tabs } from '../components/ui/Tabs'
import { cx } from '../components/ingot/cx'
import { api } from '../lib/api'
import { prizeDetail, prizeParts } from '../lib/prizes'

interface MayhemRow {
  userId: number
  name: string
  profileIconId: number | null
  games: number
  wins: number
  winPct: number
  seriesWon: number
  kills: number
  deaths: number
  assists: number
  kda: number
}

interface ArenaRow {
  userId: number
  name: string
  profileIconId: number | null
  matches: number
  avgPlacement: number
  firsts: number
  top3: number
  kills: number
  deaths: number
  assists: number
  kda: number
  avgDamage: number
}

type PrizeMode = 'MAYHEM' | 'ARENA' | 'SERIES'

interface Prize {
  key: string
  title: string
  hint: string
  mode: PrizeMode
  userId: number
  name: string
  profileIconId: number | null
  value: number
  unit: string
  detail: string | null
}

interface RankingData {
  period: 'month' | 'all'
  mayhem: MayhemRow[]
  arena: ArenaRow[]
  prizes: Prize[]
  achievements: Achievement[]
}

interface Achievement {
  key: string
  title: string
  userId: number
  name: string
  profileIconId: number | null
  seriesId: number
  placar: string
  at: string
}

type Mode = 'mayhem' | 'arena'
type Period = 'month' | 'all'
type Sort<K extends string> = { key: K; dir: 'asc' | 'desc' }

type MayhemKey = 'name' | 'games' | 'wins' | 'winPct' | 'seriesWon' | 'kills' | 'deaths' | 'assists' | 'kda'
type ArenaKey = 'name' | 'matches' | 'avgPlacement' | 'firsts' | 'top3' | 'kills' | 'deaths' | 'assists' | 'avgDamage'

/** Coluna numérica: dígitos fixos e sufixo fora do ticker. */
interface Col<R, K extends string> {
  key: K
  label: string
  digits?: number
  suffix?: string
  /** Classe que esconde a coluna no celular. */
  hide?: string
  strong?: boolean
  get: (r: R) => number
}

const HIDE_MD = 'max-md:hidden'

const MAYHEM_COLS: Col<MayhemRow, Exclude<MayhemKey, 'name'>>[] = [
  { key: 'games', label: 'Jogos', hide: 'max-sm:hidden', get: (r) => r.games },
  { key: 'wins', label: 'Vitórias', hide: 'max-sm:hidden', get: (r) => r.wins },
  { key: 'winPct', label: '% vitória', digits: 1, suffix: '%', get: (r) => r.winPct },
  { key: 'seriesWon', label: 'Séries ganhas', hide: HIDE_MD, get: (r) => r.seriesWon },
  { key: 'kills', label: 'Kills', hide: HIDE_MD, get: (r) => r.kills },
  { key: 'deaths', label: 'Mortes', hide: HIDE_MD, get: (r) => r.deaths },
  { key: 'assists', label: 'Assist.', hide: HIDE_MD, get: (r) => r.assists },
  { key: 'kda', label: 'KDA', digits: 2, strong: true, get: (r) => r.kda },
]

const ARENA_COLS: Col<ArenaRow, Exclude<ArenaKey, 'name'>>[] = [
  { key: 'matches', label: 'Partidas', get: (r) => r.matches },
  { key: 'avgPlacement', label: 'Colocação média', digits: 1, suffix: 'º', strong: true, get: (r) => r.avgPlacement },
  { key: 'firsts', label: 'Em 1º', get: (r) => r.firsts },
  { key: 'top3', label: 'Top 3', hide: 'max-sm:hidden', get: (r) => r.top3 },
  { key: 'kills', label: 'Kills', hide: HIDE_MD, get: (r) => r.kills },
  { key: 'deaths', label: 'Mortes', hide: HIDE_MD, get: (r) => r.deaths },
  { key: 'assists', label: 'Assist.', hide: HIDE_MD, get: (r) => r.assists },
  { key: 'avgDamage', label: 'Dano médio', hide: 'max-sm:hidden', get: (r) => r.avgDamage },
]

function RankingSkeleton() {
  return (
    <div role="status" aria-label="Carregando o ranking" className="flex flex-col gap-4">
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
        {[0, 1, 2].map((i) => (
          <Skeleton key={i} className="h-[132px] rounded-[20px]" />
        ))}
      </div>
      <div className="flex flex-col gap-2">
        {[0, 1, 2, 3, 4, 5].map((i) => (
          <Skeleton key={i} className="h-10" />
        ))}
      </div>
    </div>
  )
}

function sortRows<T, K extends string>(rows: T[], sort: Sort<K>, get: (row: T, key: K) => number | string): T[] {
  const sign = sort.dir === 'asc' ? 1 : -1
  return [...rows].sort((a, b) => {
    const x = get(a, sort.key)
    const y = get(b, sort.key)
    const cmp = typeof x === 'string' && typeof y === 'string' ? x.localeCompare(y, 'pt-BR') : Number(x) - Number(y)
    return cmp * sign
  })
}

interface RankRow {
  userId: number
  name: string
  profileIconId: number | null
}

/** Tabela do ranking: clicar no cabeçalho ordena, clicar de novo inverte. Top 3 com a posição em negrito. */
function RankTable<R extends RankRow, K extends string>({
  rows,
  cols,
  sort,
  onSort,
}: {
  rows: R[]
  cols: Col<R, Exclude<K, 'name'>>[]
  sort: Sort<K>
  onSort: (key: K) => void
}) {
  const mark = (key: K) => (sort.key === key ? sort.dir : false)
  return (
    <Table className="ui-table-compact">
      <TableHeader>
        <TableRow>
          <TableHead className="w-10">#</TableHead>
          <TableHead sorted={mark('name' as K)} onSort={() => onSort('name' as K)}>
            Jogador
          </TableHead>
          {cols.map((c) => (
            <TableHead key={c.key} align="right" className={c.hide} sorted={mark(c.key)} onSort={() => onSort(c.key)}>
              {c.label}
            </TableHead>
          ))}
        </TableRow>
      </TableHeader>
      <TableBody>
        {rows.map((r, i) => (
          <TableRow key={r.userId}>
            <TableCell className={cx('tabular-nums', i < 3 ? 'font-semibold text-fu-ink' : 'text-fu-faint')}>{i + 1}</TableCell>
            <TableCell>
              <span className="inline-flex items-center gap-2 text-fu-ink">
                <PlayerAvatar name={r.name} size={28} iconId={r.profileIconId} />
                {r.name}
              </span>
            </TableCell>
            {cols.map((c) => (
              <TableCell key={c.key} align="right" emphasis={c.strong ?? false} className={cx('tabular-nums', c.hide)}>
                <NumberTicker value={c.get(r)} digits={c.digits ?? 0} />
                {c.suffix}
              </TableCell>
            ))}
          </TableRow>
        ))}
      </TableBody>
    </Table>
  )
}

function PrizeCard({ p }: { p: Prize }) {
  const Icon = PRIZE_ICON[p.key] ?? FallbackPrizeIcon
  const { num, digits, suffix } = prizeParts(p)
  return (
    <article className="flex min-h-[132px] flex-col justify-between gap-3 rounded-[20px] bg-fu-surface p-4 ring-1 ring-inset ring-fu-line">
      <header className="flex items-center gap-2 text-sm text-fu-muted">
        <span className="text-fu-faint">
          <Icon />
        </span>
        {p.title}
      </header>
      <div className="flex items-center gap-2 text-[20px] text-fu-ink">
        <PlayerAvatar name={p.name} size={32} iconId={p.profileIconId} />
        <span className="truncate">{p.name}</span>
      </div>
      <p className="text-sm text-fu-muted">
        <span className="font-medium tabular-nums text-fu-ink">
          <NumberTicker value={num} digits={digits} />
          {suffix}
        </span>
        {prizeDetail(p) ? ` · ${prizeDetail(p)}` : ''} · {p.hint}
      </p>
    </article>
  )
}

const PRIZE_TABS: { value: PrizeMode; label: string }[] = [
  { value: 'MAYHEM', label: 'Mayhem' },
  { value: 'ARENA', label: 'Arena' },
  { value: 'SERIES', label: 'Séries' },
]

const shortDate = (iso: string) =>
  new Date(iso).toLocaleDateString('pt-BR', { day: 'numeric', month: 'numeric', timeZone: 'America/Sao_Paulo' })

function AchievementsBlock({ items }: { items: Achievement[] }) {
  return (
    <section aria-label="Conquistas" className="flex flex-col gap-2">
      <h3 className="text-sm text-fu-muted">Conquistas</h3>
      <ul className="flex flex-col divide-y divide-fu-line overflow-hidden rounded-[20px] bg-fu-surface ring-1 ring-inset ring-fu-line">
        {items.map((a) => {
          const Icon = ACHIEVEMENT_ICON[a.key] ?? FallbackPrizeIcon
          return (
            <li key={`${a.key}-${a.seriesId}-${a.userId}`}>
              <Link
                to={`/series/${a.seriesId}`}
                data-press
                className="flex items-center gap-3 px-4 py-3 text-sm transition-colors duration-150 hover:bg-fu-accent-soft focus-visible:outline-2 focus-visible:outline-fu-accent"
              >
                <span className="text-fu-faint">
                  <Icon />
                </span>
                <span className="hidden w-[8.5rem] shrink-0 text-fu-muted sm:block">{a.title}</span>
                <PlayerAvatar name={a.name} size={24} iconId={a.profileIconId} />
                <span className="min-w-0 flex-1">
                  <span className="block truncate text-fu-ink">{a.name}</span>
                  <span className="block truncate text-xs text-fu-muted sm:hidden">{a.title}</span>
                </span>
                <span className="whitespace-nowrap tabular-nums text-fu-ink">{a.placar}</span>
                <span className="w-10 whitespace-nowrap text-right tabular-nums text-fu-muted">{shortDate(a.at)}</span>
              </Link>
            </li>
          )
        })}
      </ul>
    </section>
  )
}

function PrizesSection({ title, prizes, achievements }: { title: string; prizes: Prize[]; achievements: Achievement[] }) {
  const [tab, setTab] = useState<PrizeMode>('MAYHEM')
  const shown = prizes.filter((p) => p.mode === tab)
  return (
    <section aria-label={title} className="flex flex-col gap-3">
      <h2 className="text-sm font-medium text-fu-ink">{title}</h2>
      <Tabs
        label="Modo dos prêmios"
        variant="segment"
        value={tab}
        onChange={setTab}
        items={PRIZE_TABS.map((t) => ({ ...t, count: prizes.filter((p) => p.mode === t.value).length }))}
      />
      {shown.length === 0 ? (
        <p className="rounded-[20px] bg-fu-surface p-5 text-center text-sm text-fu-muted ring-1 ring-inset ring-fu-line">
          Ninguém ganhou ainda neste período.
        </p>
      ) : (
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {shown.map((p) => (
            <PrizeCard key={p.key} p={p} />
          ))}
        </div>
      )}
      {tab === 'SERIES' && achievements.length > 0 && <AchievementsBlock items={achievements} />}
    </section>
  )
}

export function RankingPage() {
  const [mode, setMode] = useState<Mode>('mayhem')
  const [period, setPeriod] = useState<Period>('month')
  const [data, setData] = useState<RankingData | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [mSort, setMSort] = useState<Sort<MayhemKey>>({ key: 'winPct', dir: 'desc' })
  const [aSort, setASort] = useState<Sort<ArenaKey>>({ key: 'avgPlacement', dir: 'asc' })

  // Mantém os dados antigos enquanto busca o novo período: a tela não pula, só esmaece.
  useEffect(() => {
    let alive = true
    setError(null)
    api<RankingData>(`/api/ranking?period=${period}`)
      .then((d) => alive && setData(d))
      .catch((err: unknown) => alive && setError(err instanceof Error ? err.message : 'Não consegui carregar o ranking.'))
    return () => {
      alive = false
    }
  }, [period])

  const mayhem = useMemo(() => sortRows(data?.mayhem ?? [], mSort, (r, k) => r[k]), [data, mSort])
  const arena = useMemo(() => sortRows(data?.arena ?? [], aSort, (r, k) => r[k]), [data, aSort])

  const busy = data !== null && data.period !== period
  const empty = data !== null && data.mayhem.length === 0 && data.arena.length === 0

  let table: ReactNode = null
  if (data && !empty) {
    if (mode === 'mayhem') {
      table =
        mayhem.length === 0 ? (
          <EmptyNote>Ninguém jogou Mayhem ainda.</EmptyNote>
        ) : (
          <RankTable
            rows={mayhem}
            cols={MAYHEM_COLS}
            sort={mSort}
            onSort={(key) => setMSort((s) => ({ key, dir: s.key === key && s.dir === 'desc' ? 'asc' : 'desc' }))}
          />
        )
    } else {
      table =
        arena.length === 0 ? (
          <EmptyNote>Ninguém jogou Arena ainda.</EmptyNote>
        ) : (
          <RankTable
            rows={arena}
            cols={ARENA_COLS}
            sort={aSort}
            onSort={(key) => setASort((s) => ({ key, dir: s.key === key && s.dir === 'asc' ? 'desc' : 'asc' }))}
          />
        )
    }
  }

  return (
    <div className="flex flex-col gap-4 p-4 sm:p-5">
      <div className="flex justify-end">
        <Tabs
          label="Período"
          value={period}
          onChange={setPeriod}
          items={[
            { value: 'month', label: 'Este mês' },
            { value: 'all', label: 'Tudo' },
          ]}
        />
      </div>

      {error && (
        <Alert variant="destructive">
          <AlertDescription>{error}</AlertDescription>
        </Alert>
      )}
      {!data && !error && <RankingSkeleton />}

      {data && (
        <div
          aria-busy={busy}
          className={cx('flex flex-col gap-4 transition-opacity duration-200 ease-[cubic-bezier(0.23,1,0.32,1)]', busy && 'opacity-60')}
        >
          {!empty && <PrizesSection title={data.period === 'month' ? 'Prêmios do mês' : 'Prêmios de sempre'} prizes={data.prizes} achievements={data.achievements} />}

          {empty && (
            <EmptyNote>
              Ninguém jogou ainda {data.period === 'month' ? 'neste mês' : ''}. Só aparece quem marcou “Aparecer no ranking” no perfil.
            </EmptyNote>
          )}

          {!empty && (
            <section aria-label="Classificação" className="flex flex-col gap-3">
              <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                <h2 className="text-sm font-medium text-fu-ink">Classificação</h2>
                <Tabs
                  label="Modo"
                  value={mode}
                  onChange={setMode}
                  items={[
                    { value: 'mayhem', label: 'Mayhem', count: data.mayhem.length },
                    { value: 'arena', label: 'Arena', count: data.arena.length },
                  ]}
                />
              </div>
              {table}
            </section>
          )}
        </div>
      )}
    </div>
  )
}

function EmptyNote({ children }: { children: ReactNode }) {
  return <p className="rounded-[20px] bg-fu-surface p-8 text-center text-fu-muted ring-1 ring-inset ring-fu-line">{children}</p>
}
