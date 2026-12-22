/*
 * Recriado do EaseUI (https://github.com/rjcuff/easeui), sem pacote novo.
 * MIT License, Copyright (c) 2026 Ryan Cuff, Portions copyright (c) 2026 Saurabh Chauhan
 * Licença completa em ./LICENSES.md
 */
import { useEffect, useLayoutEffect, useRef, useState, useSyncExternalStore, type ReactNode } from 'react'
import { CheckIcon, CircleAlertIcon, CloseIcon } from './uiIcons'

type ToastKind = 'default' | 'success' | 'error'

export interface ToastItem {
  id: number
  kind: ToastKind
  title: ReactNode
  description?: ReactNode
  action?: { label: string; onClick: () => void }
  duration: number
}

type Options = { description?: ReactNode; action?: { label: string; onClick: () => void }; duration?: number }

let items: ToastItem[] = []
let nextId = 1
const listeners = new Set<() => void>()
const emit = () => listeners.forEach((l) => l())

/** Tempo de leitura: base de 3 s mais ~280 ms por palavra, entre 4 e 9 s. */
function readingTime(title: ReactNode, description?: ReactNode): number {
  const words = [title, description].filter((x): x is string => typeof x === 'string').join(' ').split(/\s+/).filter(Boolean).length
  return Math.min(9000, Math.max(4000, 3000 + words * 280))
}

function push(kind: ToastKind, title: ReactNode, o: Options = {}): number {
  const id = nextId++
  const item: ToastItem = {
    id,
    kind,
    title,
    duration: o.duration ?? readingTime(title, o.description),
    ...(o.description !== undefined ? { description: o.description } : {}),
    ...(o.action ? { action: o.action } : {}),
  }
  items = [...items, item].slice(-5)
  emit()
  return id
}

export const toast = Object.assign((title: ReactNode, o?: Options) => push('default', title, o), {
  success: (title: ReactNode, o?: Options) => push('success', title, o),
  error: (title: ReactNode, o?: Options) => push('error', title, o),
  dismiss: (id?: number) => {
    items = id === undefined ? [] : items.filter((t) => t.id !== id)
    emit()
  },
})

const subscribe = (l: () => void) => {
  listeners.add(l)
  return () => void listeners.delete(l)
}
const snapshot = () => items

const reduced = () => typeof window !== 'undefined' && window.matchMedia('(prefers-reduced-motion: reduce)').matches
const GAP = 8
const PEEK = 10

function ToastCard({ t, depth, offset, expanded, paused, onHeight }: {
  t: ToastItem
  depth: number
  offset: number
  expanded: boolean
  paused: boolean
  onHeight: (id: number, h: number) => void
}) {
  const ref = useRef<HTMLLIElement>(null)
  const [shown, setShown] = useState(false)
  useLayoutEffect(() => {
    if (ref.current) onHeight(t.id, ref.current.offsetHeight)
  }, [t, onHeight])
  useEffect(() => {
    const r = requestAnimationFrame(() => setShown(true))
    return () => cancelAnimationFrame(r)
  }, [])
  // Timer de fechar: pausa com o mouse em cima (guarda o tempo que sobrou).
  const left = useRef(t.duration)
  const since = useRef(0)
  useEffect(() => {
    if (paused) return
    since.current = performance.now()
    const timer = window.setTimeout(() => toast.dismiss(t.id), left.current)
    return () => {
      window.clearTimeout(timer)
      left.current -= performance.now() - since.current
    }
  }, [paused, t.id])

  const y = expanded ? -offset : -depth * PEEK
  const scale = expanded ? 1 : 1 - depth * 0.04
  const hidden = !shown && !reduced()
  return (
    <li
      ref={ref}
      role="status"
      data-inert={depth > 0 && !expanded}
      className="ui-toast"
      style={{
        zIndex: 100 - depth,
        opacity: hidden ? 0 : depth > 2 ? 0 : 1,
        transform: `translateY(${hidden ? 16 : y}px) scale(${scale})`,
        transition: reduced() ? 'none' : 'transform 250ms var(--ease-out), opacity 200ms var(--ease-out)',
      }}
    >
      <div className="ui-toast-body" data-faded={depth > 0 && !expanded}>
        {t.kind === 'success' && <CheckIcon className="ui-toast-icon ui-toast-success" />}
        {t.kind === 'error' && <CircleAlertIcon className="ui-toast-icon ui-toast-error" />}
        <div className="ui-toast-text">
          <p className="ui-toast-title">{t.title}</p>
          {t.description && <p className="ui-toast-desc">{t.description}</p>}
        </div>
        {t.action && (
          <button
            type="button"
            className="ui-toast-action"
            onClick={() => {
              t.action?.onClick()
              toast.dismiss(t.id)
            }}
          >
            {t.action.label}
          </button>
        )}
        <button type="button" aria-label="Fechar aviso" className="ui-toast-close" onClick={() => toast.dismiss(t.id)}>
          <CloseIcon />
        </button>
      </div>
    </li>
  )
}

/** Monte uma vez no app. Pilha no canto; passar o mouse abre a pilha e pausa os timers. */
export function Toaster() {
  const list = useSyncExternalStore(subscribe, snapshot, snapshot)
  const [hover, setHover] = useState(false)
  const [heights, setHeights] = useState<Record<number, number>>({})
  const setH = useRef((id: number, h: number) => setHeights((p) => (p[id] === h ? p : { ...p, [id]: h }))).current

  const ordered = [...list].reverse() // 0 = mais novo
  let acc = 0
  const offsets = ordered.map((t) => {
    const o = acc
    acc += (heights[t.id] ?? 56) + GAP
    return o
  })
  return (
    <ol
      aria-label="Avisos"
      className="lib-easeui ui-toaster"
      data-empty={list.length === 0}
      onMouseEnter={() => setHover(true)}
      onMouseLeave={() => setHover(false)}
    >
      {ordered.map((t, i) => (
        <ToastCard key={t.id} t={t} depth={i} offset={offsets[i] ?? 0} expanded={hover} paused={hover} onHeight={setH} />
      ))}
    </ol>
  )
}
