import { useState } from 'react'
import { cx } from '../components/ingot/cx'
import { Badge, type BadgeVariant } from '../components/ui/Badge'

export type ArenaStatus = 'ABERTA' | 'ENCERRADA' | 'CANCELADA'

const TONE: Record<ArenaStatus, BadgeVariant> = { ABERTA: 'accent', ENCERRADA: 'success', CANCELADA: 'neutral' }
const LABEL: Record<ArenaStatus, string> = { ABERTA: 'Aberta', ENCERRADA: 'Encerrada', CANCELADA: 'Cancelada' }

export function ArenaStatusBadge({ status }: { status: ArenaStatus }) {
  return <Badge dot variant={TONE[status]}>{LABEL[status]}</Badge>
}

export interface AugmentView {
  id: number
  name: string | null
  icon: string | null
  iconSmall: string | null
  rarity: Rarity | null
}

type Rarity = 'PRATA' | 'OURO' | 'PRISMATICO' | 'ESPECIAL'

const RARITY_LABEL: Record<Rarity, string> = { PRATA: 'Prata', OURO: 'Ouro', PRISMATICO: 'Prismático', ESPECIAL: 'Especial' }

/**
 * Aumento da Arena: o desenho do CommunityDragon (que já vem na cor da raridade) num quadradinho quase preto,
 * igual nos dois temas. Se o ícone grande falhar tenta o pequeno; sem nenhum, um ✦.
 */
export function AugmentIcon({ augment }: { augment: AugmentView | null }) {
  const [failed, setFailed] = useState<string[]>([])
  const shape = 'size-7 shrink-0 rounded-md border md:size-9'
  if (!augment) {
    return <span aria-hidden className={cx(shape, 'border-fu-line/60 bg-fu-sunken/40')} />
  }
  const name = augment.name ?? `Aumento ${augment.id}`
  const title = augment.rarity ? `${name} · ${RARITY_LABEL[augment.rarity]}` : name
  const src = [augment.icon, augment.iconSmall].find((url) => url && !failed.includes(url))
  return (
    <span role="img" aria-label={title} title={title} className={cx(shape, 'inline-flex items-center justify-center border-[#3a3a3f] bg-[#111113]')}>
      {src ? (
        <img src={src} alt="" loading="lazy" onError={() => setFailed((old) => [...old, src])} className="size-full object-contain p-0.5" />
      ) : (
        <span aria-hidden className="text-xs text-slate-300">
          ✦
        </span>
      )}
    </span>
  )
}
