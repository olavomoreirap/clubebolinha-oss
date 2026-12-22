import { useEffect, useRef, useState, type FormEvent } from 'react'
import { api } from '../../lib/api'
import { cx } from '../ingot/cx'
import { PlayerAvatar } from './Avatar'
import { Button } from './Button'
import { GoatHead } from './PrizeIcons'
import { toast } from './Toast'

interface Person {
  userId: number
  name: string
  profileIconId: number | null
}

export interface Bode {
  id: number
  open: boolean
  closesAt: string
  voted: number
  voters: number
  canVote: boolean
  candidates: Person[]
  myVote: number | null
  results: (Person & { votes: number })[] | null
  bodes: number[] | null
}

const deadline = (iso: string) => {
  const d = new Date(iso)
  const day = d.toLocaleDateString('pt-BR', { day: '2-digit', month: '2-digit' })
  return `${day} às ${d.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })}`
}

const POLL_MS = 5_000
const IDLE_MS = 10 * 60_000

/**
 * Enquanto a votação está aberta, consulta a cada 5s com a aba visível. Sem mudança por 10 min, para até a
 * pessoa voltar à aba ou mexer na página (para não manter servidor e banco acordados à toa).
 */
function useLiveBode(loaded: Bode, onChange: () => Promise<void>) {
  const [bode, setBode] = useState(loaded)
  const [seen, setSeen] = useState(loaded)
  if (seen !== loaded) {
    // a página recarregou: os dados dela valem mais
    setSeen(loaded)
    setBode(loaded)
  }
  // muda a cada voto enviado: resposta de consulta pedida antes disso é velha e vai fora
  const epoch = useRef(0)
  const reload = useRef(onChange)
  const last = useRef('')
  useEffect(() => {
    reload.current = onChange
    last.current = JSON.stringify(bode)
  })

  const { id, open } = bode
  useEffect(() => {
    if (!open) return
    let timer: number | undefined
    let run = 0
    let running = false
    let done = false
    let changedAt = Date.now()

    const stop = () => {
      run++
      running = false
      window.clearTimeout(timer)
    }
    const tick = async (mine: number) => {
      const at = epoch.current
      try {
        const next = await api<Bode>(`/api/bode/${id}`)
        if (mine !== run) return
        if (at === epoch.current) {
          if (JSON.stringify(next) !== last.current) changedAt = Date.now()
          setBode(next)
          if (!next.open) {
            done = true
            stop()
            void reload.current()
            return
          }
        }
      } catch {
        // falhou: tenta na próxima
        if (mine !== run) return
      }
      if (Date.now() - changedAt >= IDLE_MS) stop()
      else timer = window.setTimeout(() => void tick(mine), POLL_MS)
    }
    const start = (now: boolean) => {
      stop()
      if (done || document.hidden) return
      running = true
      changedAt = Date.now()
      const mine = run
      if (now) void tick(mine)
      else timer = window.setTimeout(() => void tick(mine), POLL_MS)
    }
    const onVisibility = () => (document.hidden ? stop() : start(true))
    const onActivity = () => {
      if (!running) start(true)
    }
    const activity = ['pointerdown', 'pointermove', 'keydown', 'scroll'] as const

    document.addEventListener('visibilitychange', onVisibility)
    activity.forEach((e) => window.addEventListener(e, onActivity, { passive: true, capture: true }))
    start(false)
    return () => {
      done = true
      stop()
      document.removeEventListener('visibilitychange', onVisibility)
      activity.forEach((e) => window.removeEventListener(e, onActivity, { capture: true }))
    }
  }, [id, open])

  return { bode, discardPolls: () => void epoch.current++ }
}

/** Votação do bode expiatório, a mesma na série e na partida de Arena (`compact` = versão menor). */
export function BodeBlock({ bode: loaded, onChange, compact, className }: { bode: Bode; onChange: () => Promise<void>; compact?: boolean; className?: string }) {
  const { bode, discardPolls } = useLiveBode(loaded, onChange)
  const [picked, setPicked] = useState<number | null>(bode.myVote)
  const [changing, setChanging] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const editing = bode.myVote == null || changing
  // fora de "votando", vale o voto do servidor (pode ter mudado em outra aba)
  const shown = editing ? picked : bode.myVote
  const name = `bode-${bode.id}`
  const Title = compact ? 'h4' : 'h2'

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (picked == null) return
    setBusy(true)
    setError(null)
    discardPolls()
    try {
      await api(`/api/bode/${bode.id}/voto`, { method: 'PUT', body: { userId: picked } })
      toast.success('Voto registrado')
      setChanging(false)
      discardPolls()
      await onChange()
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Não consegui registrar o voto.')
      await onChange()
    } finally {
      setBusy(false)
    }
  }

  return (
    <section aria-label="Bode expiatório" className={cx('flex flex-col gap-3', className)}>
      <Title className={cx('flex items-center gap-2 font-normal text-fu-ink', compact ? 'text-sm' : 'text-base')}>
        <GoatHead className="text-fu-muted" />
        Bode expiatório
      </Title>

      {bode.open && bode.canVote && (
        <form onSubmit={(e) => void submit(e)} className="flex flex-col gap-3">
          <fieldset disabled={!editing || busy} className="flex flex-col gap-2">
            <legend className="mb-2 text-sm text-fu-body">Quem vai levar a culpa?</legend>
            <div className={cx('grid gap-2 sm:grid-cols-2', !compact && 'lg:grid-cols-3')}>
              {bode.candidates.map((c) => (
                <label
                  key={c.userId}
                  className={cx(
                    'flex min-w-0 items-center gap-2 rounded-[10px] px-3 py-2 text-sm text-fu-ink ring-1 ring-inset transition-colors duration-150 ease-[cubic-bezier(0.23,1,0.32,1)]',
                    shown === c.userId ? 'bg-fu-accent-soft ring-fu-accent' : 'ring-fu-line',
                    editing ? 'cursor-pointer' : shown !== c.userId && 'opacity-60',
                  )}
                >
                  <input type="radio" name={name} value={c.userId} checked={shown === c.userId} onChange={() => setPicked(c.userId)} className="accent-fu-accent" />
                  <PlayerAvatar name={c.name} size={24} iconId={c.profileIconId} />
                  <span className="truncate">{c.name}</span>
                </label>
              ))}
            </div>
          </fieldset>
          {error && (
            <p role="alert" className="text-sm text-fu-negative">
              {error}
            </p>
          )}
          <div>
            {editing ? (
              <Button key="votar" type="submit" disabled={picked == null || busy}>
                Votar
              </Button>
            ) : (
              <Button key="trocar" variant="ghost" onClick={() => {
                  setPicked(bode.myVote)
                  setChanging(true)
                }}>
                Trocar voto
              </Button>
            )}
          </div>
        </form>
      )}

      {bode.open && (
        <p className="text-xs text-fu-muted tabular-nums">
          {bode.voted} de {bode.voters} votaram · fecha em {deadline(bode.closesAt)}
        </p>
      )}

      {!bode.open && !bode.bodes?.length && <p className="text-sm text-fu-muted">Ninguém levou a culpa desta vez.</p>}

      {!bode.open && !!bode.bodes?.length && (
        <ul className="flex flex-col gap-1.5">
          {bode.results?.map((r) => {
            const goat = bode.bodes?.includes(r.userId)
            return (
              <li
                key={r.userId}
                className={cx('flex items-center gap-2 rounded-[10px] px-3 py-2 text-sm', goat ? 'bg-fu-accent-soft text-fu-ink' : 'text-fu-body')}
              >
                <PlayerAvatar name={r.name} size={goat && !compact ? 32 : 24} iconId={r.profileIconId} />
                <span className={cx('min-w-0 truncate', goat && 'font-medium')}>{r.name}</span>
                {goat && (
                  <span role="img" aria-label="bode expiatório" className="shrink-0 text-fu-accent-text">
                    <GoatHead />
                  </span>
                )}
                <span className="ml-auto shrink-0 tabular-nums">
                  {r.votes} {r.votes === 1 ? 'voto' : 'votos'}
                </span>
              </li>
            )
          })}
        </ul>
      )}
    </section>
  )
}
