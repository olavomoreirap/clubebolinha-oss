/*
 * Recriado do EaseUI (https://github.com/rjcuff/easeui), sem pacote novo.
 * MIT License, Copyright (c) 2026 Ryan Cuff, Portions copyright (c) 2026 Saurabh Chauhan
 * Licença completa em ./LICENSES.md
 */
import type { ReactNode } from 'react'
import { cx } from '../ingot/cx'

export interface InsightCardTrend {
  /** Número sem sinal: a direção diz se subiu ou desceu. */
  value: number
  direction: 'up' | 'down'
  /** Sufixo do número, "%" no original. */
  unit?: string
}

export interface InsightCardProps {
  label: string
  /** O número grande. Passe um NumberTicker para ele rolar quando mudar. */
  value: ReactNode
  trend?: InsightCardTrend
  icon?: ReactNode
  /** Linha de apoio abaixo do número (adição do app). */
  hint?: ReactNode
  className?: string
}

const arrow = {
  viewBox: '0 0 24 24',
  width: 12,
  height: 12,
  fill: 'none',
  stroke: 'currentColor',
  strokeWidth: 2,
  strokeLinecap: 'round',
  strokeLinejoin: 'round',
  'aria-hidden': true,
} as const

/** Cartão de número: rótulo, valor grande e uma pílula de tendência opcional. */
export function InsightCard({ label, value, trend, icon, hint, className }: InsightCardProps) {
  return (
    <div className={cx('lib-easeui ui-insight', className)}>
      <div className="ui-insight-head">
        <span className="ui-insight-label">{label}</span>
        {icon ? (
          <span aria-hidden="true" className="ui-insight-icon">
            {icon}
          </span>
        ) : null}
      </div>
      <div className="ui-insight-body">
        <span className="ui-insight-value">{value}</span>
        {trend ? (
          <span className={cx('ui-insight-trend', trend.direction === 'up' ? 'ui-insight-up' : 'ui-insight-down')}>
            {trend.direction === 'up' ? (
              <svg {...arrow}>
                <path d="M7 17 17 7M8 7h9v9" />
              </svg>
            ) : (
              <svg {...arrow}>
                <path d="M7 7l10 10M17 8v9H8" />
              </svg>
            )}
            {trend.value}
            {trend.unit ?? '%'}
          </span>
        ) : null}
      </div>
      {hint ? <div className="ui-insight-hint">{hint}</div> : null}
    </div>
  )
}
