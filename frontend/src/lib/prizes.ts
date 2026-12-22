export const n1 = (v: number) => v.toLocaleString('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 })
export const n2 = (v: number) => v.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
export const int = (v: number) => v.toLocaleString('pt-BR', { maximumFractionDigits: 0 })

export interface PrizeLike {
  value: number
  unit: string
  detail?: string | null
}

/** Unidades no singular, para quando o valor é 1. */
const ONE: Record<string, string> = {
  mortes: 'morte',
  'derrotas seguidas': 'derrota seguida',
  'vezes em 1º': 'vez em 1º',
  'vezes em 2º': 'vez em 2º',
  'vitórias carregando': 'vitória carregando',
  'séries perdidas': 'série perdida',
  'vezes culpado': 'vez culpado',
}

/** Médias (uma casa decimal): a unidade já traz o "/jogo". */
const AVERAGES = new Set(['assist./jogo', 'mortes/jogo'])

/** Número, casas decimais e sufixo do prêmio (sufixo no singular quando o valor é 1). */
export function prizeParts(p: PrizeLike): { num: number; digits: number; suffix: string } {
  if (p.unit === 'KDA') return { num: p.value, digits: 2, suffix: '' }
  if (p.unit === '% de vitória') return { num: p.value, digits: 1, suffix: '%' }
  if (p.unit === '% de participação') return { num: p.value, digits: 0, suffix: '% de participação' }
  if (AVERAGES.has(p.unit)) return { num: p.value, digits: 1, suffix: ` ${p.unit}` }
  return { num: p.value, digits: 0, suffix: ` ${p.value === 1 ? (ONE[p.unit] ?? p.unit) : p.unit}` }
}

/** Valor do prêmio com a unidade no singular quando for 1. */
export function prizeValue(p: PrizeLike): string {
  const { num, digits, suffix } = prizeParts(p)
  return `${num.toLocaleString('pt-BR', { minimumFractionDigits: digits, maximumFractionDigits: digits })}${suffix}`
}

/** Detalhe do prêmio, sem repetir o que o valor já diz (ex.: "10% de participação"). */
export function prizeDetail(p: PrizeLike): string | null {
  return p.detail && p.detail !== prizeValue(p) ? p.detail : null
}
