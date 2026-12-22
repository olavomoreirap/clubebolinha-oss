import { Navigate, Route, Routes } from 'react-router-dom'
import { AppShell } from './components/layout/AppShell'
import { useAuth } from './lib/auth'
import { ArenaCreatePage } from "./pages/ArenaCreatePage"
import { ArenaDetailPage } from "./pages/ArenaDetailPage"
import { ArenaListPage } from "./pages/ArenaListPage"
import { ComponentsShowcasePage } from './pages/ComponentsShowcasePage'
import { Toaster } from './components/ui/Toast'
import { AdminAccountsPage } from './pages/AdminAccountsPage'
import { ChangePasswordPage } from './pages/ChangePasswordPage'
import { HomePage, homeTitle } from './pages/HomePage'
import { LoginPage } from './pages/LoginPage'
import { RankingPage } from './pages/RankingPage'
import { ProfilePage } from './pages/ProfilePage'
import { SeriesCreatePage } from './pages/SeriesCreatePage'
import { SeriesDetailPage } from './pages/SeriesDetailPage'
import { SeriesListPage } from './pages/SeriesListPage'

export default function App() {
  const { user, loading } = useAuth()

  if (loading) return <div className="p-6 text-sm text-fu-muted">Carregando…</div>
  if (!user) {
    return (
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="*" element={<Navigate to="/login" replace />} />
      </Routes>
    )
  }
  if (user.mustChangePassword) return <ChangePasswordPage />

  return (
    <>
    <Routes>
      <Route
        path="/"
        element={
          <AppShell title={homeTitle()} active="inicio">
            <HomePage />
          </AppShell>
        }
      />
      <Route
        path="/series"
        element={
          <AppShell title="Séries" active="series">
            <SeriesListPage />
          </AppShell>
        }
      />
      <Route
        path="/series/nova"
        element={
          <AppShell title="Nova série" active="series">
            <SeriesCreatePage />
          </AppShell>
        }
      />
      <Route
        path="/series/:id"
        element={
          <AppShell title="Série" active="series">
            <SeriesDetailPage />
          </AppShell>
        }
      />
      <Route
        path="/ranking"
        element={
          <AppShell title="Ranking" active="ranking">
            <RankingPage />
          </AppShell>
        }
      />
      <Route
        path="/arena"
        element={
          <AppShell title="Arena" active="arena">
            <ArenaListPage />
          </AppShell>
        }
      />
      <Route
        path="/arena/nova"
        element={
          <AppShell title="Nova noite" active="arena">
            <ArenaCreatePage />
          </AppShell>
        }
      />
      <Route
        path="/arena/:id"
        element={
          <AppShell title="Noite de Arena" active="arena">
            <ArenaDetailPage />
          </AppShell>
        }
      />
      <Route
        path="/perfil"
        element={
          <AppShell title="Perfil" active="perfil">
            <ProfilePage />
          </AppShell>
        }
      />
      {user.role === 'ADMIN' && (
        <Route
          path="/admin/componentes"
          element={
            <AppShell title="Admin › Componentes" active="admin">
              <ComponentsShowcasePage />
            </AppShell>
          }
        />
      )}
      {user.role === 'ADMIN' && (
        <Route
          path="/admin/contas"
          element={
            <AppShell title="Admin › Contas" active="admin">
              <AdminAccountsPage />
            </AppShell>
          }
        />
      )}
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
    <Toaster />
    </>
  )
}
