import { useState } from 'react'
import { Button } from '../components/ui/Button'
import { FilterPills } from '../components/ui/FilterPills'

export interface TeamMember {
  userId: number
  name: string
}

export interface GamePlayer {
  userId: number
  name: string
  team: string
  champion: string
  kills: number
  deaths: number
  assists: number
  cs: number | null
  level: number | null
  championId?: string | null
  items?: ({ id: number; count: number } | null)[]
}

export interface GameInput {
  winner: 'A' | 'B'
  durationSeconds: number | null
  players: {
    userId: number
    champion: string
    kills: number
    deaths: number
    assists: number
    cs: number | null
    level: number | null
  }[]
}

interface Row {
  userId: number
  name: string
  team: 'A' | 'B'
  champion: string
  kills: string
  deaths: string
  assists: string
  cs: string
  level: string
}

const num = 'h-9 w-full rounded-lg bg-fu-surface px-2 text-sm text-fu-ink ring-1 ring-inset ring-fu-line outline-none focus:ring-fu-accent'

const toInt = (v: string) => (v.trim() === '' ? null : Number(v))

/** Formulário do jogo: 10 linhas (times já preenchidos), vencedor e duração. Serve para lançar e para corrigir. */
export function GameForm({
  teamA,
  teamB,
  initial,
  submitLabel,
  onSubmit,
  onCancel,
}: {
  teamA: TeamMember[]
  teamB: TeamMember[]
  initial?: { winner: 'A' | 'B'; durationSeconds: number | null; players: GamePlayer[] }
  submitLabel: string
  onSubmit: (input: GameInput) => Promise<void>
  onCancel: () => void
}) {
  const [winner, setWinner] = useState<'A' | 'B'>(initial?.winner ?? 'A')
  const [minutes, setMinutes] = useState(initial?.durationSeconds ? String(Math.round(initial.durationSeconds / 60)) : '')
  const [rows, setRows] = useState<Row[]>(() => [
    ...teamA.map((m) => blank(m, 'A', initial)),
    ...teamB.map((m) => blank(m, 'B', initial)),
  ])
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const set = (userId: number, patch: Partial<Row>) =>
    setRows((cur) => cur.map((r) => (r.userId === userId ? { ...r, ...patch } : r)))

  const submit = async () => {
    if (rows.some((r) => !r.champion.trim() || r.kills === '' || r.deaths === '' || r.assists === '')) {
      setError('Preencha campeão, abates, mortes e assistências dos 10 jogadores.')
      return
    }
    setBusy(true)
    setError(null)
    try {
      await onSubmit({
        winner,
        durationSeconds: minutes.trim() === '' ? null : Number(minutes) * 60,
        players: rows.map((r) => ({
          userId: r.userId,
          champion: r.champion.trim(),
          kills: Number(r.kills),
          deaths: Number(r.deaths),
          assists: Number(r.assists),
          cs: toInt(r.cs),
          level: toInt(r.level),
        })),
      })
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Não consegui salvar o jogo.')
      setBusy(false)
    }
  }

  return (
    <div className="flex flex-col gap-4">
      <div className="flex flex-wrap items-end gap-4">
        <div className="flex flex-col gap-1.5">
          <span className="text-sm text-fu-ink">Quem venceu</span>
          <FilterPills
            label="Vencedor"
            value={winner}
            onChange={setWinner}
            options={[
              { value: 'A', label: 'Time A' },
              { value: 'B', label: 'Time B' },
            ]}
          />
        </div>
        <label className="flex flex-col gap-1.5 text-sm text-fu-ink">
          Duração (min, opcional)
          <input type="number" min={0} value={minutes} onChange={(e) => setMinutes(e.target.value)} className={`${num} w-32`} />
        </label>
      </div>

      {(['A', 'B'] as const).map((team) => (
        <div key={team} className="overflow-x-auto">
          <table className="w-full min-w-[640px] border-collapse text-sm">
            <caption className="pb-1 text-left text-fu-muted">Time {team}</caption>
            <thead>
              <tr className="text-left text-xs font-normal text-fu-faint">
                <th className="w-40 px-1 pb-1 font-normal">Jogador</th>
                <th className="px-1 pb-1 font-normal">Campeão</th>
                <th className="w-16 px-1 pb-1 font-normal">K</th>
                <th className="w-16 px-1 pb-1 font-normal">D</th>
                <th className="w-16 px-1 pb-1 font-normal">A</th>
                <th className="w-20 px-1 pb-1 font-normal">CS</th>
                <th className="w-20 px-1 pb-1 font-normal">Nível</th>
              </tr>
            </thead>
            <tbody>
              {rows
                .filter((r) => r.team === team)
                .map((r) => (
                  <tr key={r.userId}>
                    <td className="truncate px-1 py-1 text-fu-ink">{r.name}</td>
                    <td className="px-1 py-1">
                      <input
                        aria-label={`Campeão de ${r.name}`}
                        value={r.champion}
                        maxLength={40}
                        onChange={(e) => set(r.userId, { champion: e.target.value })}
                        className={num}
                      />
                    </td>
                    {(['kills', 'deaths', 'assists', 'cs', 'level'] as const).map((f) => (
                      <td key={f} className="px-1 py-1">
                        <input
                          aria-label={`${f} de ${r.name}`}
                          type="number"
                          min={0}
                          max={f === 'level' ? 30 : undefined}
                          value={r[f]}
                          onChange={(e) => set(r.userId, { [f]: e.target.value })}
                          className={num}
                        />
                      </td>
                    ))}
                  </tr>
                ))}
            </tbody>
          </table>
        </div>
      ))}

      {error && (
        <p role="alert" className="text-sm text-fu-negative">
          {error}
        </p>
      )}
      <div className="flex justify-end gap-2">
        <Button variant="ghost" onClick={onCancel}>
          Voltar
        </Button>
        <Button disabled={busy} onClick={() => void submit()}>
          {busy ? 'Salvando…' : submitLabel}
        </Button>
      </div>
    </div>
  )
}

function blank(m: TeamMember, team: 'A' | 'B', initial?: { players: GamePlayer[] }): Row {
  const p = initial?.players.find((x) => x.userId === m.userId)
  return {
    userId: m.userId,
    name: m.name,
    team,
    champion: p?.champion ?? '',
    kills: p ? String(p.kills) : '',
    deaths: p ? String(p.deaths) : '',
    assists: p ? String(p.assists) : '',
    cs: p?.cs != null ? String(p.cs) : '',
    level: p?.level != null ? String(p.level) : '',
  }
}
