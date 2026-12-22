import type { ReactNode } from 'react'
import { cx } from '../ingot/cx'
import { Icon, type IconName } from '../ingot/icons'

/** Card de número: rótulo pequeno, valor grande e uma linha de apoio opcional. */
export function StatCard({
  label,
  value,
  hint,
  icon,
  iconNode,
  hintTone = 'muted',
}: {
  label: string
  value: ReactNode
  hint?: ReactNode
  icon?: IconName
  /** Ícone já pronto (SVG próprio); vence `icon`. */
  iconNode?: ReactNode
  hintTone?: 'muted' | 'positive' | 'negative'
}) {
  return (
    <div className="flex min-h-[120px] flex-col justify-between gap-4 border-fu-line bg-fu-surface p-4 sm:border-r">
      <div className="flex items-center gap-2 text-sm text-fu-muted">
        {iconNode ?? (icon && <Icon name={icon} size={16} />)}
        {label}
      </div>
      <div className="flex flex-col gap-1">
        <div className="text-[28px] leading-none font-normal text-fu-ink">{value}</div>
        {hint && (
          <div
            className={cx(
              'text-sm',
              hintTone === 'positive' && 'text-fu-positive-text',
              hintTone === 'negative' && 'text-fu-negative-text',
              hintTone === 'muted' && 'text-fu-muted',
            )}
          >
            {hint}
          </div>
        )}
      </div>
    </div>
  )
}

/** Linha que agrupa vários StatCard com divisórias, como na referência. */
export function StatRow({ children }: { children: ReactNode }) {
  return (
    <div className="grid grid-cols-1 divide-y divide-fu-line overflow-hidden border-b border-fu-line sm:grid-cols-2 sm:divide-y-0 lg:grid-cols-4 [&>*:last-child]:border-r-0">
      {children}
    </div>
  )
}
