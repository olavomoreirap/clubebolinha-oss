import { useCatalog } from '../../lib/ddragon'
import { ChampionIcon } from './BuildIcons'

export interface ChampionRowItem {
  key: string | number
  /** id do Data Dragon (ex.: "Lulu"); null cai no quadradinho genérico. */
  championId: string | null
  /** Nome do campeão, usado se o catálogo ainda não carregou. */
  champion: string
  /** Nome do jogador; aparece junto do campeão no tooltip. */
  player: string
}

/**
 * Fileira de retratos de campeão, sem sobreposição (para avatares de jogador use AvatarGroup).
 * Cada ícone tem cantos arredondados e um espaço de 6 px; encolhe junto se a caixa for estreita.
 * Passar o mouse ou focar com o teclado mostra "Campeão · Jogador".
 */
export function ChampionRow({
  items,
  version = null,
  className,
}: {
  items: ChampionRowItem[]
  version?: string | null
  className?: string
}) {
  const catalog = useCatalog()
  return (
    <ul className={['ui-champ-row', className].filter(Boolean).join(' ')}>
      {items.map((it) => {
        const name = (it.championId && catalog?.champions[it.championId]) || it.champion
        return (
          <li key={it.key} tabIndex={0} aria-label={`${name} · ${it.player}`} className="ui-champ">
            <ChampionIcon championId={it.championId} name={it.champion} version={version} size="size-full" bare />
            <span aria-hidden className="ui-champ-tip">
              {name} · {it.player}
            </span>
          </li>
        )
      })}
    </ul>
  )
}
