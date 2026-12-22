import { useId, type InputHTMLAttributes, type ReactNode } from 'react'
import { cx } from '../ingot/cx'

export function TextField({
  label,
  hint,
  action,
  className,
  ...rest
}: InputHTMLAttributes<HTMLInputElement> & { label: string; hint?: string; action?: ReactNode }) {
  const id = useId()
  return (
    <div className={cx('flex flex-col gap-1.5', className)}>
      <div className="flex items-center justify-between gap-2">
        <label htmlFor={id} className="text-sm text-fu-ink">
          {label}
        </label>
        {action}
      </div>
      <input
        id={id}
        className="h-10 w-full rounded-[10px] bg-fu-surface px-3 text-sm text-fu-ink ring-1 ring-inset ring-fu-line outline-none placeholder:text-fu-faint focus:ring-2 focus:ring-fu-accent"
        {...rest}
      />
      {hint && <p className="text-xs text-fu-muted">{hint}</p>}
    </div>
  )
}
