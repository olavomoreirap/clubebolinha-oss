import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Alert, AlertDescription } from '../components/ui/Alert'
import { PlayerPicker, type PickPlayer } from '../components/ui/PlayerPicker'
import { Badge } from '../components/ui/Badge'
import { Button } from '../components/ui/Button'
import { api } from '../lib/api'

const MIN = 4
const MAX = 16

export function ArenaCreatePage() {
  const navigate = useNavigate()
  const [players, setPlayers] = useState<PickPlayer[] | null>(null)
  const [picked, setPicked] = useState<number[]>([])
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    api<PickPlayer[]>('/api/players')
      .then(setPlayers)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : 'Não consegui carregar os jogadores.'))
  }, [])

  const toggle = (id: number) =>
    setPicked((cur) => (cur.includes(id) ? cur.filter((x) => x !== id) : cur.length >= MAX ? cur : [...cur, id]))

  const valid = picked.length >= MIN

  const submit = async () => {
    setBusy(true)
    setError(null)
    try {
      const created = await api<{ id: number }>('/api/arena', { method: 'POST', body: { playerIds: picked } })
      navigate(`/arena/${created.id}`, { replace: true, state: { justCreated: true } })
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Não consegui criar a noite.')
      setBusy(false)
    }
  }

  return (
    <div className="flex max-w-3xl flex-col gap-4 p-4 sm:p-5">
      <section className="flex flex-col gap-4 rounded-[20px] bg-fu-surface p-5 ring-1 ring-inset ring-fu-line">
        <div className="flex items-start justify-between gap-3">
          <div className="flex flex-col gap-1">
            <h2 className="text-base font-normal text-fu-ink">Quem joga hoje</h2>
            <p className="text-xs text-fu-muted">
              De {MIN} a {MAX} jogadores. A cada rodada saem times de 3 (quem sobrar fica no último time), ao acaso. A lista pode mudar entre as rodadas e a noite fecha sozinha em 6 horas.
            </p>
          </div>
          <Badge variant={valid ? 'success' : 'neutral'} className="shrink-0 tabular-nums">
            {picked.length} de {MIN} a {MAX}
          </Badge>
        </div>

        {players && players.length < MIN && (
          <Alert variant="warning">
            <AlertDescription>
              Só {players.length} {players.length === 1 ? 'jogador tem' : 'jogadores têm'} Riot ID vinculado. A noite precisa de {MIN}.
            </AlertDescription>
          </Alert>
        )}

        {(players || !error) && <PlayerPicker players={players} picked={picked} max={MAX} onToggle={toggle} />}

        {error && (
          <Alert variant="destructive">
            <AlertDescription>{error}</AlertDescription>
          </Alert>
        )}
        <div className="flex gap-2">
          <Button variant="primary" disabled={busy || !valid} onClick={() => void submit()}>
            {busy ? 'Sorteando…' : 'Sortear times'}
          </Button>
          <Button variant="ghost" onClick={() => navigate('/arena')}>
            Voltar
          </Button>
        </div>
      </section>
    </div>
  )
}
