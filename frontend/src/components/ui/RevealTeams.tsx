import { useEffect, useRef, useState } from 'react'
import { cx } from '../ingot/cx'
import { PlayerAvatar } from './Avatar'
import { ScrambleText } from './ScrambleText'

export interface RevealMember {
  key: string | number
  name: string
  iconId?: number | null
}

export interface RevealTeam {
  key: string
  title: string
  members: RevealMember[]
}

/** Até 900 ms por time: os nomes entram com 80 ms de diferença e o último fecha em 900. */
const TEAM_MS = 900
const STAGGER_MS = 80

/**
 * Revela o sorteio: um time por vez, cada nome embaralha e assenta da esquerda para a
 * direita (ScrambleText). Serve para a série (2 times) e para as rodadas da Arena.
 * O ícone do jogador só aparece quando o nome dele assenta, para não entregar o sorteio.
 * Com "reduzir movimento" tudo aparece pronto. `onDone` roda uma vez, quando o último assenta.
 */
export function RevealTeams({ teams, onDone, className }: { teams: RevealTeam[]; onDone?: () => void; className?: string }) {
  const [done, setDone] = useState<ReadonlySet<string>>(new Set())
  const finished = useRef(false)

  const complete = (t: RevealTeam) => t.members.every((m) => done.has(`${t.key}:${m.key}`))
  const current = teams.findIndex((t) => !complete(t))
  const all = current === -1

  useEffect(() => {
    if (all && !finished.current) {
      finished.current = true
      onDone?.()
    }
  }, [all, onDone])

  return (
    <div className={cx('grid gap-3 sm:grid-cols-2', className)}>
      {teams.map((t, ti) => {
        const play = all || ti <= current
        const count = Math.max(1, t.members.length)
        const each = Math.max(0, TEAM_MS - STAGGER_MS * (count - 1))
        return (
          <section key={t.key} aria-label={t.title} className="rounded-2xl bg-fu-sunken p-4 ring-1 ring-inset ring-fu-line">
            <h3 className="mb-3 text-sm font-medium text-fu-ink">{t.title}</h3>
            <ul className="flex flex-col gap-2">
              {t.members.map((m, mi) => {
                const id = `${t.key}:${m.key}`
                const settled = done.has(id)
                return (
                  <li key={m.key} className="flex items-center gap-2.5 text-sm">
                    {settled ? (
                      <PlayerAvatar name={m.name} size={28} iconId={m.iconId ?? null} />
                    ) : (
                      <span aria-hidden className="size-7 shrink-0 rounded-full bg-fu-line" />
                    )}
                    <ScrambleText
                      text={m.name}
                      play={play}
                      duration={each}
                      delay={mi * STAGGER_MS}
                      onDone={() => setDone((prev) => (prev.has(id) ? prev : new Set(prev).add(id)))}
                      className={cx('min-w-0 truncate', settled ? 'text-fu-ink' : 'text-fu-faint')}
                    />
                  </li>
                )
              })}
            </ul>
          </section>
        )
      })}
    </div>
  )
}
