/*
 * Recriado do EaseUI (https://github.com/rjcuff/easeui), sem pacote novo.
 * MIT License, Copyright (c) 2026 Ryan Cuff, Portions copyright (c) 2026 Saurabh Chauhan
 * Licença completa em ./LICENSES.md
 */
import type { HTMLAttributes, ReactNode } from 'react'
import { cx } from '../ingot/cx'
import { CircleAlertIcon, CircleCheckIcon, InfoIcon, TriangleAlertIcon } from './uiIcons'

export type AlertVariant = 'default' | 'success' | 'warning' | 'destructive'

const ICON = {
  default: InfoIcon,
  success: CircleCheckIcon,
  warning: TriangleAlertIcon,
  destructive: CircleAlertIcon,
} as const

export function Alert({
  variant = 'default',
  className,
  children,
  ...rest
}: HTMLAttributes<HTMLDivElement> & { variant?: AlertVariant }) {
  const Icon = ICON[variant]
  return (
    <div role="alert" className={cx('lib-easeui ui-alert', variant !== 'default' && `ui-alert-${variant}`, className)} {...rest}>
      <Icon width={16} height={16} />
      <div className="min-w-0 flex-1">{children}</div>
    </div>
  )
}

export function AlertTitle({ children }: { children: ReactNode }) {
  return <p className="ui-alert-title">{children}</p>
}

export function AlertDescription({ children }: { children: ReactNode }) {
  return <p className="ui-alert-desc">{children}</p>
}
