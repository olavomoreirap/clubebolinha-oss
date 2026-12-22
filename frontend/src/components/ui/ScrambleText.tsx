/*
 * Recriado do EaseUI (https://github.com/rjcuff/easeui), variante `scramble` de Text Animation, sem pacote novo.
 * MIT License, Copyright (c) 2026 Ryan Cuff, Portions copyright (c) 2026 Saurabh Chauhan
 * Licença completa em ./LICENSES.md
 */
import { useEffect, useRef, useState } from 'react'
import { cx } from '../ingot/cx'

const GLYPHS = 'abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ'
const SWAP_EVERY_MS = 45

const noise = () => GLYPHS[Math.floor(Math.random() * GLYPHS.length)] ?? 'x'
const prefersReducedMotion = () => window.matchMedia('(prefers-reduced-motion: reduce)').matches
const mask = (text: string) => [...text].map((c) => (c === ' ' ? ' ' : '•')).join('')

/**
 * Nome que embaralha e assenta da esquerda para a direita (usado no sorteio).
 * - `play` false: mostra bolinhas do mesmo tamanho (ainda não sorteado).
 * - `duration` em ms (use até 900 por time); `delay` escalona nomes do mesmo time.
 * - O nome real fica num `sr-only` desde o início; o texto animado é `aria-hidden`.
 * - Com "reduzir movimento", mostra o nome na hora e chama `onDone`.
 * Só aparece no sorteio: é raro, então a animação vale. Nada em loop: termina sozinho.
 */
export function ScrambleText({
  text,
  play = true,
  duration = 600,
  delay = 0,
  onDone,
  className,
}: {
  text: string
  play?: boolean
  duration?: number
  delay?: number
  onDone?: () => void
  className?: string
}) {
  const [shown, setShown] = useState(() => (play && prefersReducedMotion() ? text : mask(text)))
  const doneRef = useRef(onDone)
  doneRef.current = onDone

  useEffect(() => {
    if (!play) {
      setShown(mask(text))
      return
    }
    if (prefersReducedMotion() || duration <= 0) {
      setShown(text)
      doneRef.current?.()
      return
    }
    const chars = [...text]
    let raf = 0
    let began = 0
    let lastSwap = 0
    let current = chars.map((c) => (c === ' ' ? ' ' : noise()))
    const timer = window.setTimeout(() => {
      began = performance.now()
      const tick = (now: number) => {
        const p = Math.min(1, (now - began) / duration)
        if (p >= 1) {
          setShown(text)
          doneRef.current?.()
          return
        }
        const settled = Math.floor(chars.length * p)
        if (now - lastSwap >= SWAP_EVERY_MS) {
          lastSwap = now
          current = chars.map((c, i) => (c === ' ' ? ' ' : i < settled ? c : noise()))
        } else {
          current = chars.map((c, i) => (i < settled ? c : (current[i] ?? c)))
        }
        setShown(current.join(''))
        raf = requestAnimationFrame(tick)
      }
      raf = requestAnimationFrame(tick)
    }, delay)
    return () => {
      window.clearTimeout(timer)
      cancelAnimationFrame(raf)
    }
  }, [text, play, duration, delay])

  return (
    <span className={cx('lib-easeui ui-scramble', className)}>
      <span className="sr-only">{text}</span>
      <span aria-hidden data-settled={shown === text}>
        {shown}
      </span>
    </span>
  )
}
