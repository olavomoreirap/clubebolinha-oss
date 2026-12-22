import { useEffect, useState } from 'react'

export type HealthState = 'checking' | 'up' | 'down'

/** Consulta /api/health do back a cada 15 s. */
export function useHealth(intervalMs = 15_000): HealthState {
  const [state, setState] = useState<HealthState>('checking')

  useEffect(() => {
    let alive = true
    const check = async () => {
      try {
        const res = await fetch('/api/health', { cache: 'no-store' })
        const body = (await res.json()) as { status?: string }
        if (alive) setState(res.ok && body.status === 'UP' ? 'up' : 'down')
      } catch {
        if (alive) setState('down')
      }
    }
    void check()
    const id = setInterval(() => void check(), intervalMs)
    return () => {
      alive = false
      clearInterval(id)
    }
  }, [intervalMs])

  return state
}
