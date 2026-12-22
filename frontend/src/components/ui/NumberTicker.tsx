/*
 * Recriado do EaseUI (https://github.com/rjcuff/easeui), sem pacote novo.
 * MIT License, Copyright (c) 2026 Ryan Cuff, Portions copyright (c) 2026 Saurabh Chauhan
 * Licença completa em ./LICENSES.md
 */
import { useEffect, useRef, useState } from 'react'
import { cx } from '../ingot/cx'

/**
 * Número que troca dígito a dígito (odômetro). Só roda quando o valor muda depois de montar;
 * primeira exibição é estática. Cada posição é chaveada pela distância da direita, então
 * trocar 99 por 100 mexe só nos dígitos que mudaram.
 */
export function NumberTicker({
  value,
  locale = 'pt-BR',
  digits,
  className,
}: {
  value: number
  locale?: string
  /** Casas decimais fixas (ex.: 2 para KDA 2,00). Sem isso, usa o padrão do idioma. */
  digits?: number
  className?: string
}) {
  const text = new Intl.NumberFormat(
    locale,
    digits === undefined ? undefined : { minimumFractionDigits: digits, maximumFractionDigits: digits },
  ).format(value)
  const first = useRef(true)
  const [prev, setPrev] = useState(text)
  useEffect(() => {
    first.current = false
  }, [])
  useEffect(() => {
    const t = window.setTimeout(() => setPrev(text), 260)
    return () => window.clearTimeout(t)
  }, [text])
  const chars = [...text]
  const prevChars = [...prev]
  return (
    <span className={cx('lib-easeui ui-ticker', className)} aria-label={text} role="img">
      <span aria-hidden className="ui-ticker-chars">
        {chars.map((ch, i) => {
          const fromRight = chars.length - 1 - i
          const old = prevChars[prevChars.length - 1 - fromRight]
          const changing = !first.current && old !== undefined && old !== ch
          return (
            <span key={fromRight} className="ui-ticker-slot">
              <span className="ui-ticker-ghost">{ch}</span>
              {changing && (
                <span key={`o${old}`} className="ui-ticker-char ui-ticker-out">
                  {old}
                </span>
              )}
              <span key={`n${ch}`} className={cx('ui-ticker-char', changing && 'ui-ticker-in')}>
                {ch}
              </span>
            </span>
          )
        })}
      </span>
    </span>
  )
}
