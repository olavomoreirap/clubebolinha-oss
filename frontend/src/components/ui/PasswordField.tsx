/*
 * Recriado do beUI Signup Form (https://github.com/starc007/ui-components), sem pacote novo.
 * MIT License, Copyright (c) 2026 Saurabh Chauhan
 * Licença completa em ./LICENSES.md
 */
import { useId, useState, type InputHTMLAttributes } from 'react'
import { cx } from '../ingot/cx'
import { PASSWORD_RULES, passedRules } from '../../lib/password'
import { CheckIcon, EyeIcon, EyeOffIcon } from './uiIcons'

const LEVELS = ['Muito curta', 'Fraca', 'Média', 'Boa', 'Forte'] as const

/** Campo de senha com revelar, medidor e a lista de regras que vai marcando ao vivo. */
export function PasswordField({
  label,
  value,
  showRules = false,
  className,
  ...rest
}: Omit<InputHTMLAttributes<HTMLInputElement>, 'value' | 'type'> & { label: string; value: string; showRules?: boolean }) {
  const id = useId()
  const [reveal, setReveal] = useState(false)
  const done = passedRules(value)
  const level = value ? Math.max(0, done - 1) : 0
  return (
    <div className={cx('flex flex-col gap-1.5', className)}>
      <label htmlFor={id} className="text-sm text-fu-ink">
        {label}
      </label>
      <div className="relative">
        <input
          id={id}
          type={reveal ? 'text' : 'password'}
          value={value}
          className="h-10 w-full rounded-[10px] bg-fu-surface pr-10 pl-3 text-sm text-fu-ink ring-1 ring-inset ring-fu-line outline-none placeholder:text-fu-faint focus:ring-2 focus:ring-fu-accent"
          {...rest}
        />
        <button
          type="button"
          aria-label={reveal ? 'Esconder senha' : 'Mostrar senha'}
          aria-pressed={reveal}
          onClick={() => setReveal((r) => !r)}
          className="absolute inset-y-0 right-0 flex w-10 cursor-pointer items-center justify-center rounded-r-[10px] text-fu-muted outline-none hover:text-fu-ink focus-visible:text-fu-ink focus-visible:ring-2 focus-visible:ring-fu-accent"
        >
          {reveal ? <EyeOffIcon width={16} height={16} /> : <EyeIcon width={16} height={16} />}
        </button>
      </div>
      {showRules && (
        <>
          <div className="mt-1 flex items-center gap-2" aria-live="polite">
            <div className="flex flex-1 gap-1" aria-hidden>
              {PASSWORD_RULES.map((r, i) => (
                <span key={r.key} className="ui-pw-seg" data-on={value !== '' && i < done} data-level={level} />
              ))}
            </div>
            <span className="w-20 text-right text-xs text-fu-muted">{value ? LEVELS[level] : ''}</span>
          </div>
          <ul className="grid gap-1 sm:grid-cols-2" aria-label="Regras da senha">
            {PASSWORD_RULES.map((r) => {
              const ok = r.test(value)
              return (
                <li key={r.key} data-ok={ok} className="ui-pw-rule">
                  <span aria-hidden className="ui-pw-dot">
                    <CheckIcon width={10} height={10} strokeWidth={3} />
                  </span>
                  <span>{r.label}</span>
                  <span className="sr-only">{ok ? ' (cumprida)' : ' (falta)'}</span>
                </li>
              )
            })}
          </ul>
        </>
      )}
    </div>
  )
}
