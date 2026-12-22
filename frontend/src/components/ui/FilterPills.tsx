import { Tabs, type TabItem } from './Tabs'

export interface PillOption<T extends string> {
  value: T
  label: string
  count?: number
}

/** Filtros em abas segmentadas (Tabs do beUI). Mantido como atalho para a lista de opções. */
export function FilterPills<T extends string>({
  options,
  value,
  onChange,
  label,
}: {
  options: PillOption<T>[]
  value: T
  onChange: (value: T) => void
  label: string
}) {
  const items: TabItem<T>[] = options.map((o) => ({
    value: o.value,
    label: o.label,
    ...(o.count !== undefined ? { count: o.count } : {}),
  }))
  return <Tabs items={items} value={value} onChange={onChange} label={label} variant="segment" />
}
