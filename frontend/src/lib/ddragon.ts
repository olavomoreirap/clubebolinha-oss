import { useEffect, useState } from 'react'
import { api } from './api'

/** Versão e nomes em pt_BR vindos do back (que fala com o Data Dragon). version null = Data Dragon fora do ar. */
export interface Catalog {
  version: string | null
  champions: Record<string, string>
  items: Record<string, string>
}

const CDN = 'https://ddragon.leagueoflegends.com/cdn'

let pending: Promise<Catalog> | null = null

/** Busca o catálogo uma vez por carga da página; quem falhar tenta de novo na próxima carga. */
function load(): Promise<Catalog> {
  if (!pending) {
    pending = api<Catalog>('/api/ddragon').catch(() => {
      pending = null
      return { version: null, champions: {}, items: {} }
    })
  }
  return pending
}

export function useCatalog(): Catalog | null {
  const [catalog, setCatalog] = useState<Catalog | null>(null)
  useEffect(() => {
    let alive = true
    void load().then((c) => alive && setCatalog(c))
    return () => {
      alive = false
    }
  }, [])
  return catalog
}

export const championIcon = (version: string, id: string) => `${CDN}/${version}/img/champion/${encodeURIComponent(id)}.png`
export const itemIcon = (version: string, id: number) => `${CDN}/${version}/img/item/${id}.png`
export const profileIcon = (version: string, id: number) => `${CDN}/${version}/img/profileicon/${id}.png`
