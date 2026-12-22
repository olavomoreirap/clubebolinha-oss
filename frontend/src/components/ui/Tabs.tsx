/*
 * Recriado do beUI (https://github.com/starc007/ui-components), sem pacote novo.
 * MIT License, Copyright (c) 2026 Saurabh Chauhan
 * Licença completa em ./LICENSES.md
 */
import { useCallback, useLayoutEffect, useRef, useState, type KeyboardEvent, type ReactNode } from 'react'
import { cx } from '../ingot/cx'

export type TabsVariant = 'pill' | 'underline' | 'segment'

export interface TabItem<T extends string> {
  value: T
  label: ReactNode
  count?: number
  disabled?: boolean
}

export interface TabsProps<T extends string> {
  items: TabItem<T>[]
  value: T
  onChange: (value: T) => void
  variant?: TabsVariant
  /** Nome do grupo para leitores de tela. */
  label: string
  className?: string
}

/**
 * Abas com indicador que desliza (CSS), setas/Home/End no teclado e rolagem horizontal
 * quando não cabe. Sem biblioteca de animação: o indicador é um elemento que muda de
 * transform/largura. Fica de fora a seta de rolagem do original.
 */
export function Tabs<T extends string>({ items, value, onChange, variant = 'segment', label, className }: TabsProps<T>) {
  const listRef = useRef<HTMLDivElement>(null)
  const [box, setBox] = useState<{ x: number; y: number; w: number; h: number } | null>(null)
  const [instant, setInstant] = useState(true)

  const measure = useCallback(() => {
    const list = listRef.current
    const el = list?.querySelector<HTMLElement>('[aria-selected="true"]')
    if (!el) return
    setBox({ x: el.offsetLeft, y: el.offsetTop, w: el.offsetWidth, h: el.offsetHeight })
  }, [])

  useLayoutEffect(() => {
    measure()
    const list = listRef.current
    if (!list) return
    const selected = list.querySelector<HTMLElement>('[aria-selected="true"]')
    selected?.scrollIntoView({ block: 'nearest', inline: 'nearest' })
    const ro = new ResizeObserver(measure)
    ro.observe(list)
    const raf = requestAnimationFrame(() => setInstant(false))
    return () => {
      ro.disconnect()
      cancelAnimationFrame(raf)
    }
  }, [value, items, measure])

  const onKeyDown = (e: KeyboardEvent<HTMLDivElement>) => {
    const enabled = items.filter((i) => !i.disabled)
    const idx = enabled.findIndex((i) => i.value === value)
    let next: TabItem<T> | undefined
    if (e.key === 'ArrowRight' || e.key === 'ArrowDown') next = enabled[(idx + 1) % enabled.length]
    else if (e.key === 'ArrowLeft' || e.key === 'ArrowUp') next = enabled[(idx - 1 + enabled.length) % enabled.length]
    else if (e.key === 'Home') next = enabled[0]
    else if (e.key === 'End') next = enabled[enabled.length - 1]
    if (!next) return
    e.preventDefault()
    onChange(next.value)
    requestAnimationFrame(() => listRef.current?.querySelector<HTMLElement>('[aria-selected="true"]')?.focus())
  }

  return (
    <div className={cx('lib-beui ui-tabs', className)}>
      <div className="ui-tabs-viewport">
        <div ref={listRef} role="tablist" aria-label={label} onKeyDown={onKeyDown} className={cx('ui-tablist', `ui-tablist-${variant}`)}>
          {box && (
            <span
              aria-hidden
              data-instant={instant}
              className="ui-tab-indicator"
              style={
                variant === 'underline'
                  ? { width: box.w, transform: `translateX(${box.x}px)` }
                  : { width: box.w, height: box.h, transform: `translate(${box.x}px, ${box.y}px)` }
              }
            />
          )}
          {items.map((it) => {
            const selected = it.value === value
            return (
              <button
                key={it.value}
                type="button"
                role="tab"
                aria-selected={selected}
                tabIndex={selected ? 0 : -1}
                disabled={it.disabled}
                onClick={() => onChange(it.value)}
                className="ui-tab"
              >
                {it.label}
                {it.count !== undefined && <span className="ui-tab-count">{it.count}</span>}
              </button>
            )
          })}
        </div>
      </div>
    </div>
  )
}

export function TabPanel({ children }: { children: ReactNode }) {
  return (
    <div role="tabpanel" tabIndex={0} className="lib-beui ui-tabpanel">
      {children}
    </div>
  )
}
