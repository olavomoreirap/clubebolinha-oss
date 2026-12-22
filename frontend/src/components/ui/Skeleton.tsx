/*
 * Recriado do EaseUI (https://github.com/rjcuff/easeui), sem pacote novo.
 * MIT License, Copyright (c) 2026 Ryan Cuff, Portions copyright (c) 2026 Saurabh Chauhan
 * Licença completa em ./LICENSES.md
 */
import { useEffect, useRef, type CSSProperties } from 'react'
import { cx } from '../ingot/cx'

/**
 * Esqueleto de carregamento. O brilho usa background-attachment: fixed, então todos os
 * esqueletos da tela mostram o mesmo brilho alinhado. A animação é da Web Animations API
 * e não roda com "reduzir movimento". É o único movimento contínuo do app, e só dura
 * enquanto a tela carrega.
 */
export function Skeleton({ className, style }: { className?: string; style?: CSSProperties }) {
  const ref = useRef<HTMLSpanElement>(null)
  useEffect(() => {
    const el = ref.current
    if (!el || window.matchMedia('(prefers-reduced-motion: reduce)').matches) return
    const anim = el.animate([{ backgroundPositionX: '-50vw' }, { backgroundPositionX: '100vw' }], {
      duration: 1600,
      iterations: Infinity,
      easing: 'cubic-bezier(0.23, 1, 0.32, 1)',
    })
    return () => anim.cancel()
  }, [])
  return <span ref={ref} aria-hidden className={cx('lib-easeui ui-skeleton', className)} style={style} />
}
