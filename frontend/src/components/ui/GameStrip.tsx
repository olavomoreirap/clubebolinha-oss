import { cx } from '../ingot/cx'

/**
 * Barrinhas dos jogos de uma série: uma por jogo da melhor de N. Time 1 (A) em tinta,
 * Time 2 (B) no azul de destaque, jogo que falta em cinza. `labels` troca "Time 1/2" por "Time A/B".
 */
export function GameStrip({
  format,
  results,
  labels = ['Time 1', 'Time 2'],
  thick,
  className,
}: {
  format: number
  results: ('A' | 'B')[]
  labels?: [string, string]
  thick?: boolean
  className?: string
}) {
  const remaining = Math.max(0, format - results.length)
  const cells = Array.from({ length: format }, (_, i) => results[i] ?? null)
  const caption = results.length
    ? `Jogos da série: ${results.map((r) => (r === 'A' ? labels[0] : labels[1])).join(', ')}, faltam ${remaining}`
    : 'Nenhum jogo ainda'
  return (
    <div className={className}>
      <div className="flex gap-1.5" role="img" aria-label={caption}>
        {cells.map((c, i) => (
          <span
            key={i}
            aria-hidden
            className={cx(
              'flex-1 rounded-full',
              thick ? 'h-2' : 'h-1.5',
              c === 'A' && 'bg-fu-ink',
              c === 'B' && 'bg-fu-accent',
              c === null && 'bg-fu-line',
            )}
          />
        ))}
      </div>
      <p className="mt-2 text-xs text-fu-muted">{caption}</p>
    </div>
  )
}
