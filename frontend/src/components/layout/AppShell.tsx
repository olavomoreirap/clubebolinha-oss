import { useEffect, useState, type ReactNode } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { api } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { cx } from '../ingot/cx'
import { Icon, type IconName } from '../ingot/icons'
import { useTheme } from '../../lib/theme'
import { PlayerAvatar } from '../ui/Avatar'

export interface NavItem {
  id: string
  label: string
  icon: IconName
}

/** Itens do menu. Ficam desativados até a tela de cada um existir. */
export const NAV_ITEMS: NavItem[] = [
  { id: 'inicio', label: 'Início', icon: 'home' },
  { id: 'series', label: 'Séries', icon: 'layers' },
  { id: 'arena', label: 'Arena', icon: 'calendar-check' },
  { id: 'ranking', label: 'Ranking', icon: 'chart-capsule' },
  { id: 'perfil', label: 'Perfil', icon: 'user' },
  { id: 'admin', label: 'Admin', icon: 'sliders' },
]

/** Moldura do app: barra lateral (vira gaveta no celular) + barra do topo + conteúdo. */
const PATHS: Record<string, string> = { inicio: '/', series: '/series', arena: '/arena', ranking: '/ranking', perfil: '/perfil', admin: '/admin/contas' }

export function AppShell({
  title,
  active,
  actions,
  children,
}: {
  title: string
  active: string
  actions?: ReactNode
  children: ReactNode
}) {
  const [open, setOpen] = useState(false)
  const { theme, toggle } = useTheme()
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const userName = user?.username
  const { pathname } = useLocation()
  const [iconId, setIconId] = useState<number | null>(null)
  useEffect(() => {
    if (!userName) return
    api<{ profileIconId: number | null }>('/api/profile')
      .then((p) => setIconId(p.profileIconId))
      .catch(() => setIconId(null))
  }, [userName, pathname])
  const isAdmin = user?.role === 'ADMIN'
  const enabled = ['inicio', 'series', 'arena', 'ranking', 'perfil', ...(isAdmin ? ['admin'] : [])]
  const items = NAV_ITEMS.filter((item) => item.id !== 'admin' || isAdmin)

  return (
    <div data-system="loopo" className="flex min-h-full bg-fu-page font-(family-name:--fu-font) text-fu-body">
      {open && (
        <button
          type="button"
          aria-label="Fechar menu"
          className="fixed inset-0 z-30 bg-fu-scrim lg:hidden"
          onClick={() => setOpen(false)}
        />
      )}

      <aside
        className={cx(
          'fixed inset-y-0 left-0 z-40 flex w-60 flex-col gap-6 border-r border-fu-line bg-fu-page p-4 transition-transform lg:sticky lg:top-0 lg:h-screen lg:translate-x-0',
          open ? 'translate-x-0' : '-translate-x-full',
        )}
      >
        <div className="flex items-center gap-2.5 px-1">
          <img src="/logo-96.png" alt="" width={32} height={32} className="size-8" />
          <span className="text-base font-medium text-fu-ink">Clube do Bolinha</span>
        </div>
        <nav aria-label="Principal" className="flex flex-col gap-1">
          {items.map((item) => {
            const isActive = item.id === active
            const isEnabled = enabled.includes(item.id)
            return (
              <button
                key={item.id}
                type="button"
                disabled={!isEnabled}
                aria-current={isActive ? 'page' : undefined}
                onClick={() => {
                  setOpen(false)
                  const path = PATHS[item.id]
                  if (path) navigate(path)
                }}
                className={cx(
                  'flex h-9 items-center gap-2.5 rounded-lg px-2.5 text-sm transition-colors',
                  isActive ? 'bg-fu-selected text-fu-ink' : 'text-fu-muted',
                  isEnabled && !isActive && 'cursor-pointer hover:bg-fu-hover hover:text-fu-ink',
                  !isEnabled && 'cursor-not-allowed opacity-50',
                )}
              >
                <Icon name={item.icon} size={18} />
                {item.label}
              </button>
            )
          })}
        </nav>
        {userName && (
          <div className="mt-auto flex items-center gap-2.5 px-1">
            <PlayerAvatar name={userName} iconId={iconId} />
            <span className="min-w-0 flex-1 truncate text-sm text-fu-ink">{userName}</span>
            <button
              type="button"
              onClick={logout}
              className="cursor-pointer rounded-lg px-2 py-1 text-sm text-fu-muted hover:bg-fu-hover hover:text-fu-ink"
            >
              Sair
            </button>
          </div>
        )}
      </aside>

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-20 flex h-14 items-center gap-3 border-b border-fu-line bg-fu-surface px-4 sm:px-5">
          <button
            type="button"
            aria-label="Abrir menu"
            className="inline-flex size-9 cursor-pointer items-center justify-center rounded-lg text-fu-body hover:bg-fu-hover lg:hidden"
            onClick={() => setOpen(true)}
          >
            <Icon name="more-horizontal" size={20} />
          </button>
          <h1 className="flex-1 truncate text-lg font-normal text-fu-ink">{title}</h1>
          {actions}
          <button
            type="button"
            aria-label={theme === 'dark' ? 'Usar tema claro' : 'Usar tema escuro'}
            title={theme === 'dark' ? 'Tema claro' : 'Tema escuro'}
            onClick={toggle}
            className="inline-flex size-9 cursor-pointer items-center justify-center rounded-lg text-fu-body ring-1 ring-inset ring-fu-line hover:bg-fu-hover"
          >
            <ThemeIcon dark={theme === 'dark'} />
          </button>
        </header>
        <main className="flex-1 bg-fu-surface">
          <div key={pathname} className="page-enter">
            {children}
          </div>
        </main>
      </div>
    </div>
  )
}

function ThemeIcon({ dark }: { dark: boolean }) {
  return (
    <svg width={16} height={16} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={1.5} strokeLinecap="round" strokeLinejoin="round" aria-hidden>
      {dark ? (
        <>
          <circle cx="12" cy="12" r="4" />
          <path d="M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6l1.4 1.4M17 17l1.4 1.4M5.6 18.4 7 17M17 7l1.4-1.4" />
        </>
      ) : (
        <path d="M20 14.5A8 8 0 0 1 9.5 4 8 8 0 1 0 20 14.5Z" />
      )}
    </svg>
  )
}
