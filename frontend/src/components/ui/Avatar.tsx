/*
 * Recriado do EaseUI (https://github.com/rjcuff/easeui), sem pacote novo.
 * MIT License, Copyright (c) 2026 Ryan Cuff, Portions copyright (c) 2026 Saurabh Chauhan
 * Licença completa em ./LICENSES.md
 */
import { Children, useState, type CSSProperties, type ReactNode } from 'react'
import { profileIcon, useCatalog } from '../../lib/ddragon'
import { cx } from '../ingot/cx'

export type AvatarSize = 'sm' | 'md' | 'lg'
export type AvatarStatus = 'online' | 'away' | 'busy'

function initials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean)
  const first = parts[0]?.[0] ?? '?'
  const last = parts.length > 1 ? (parts[parts.length - 1]?.[0] ?? '') : ''
  return (first + last).toUpperCase()
}

export interface AvatarProps {
  name: string
  src?: string | null
  /** 'sm' | 'md' | 'lg', ou um número em px (acréscimo do clube). */
  size?: AvatarSize | number
  status?: AvatarStatus
  className?: string
}

export function Avatar({ name, src, size = 'md', status, className }: AvatarProps) {
  const [state, setState] = useState<{ src: string | null | undefined; loaded: boolean; broken: boolean }>({
    src,
    loaded: false,
    broken: false,
  })
  // Trocou a imagem: recomeça (ajuste durante o render, sem efeito).
  if (state.src !== src) setState({ src, loaded: false, broken: false })
  const showImg = !!src && !state.broken
  const custom: CSSProperties | undefined =
    typeof size === 'number' ? { width: size, height: size, fontSize: Math.round(size * 0.4) } : undefined
  return (
    <span
      title={name}
      style={custom}
      className={cx('lib-easeui ui-avatar', typeof size === 'string' && `ui-avatar-${size}`, className)}
    >
      <span className="ui-avatar-face">
        <span className="ui-avatar-initials" data-hidden={showImg && state.loaded}>
          {initials(name)}
        </span>
        {showImg && (
          <img
            src={src}
            alt={name}
            loading="lazy"
            data-loaded={state.loaded}
            className="ui-avatar-img"
            onLoad={() => setState((s) => ({ ...s, loaded: true }))}
            onError={() => setState((s) => ({ ...s, broken: true }))}
          />
        )}
        <span aria-hidden className="ui-avatar-edge" />
      </span>
      {status && <span aria-label={status} className={cx('ui-avatar-dot', `ui-avatar-${status}`)} />}
    </span>
  )
}

/** Avatar de jogador do clube: ícone de invocador pelo catálogo, com iniciais de reserva. */
export function PlayerAvatar({
  name,
  size = 32,
  iconId,
  className,
}: {
  name: string
  size?: AvatarSize | number
  iconId?: number | null
  className?: string
}) {
  const catalog = useCatalog()
  const src = iconId != null && catalog?.version ? profileIcon(catalog.version, iconId) : null
  return <Avatar name={name} src={src} size={size} {...(className ? { className } : {})} />
}

/** Avatares sobrepostos; ao passar o mouse eles se abrem. `max` esconde o resto num chip "+N". */
export function AvatarGroup({ children, max = 4, size = 'md' }: { children: ReactNode; max?: number; size?: AvatarSize }) {
  const items = Children.toArray(children)
  const shown = items.slice(0, max)
  const extra = items.length - shown.length
  const spread = { sm: 6, md: 8, lg: 10 }[size]
  return (
    <div role="group" className={cx('lib-easeui ui-avatar-group', `ui-avatar-group-${size}`)}>
      {shown.map((child, i) => (
        <span
          key={i}
          className="ui-avatar-group-item"
          style={{ zIndex: shown.length - i }}
        >
          <span className="ui-avatar-group-slide" style={{ ['--spread' as string]: `${i * spread}px` }}>
            {child}
          </span>
        </span>
      ))}
      {extra > 0 && (
        <span className="ui-avatar-group-item">
          <span className={cx('ui-avatar ui-avatar-more', `ui-avatar-${size}`)}>+{extra}</span>
        </span>
      )}
    </div>
  )
}
