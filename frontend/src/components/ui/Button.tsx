import type { ButtonHTMLAttributes } from 'react'
import { cx } from '../ingot/cx'

/** `primary` é a ação principal (azul do clube, no máximo uma por grupo); `ghost` é a secundária, só contorno; `danger` confirma ação sem volta. */
export function Button({
  variant = 'primary',
  className,
  ...rest
}: ButtonHTMLAttributes<HTMLButtonElement> & { variant?: 'primary' | 'ghost' | 'danger' }) {
  return (
    <button
      type="button"
      className={cx(
        'inline-flex h-9 cursor-pointer items-center justify-center gap-1.5 rounded-[10px] px-3.5 text-sm font-medium transition-[transform,background-color,opacity] duration-150 ease-[cubic-bezier(0.23,1,0.32,1)] active:scale-[0.97] focus-visible:outline-2 focus-visible:outline-offset-2 disabled:cursor-not-allowed disabled:opacity-50 disabled:active:scale-100',
        variant === 'primary' &&
          'bg-fu-primary text-white shadow-fu-button outline-fu-primary enabled:hover:bg-fu-primary-hover',
        variant === 'ghost' && 'text-fu-body outline-fu-primary ring-1 ring-inset ring-fu-line enabled:hover:bg-fu-hover',
        variant === 'danger' &&
          'bg-fu-negative-soft text-fu-negative-text outline-fu-negative ring-1 ring-inset ring-fu-negative enabled:hover:brightness-95',
        className,
      )}
      {...rest}
    />
  )
}
