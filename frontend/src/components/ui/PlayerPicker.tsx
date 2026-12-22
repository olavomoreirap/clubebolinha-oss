import { useState } from 'react'
import { cx } from '../ingot/cx'
import { PlayerAvatar } from './Avatar'
import { Skeleton } from './Skeleton'

export interface PickPlayer {
  userId: number
  name: string
  gameName: string
  tagLine: string
  profileIconId: number | null
  lastPlayedAt: string | null
}

const RECENT_DAYS = 14

const fold = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
const day = (d: Date) => Date.parse(d.toLocaleDateString('en-CA', { timeZone: 'America/Sao_Paulo' }))
const daysAgo = (iso: string) => Math.max(0, Math.round((day(new Date()) - day(new Date(iso))) / 86_400_000))

function played(iso: string | null): string {
  if (!iso) return 'ainda não jogou'
  const n = daysAgo(iso)
  return n === 0 ? 'hoje' : n === 1 ? 'ontem' : `há ${n} dias`
}

/** Escolha de jogadores dos sorteios (série e Arena): busca, marcados no topo e quem jogou há pouco primeiro. */
export function PlayerPicker({
  players,
  picked,
  max,
  onToggle,
}: {
  players: PickPlayer[] | null
  picked: number[]
  max: number
  onToggle: (userId: number) => void
}) {
  const [query, setQuery] = useState('')
  if (!players) {
    return (
      <div className="grid gap-2 sm:grid-cols-2" aria-busy>
        {Array.from({ length: 6 }, (_, i) => (
          <Skeleton key={i} className="h-[52px]" />
        ))}
      </div>
    )
  }

  const q = fold(query.trim())
  const found = players.filter((p) => !q || fold(p.name).includes(q) || fold(`${p.gameName}#${p.tagLine}`).includes(q))
  // a lista chega em ordem alfabética e a ordenação é estável: quem nunca jogou fica no fim, por nome
  const sorted = [...found].sort((a, b) => (b.lastPlayedAt ? Date.parse(b.lastPlayedAt) : 0) - (a.lastPlayedAt ? Date.parse(a.lastPlayedAt) : 0))
  const isRecent = (p: PickPlayer) => p.lastPlayedAt != null && daysAgo(p.lastPlayedAt) <= RECENT_DAYS
  const groups = [
    { title: 'Jogaram há pouco', list: sorted.filter(isRecent) },
    { title: 'Faz tempo que não jogam', list: sorted.filter((p) => !isRecent(p)) },
  ].filter((g) => g.list.length > 0)
  const chosen = picked.flatMap((id) => players.find((p) => p.userId === id) ?? [])

  return (
    <div className="flex flex-col gap-3">
      <div className="relative">
        <input
          type="search"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="Buscar por apelido ou Riot ID"
          aria-label="Buscar jogador"
          className="h-10 w-full rounded-[10px] bg-fu-surface pl-3 pr-10 text-sm text-fu-ink ring-1 ring-inset ring-fu-line outline-none placeholder:text-fu-faint focus:ring-2 focus:ring-fu-accent [&::-webkit-search-cancel-button]:hidden"
        />
        {query && (
          <button
            type="button"
            aria-label="Limpar busca"
            onClick={() => setQuery('')}
            className="absolute inset-y-0 right-0 w-10 cursor-pointer text-fu-muted hover:text-fu-ink"
          >
            ×
          </button>
        )}
      </div>

      {chosen.length > 0 && (
        <ul className="flex flex-wrap gap-2" aria-label="Marcados">
          {chosen.map((p) => (
            <li key={p.userId}>
              <button
                type="button"
                aria-label={`Tirar ${p.name}`}
                onClick={() => onToggle(p.userId)}
                className="flex cursor-pointer items-center gap-2 rounded-full bg-fu-selected py-1 pl-1 pr-3 text-sm text-fu-ink ring-1 ring-inset ring-fu-accent"
              >
                <PlayerAvatar name={p.name} size={24} iconId={p.profileIconId} />
                <span className="max-w-32 truncate">{p.name}</span>
                <span aria-hidden className="text-fu-muted">×</span>
              </button>
            </li>
          ))}
        </ul>
      )}

      {q && found.length === 0 && <p className="text-sm text-fu-muted">Não achei ninguém com esse nome.</p>}

      {groups.map((g) => (
        <section key={g.title} aria-label={g.title} className="flex flex-col gap-2">
          <h3 className="text-xs uppercase tracking-wide text-fu-muted">{g.title}</h3>
          <ul className="grid gap-2 sm:grid-cols-2">
            {g.list.map((p) => {
              const on = picked.includes(p.userId)
              return (
                <li key={p.userId} className="min-w-0">
                  <button
                    type="button"
                    aria-pressed={on}
                    disabled={!on && picked.length >= max}
                    onClick={() => onToggle(p.userId)}
                    className={cx(
                      'flex w-full cursor-pointer items-center gap-2.5 rounded-xl px-3 py-2 text-left text-sm ring-1 ring-inset transition-[background-color,box-shadow,transform] duration-150 ease-[cubic-bezier(0.23,1,0.32,1)] active:scale-[0.98] disabled:cursor-not-allowed disabled:opacity-50 disabled:active:scale-100 motion-reduce:transition-none motion-reduce:active:scale-100',
                      on ? 'bg-fu-selected ring-fu-accent' : 'ring-fu-line hover:bg-fu-hover',
                    )}
                  >
                    <PlayerAvatar name={p.name} size={28} iconId={p.profileIconId} />
                    <span className="min-w-0 flex-1">
                      <span className="block truncate text-fu-ink">{p.name}</span>
                      <span className="block truncate text-xs text-fu-muted">
                        {p.gameName}#{p.tagLine}
                      </span>
                    </span>
                    <span className="shrink-0 text-xs text-fu-muted">{played(p.lastPlayedAt)}</span>
                    <span
                      aria-hidden
                      className={cx(
                        'grid size-5 shrink-0 place-items-center rounded-full text-[11px] leading-none ring-1 ring-inset',
                        on ? 'bg-fu-accent text-white ring-fu-accent' : 'ring-fu-line text-transparent',
                      )}
                    >
                      ✓
                    </span>
                  </button>
                </li>
              )
            })}
          </ul>
        </section>
      ))}
    </div>
  )
}
