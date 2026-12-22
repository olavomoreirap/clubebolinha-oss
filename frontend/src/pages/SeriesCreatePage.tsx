import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Alert, AlertDescription } from '../components/ui/Alert'
import { PlayerPicker, type PickPlayer } from '../components/ui/PlayerPicker'
import { Button } from '../components/ui/Button'
import { RevealTeams, type RevealTeam } from '../components/ui/RevealTeams'
import { Tabs } from '../components/ui/Tabs'
import { api } from '../lib/api'
import { cx } from '../components/ingot/cx'

interface Drawn {
  id: number
  format: number
  teamA: { userId: number; name: string; profileIconId: number | null }[]
  teamB: { userId: number; name: string; profileIconId: number | null }[]
}

type Format = '1' | '3' | '5'

const card = 'flex flex-col gap-3 rounded-[20px] bg-fu-surface p-5 ring-1 ring-inset ring-fu-line'

export function SeriesCreatePage() {
  const navigate = useNavigate()
  const [players, setPlayers] = useState<PickPlayer[] | null>(null)
  const [picked, setPicked] = useState<number[]>([])
  const [format, setFormat] = useState<Format>('5')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [drawn, setDrawn] = useState<Drawn | null>(null)
  const [revealed, setRevealed] = useState(false)

  useEffect(() => {
    api<PickPlayer[]>('/api/players')
      .then(setPlayers)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : 'Não consegui carregar os jogadores.'))
  }, [])

  const toggle = (id: number) =>
    setPicked((cur) => (cur.includes(id) ? cur.filter((x) => x !== id) : cur.length >= 10 ? cur : [...cur, id]))

  const submit = async () => {
    setBusy(true)
    setError(null)
    try {
      const created = await api<{ id: number }>('/api/series', {
        method: 'POST',
        body: { format: Number(format), playerIds: picked },
      })
      setDrawn(await api<Drawn>(`/api/series/${created.id}`))
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Não consegui criar a série.')
      setBusy(false)
    }
  }

  if (drawn) {
    const teams: RevealTeam[] = [
      { key: 'A', title: 'Time A', members: drawn.teamA.map((m) => ({ key: m.userId, name: m.name, iconId: m.profileIconId })) },
      { key: 'B', title: 'Time B', members: drawn.teamB.map((m) => ({ key: m.userId, name: m.name, iconId: m.profileIconId })) },
    ]
    return (
      <div className="flex max-w-3xl flex-col gap-4 p-4 sm:p-5">
        <section className={card} aria-live="polite">
          <div className="flex items-baseline justify-between gap-2">
            <h2 className="text-base font-normal text-fu-ink">Times sorteados</h2>
            <span className="text-sm text-fu-muted">Série #{drawn.id} · MD{drawn.format}</span>
          </div>
          <RevealTeams teams={teams} onDone={() => setRevealed(true)} />
          <p className="text-xs text-fu-muted">Os times ficam fixos até a série acabar.</p>
          <div className="flex gap-2">
            <Button
              variant="primary"
              disabled={!revealed}
              onClick={() => navigate(`/series/${drawn.id}`, { replace: true })}
            >
              Abrir série
            </Button>
          </div>
        </section>
      </div>
    )
  }

  return (
    <div className="flex max-w-3xl flex-col gap-4 p-4 sm:p-5">
      <section className={card}>
        <h2 className="text-base font-normal text-fu-ink">Formato</h2>
        <div>
          <Tabs
            label="Formato da série"
            value={format}
            onChange={setFormat}
            items={[
              { value: '1', label: 'MD1' },
              { value: '3', label: 'MD3' },
              { value: '5', label: 'MD5' },
            ]}
          />
        </div>
        <p className="text-xs text-fu-muted">Os times são sorteados ao acaso e ficam fixos até a série acabar.</p>
      </section>

      <section className={card}>
        <div className="flex items-center justify-between gap-2">
          <h2 className="text-base font-normal text-fu-ink">Jogadores</h2>
          <span className={cx('text-sm tabular-nums', picked.length === 10 ? 'text-fu-positive-text' : 'text-fu-muted')}>
            {picked.length} de 10
          </span>
        </div>
        {players && players.length < 10 && (
          <Alert variant="warning">
            <AlertDescription>
              Só {players.length} {players.length === 1 ? 'jogador tem' : 'jogadores têm'} Riot ID vinculado. Precisa de 10.
            </AlertDescription>
          </Alert>
        )}
        {(players || !error) && <PlayerPicker players={players} picked={picked} max={10} onToggle={toggle} />}
        {error && (
          <Alert variant="destructive">
            <AlertDescription>{error}</AlertDescription>
          </Alert>
        )}
        <div className="flex gap-2">
          <Button variant="primary" disabled={busy || picked.length !== 10} onClick={() => void submit()}>
            {busy ? 'Sorteando…' : 'Sortear times'}
          </Button>
          <Button variant="ghost" onClick={() => navigate('/series')}>
            Voltar
          </Button>
        </div>
      </section>
    </div>
  )
}
