import { cx } from '../ingot/cx'

/**
 * Faixa de resultados V/D, o mesmo componente em /inicio, na série e no perfil.
 * `results`: true = vitória, false = derrota. Com `slots`, completa com quadradinhos vazios.
 */
export function ResultStrip({ results, slots, className }: { results: boolean[]; slots?: number; className?: string }) {
  const empties = Math.max(0, (slots ?? results.length) - results.length)
  const label = results.length
    ? results.map((r) => (r ? 'vitória' : 'derrota')).join(', ')
    : 'sem jogos'
  return (
    <span role="img" aria-label={label} className={cx('lib-easeui ui-result-strip', className)}>
      {results.map((r, i) => (
        <span key={i} aria-hidden className={cx('ui-result', r ? 'ui-result-v' : 'ui-result-d')}>
          {r ? 'V' : 'D'}
        </span>
      ))}
      {Array.from({ length: empties }, (_, i) => (
        <span key={`e${i}`} aria-hidden className="ui-result ui-result-empty" />
      ))}
    </span>
  )
}
