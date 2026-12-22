import { useEffect, useRef } from 'react'
import { useLocation } from 'react-router-dom'

/** Depois que os dados chegam, rola até o alvo do endereço (#jogo-2) e destaca por um instante. Sem alvo, nada. */
export function useHashTarget(ready: boolean) {
  const { hash, key } = useLocation()
  const done = useRef<string | null>(null)
  useEffect(() => {
    if (!ready || !hash || done.current === key) return
    done.current = key
    const el = document.getElementById(hash.slice(1))
    if (!el) return
    const reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches
    el.scrollIntoView({ behavior: reduced ? 'auto' : 'smooth', block: 'start' })
    el.classList.add('hash-hit')
    window.setTimeout(() => el.classList.remove('hash-hit'), 2400)
  }, [ready, hash, key])
}
