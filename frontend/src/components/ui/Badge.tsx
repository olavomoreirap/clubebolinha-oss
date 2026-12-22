/*
 * Recriado do EaseUI (https://github.com/rjcuff/easeui), sem pacote novo.
 * MIT License, Copyright (c) 2026 Ryan Cuff, Portions copyright (c) 2026 Saurabh Chauhan
 * Licença completa em ./LICENSES.md
 */
import type { HTMLAttributes } from 'react'
import { cx } from '../ingot/cx'

export type BadgeVariant = 'neutral' | 'accent' | 'success' | 'warning' | 'destructive'

export interface BadgeProps extends HTMLAttributes<HTMLSpanElement> {
  variant?: BadgeVariant
  /** Ponto colorido antes do texto (acréscimo do clube). */
  dot?: boolean
}

export function Badge({ variant = 'neutral', dot, className, children, ...rest }: BadgeProps) {
  return (
    <span className={cx('lib-easeui ui-badge', `ui-badge-${variant}`, className)} {...rest}>
      {dot && <span aria-hidden className="ui-badge-dot" />}
      {children}
    </span>
  )
}
