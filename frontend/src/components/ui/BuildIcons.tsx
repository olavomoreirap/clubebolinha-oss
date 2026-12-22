import { useState } from 'react'
import { championIcon, itemIcon, useCatalog } from '../../lib/ddragon'
import { cx } from '../ingot/cx'

export interface ItemSlot {
  id: number
  count: number
}

/** Quadradinho genérico: id sem imagem no Data Dragon, imagem que não carregou ou Data Dragon fora do ar. */
function Generic({ size, title, bare }: { size: string; title: string; bare?: boolean }) {
  return (
    <span
      role="img"
      aria-label={title}
      {...(bare ? {} : { title })}
      className={cx(
        size,
        'inline-flex shrink-0 items-center justify-center rounded-md bg-fu-sunken text-xs text-fu-faint ring-1 ring-inset ring-fu-line',
      )}
    >
      ?
    </span>
  )
}

function Icon({
  src,
  title,
  size,
  round,
  bare,
}: {
  src: string | null
  title: string
  size: string
  round?: boolean
  /** Sem `title` nativo: quem usa já mostra o próprio tooltip. */
  bare?: boolean
}) {
  const [broken, setBroken] = useState(false)
  if (!src || broken) return <Generic size={size} title={title} {...(bare ? { bare } : {})} />
  return (
    <img
      src={src}
      alt={title}
      {...(bare ? {} : { title })}
      loading="lazy"
      onError={() => setBroken(true)}
      className={cx(size, 'shrink-0 bg-fu-sunken ring-1 ring-inset ring-fu-line', round ? 'rounded-full' : 'rounded-md')}
    />
  )
}

/** Retrato do campeão; o nome em pt_BR vai no title. `version` é a do jogo (cai na atual se o jogo não tiver). */
export function ChampionIcon({
  championId,
  name,
  version,
  size = 'size-8',
  bare,
}: {
  championId: string | null
  name: string
  version: string | null
  size?: string
  bare?: boolean
}) {
  const catalog = useCatalog()
  const v = version ?? catalog?.version ?? null
  const label = (championId && catalog?.champions[championId]) || name
  return <Icon src={v && championId ? championIcon(v, championId) : null} title={label} size={size} {...(bare ? { bare } : {})} />
}

/** Fileira fixa de 7 slots: item (com ×N quando passa de 1), ou quadradinho apagado se o slot está vazio. */
export function ItemRow({ items, version }: { items: (ItemSlot | null)[]; version: string | null }) {
  const catalog = useCatalog()
  const v = version ?? catalog?.version ?? null
  const slots = Array.from({ length: 7 }, (_, i) => items[i] ?? null)
  return (
    <span className="inline-flex items-center gap-1">
      {slots.map((it, i) => {
        if (!it) {
          return <span key={i} aria-hidden className="size-6 shrink-0 rounded-md bg-fu-sunken/60 ring-1 ring-inset ring-fu-line" />
        }
        const known = catalog?.items[String(it.id)]
        const title = (known ?? `Item ${it.id}`) + (it.count > 1 ? ` ×${it.count}` : '')
        return (
          <span key={i} className="relative inline-flex">
            <Icon src={known && v ? itemIcon(v, it.id) : null} title={title} size="size-6" />
            {it.count > 1 && (
              <span className="absolute -bottom-1 -right-1 rounded bg-fu-ink px-1 text-[10px] leading-3 text-fu-surface">
                {it.count}
              </span>
            )}
          </span>
        )
      })}
    </span>
  )
}
