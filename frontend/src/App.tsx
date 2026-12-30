import { lazy, Suspense, type ReactElement } from 'react'
import { Navigate, Outlet, Route, Routes, useLocation } from 'react-router'
import { AuthProvider } from './auth/AuthProvider'
import { useAuth } from './auth/context'
import { Layout, NAV } from './components/Layout'
import { ErrorState, Loading } from './components/states'
import { ToastProvider } from './components/ToastProvider'
import { CategoriesPage } from './pages/CategoriesPage'
import { DocumentsPage } from './pages/DocumentsPage'
import { LandingPage } from './pages/LandingPage'
import { LoginPage } from './pages/LoginPage'
import { DashboardPage } from './pages/DashboardPage'
import { PlaceholderPage } from './pages/PlaceholderPage'
import { RegisterPage } from './pages/RegisterPage'
import { SearchPage } from './pages/SearchPage'
import { SettingsPage } from './pages/SettingsPage'
import { StudyPage } from './pages/StudyPage'
import { WikiPage } from './pages/WikiPage'

// pdf.js nặng nên chỉ tải khi mở một tài liệu
const DocumentPage = lazy(() => import('./pages/DocumentPage'))

const ChatPage = lazy(() => import('./pages/ChatPage'))

const PAGES: Record<string, ReactElement> = {
  '/documents': <DocumentsPage />,
  '/': <DashboardPage />,
  '/categories': <CategoriesPage />,
  '/chat': (
    <Suspense fallback={<Loading />}>
      <ChatPage />
    </Suspense>
  ),
  '/settings': <SettingsPage />,
  '/study': <StudyPage />,
  '/wiki': <WikiPage />,
}

/**
 * Cần đăng nhập: chưa có phiên thì sang /login và nhớ trang định vào (FR-UI-02).
 * Riêng người mới vào trang chủ thì xem trang giới thiệu (FR-UI-06); hết phiên hay vừa đăng xuất vẫn sang /login.
 */
function Protected() {
  const { session, retry } = useAuth()
  const location = useLocation()
  if (session.status === 'loading') return <Loading />
  if (session.status === 'error') return <ErrorState message={session.message} onRetry={retry} />
  // Bấm logo ở các trang cho khách thì xem được trang giới thiệu, kể cả khi vừa đăng xuất
  const intro = (location.state as { intro?: boolean } | null)?.intro
  if (session.status === 'anonymous') {
    if (location.pathname === '/' && (intro || !session.reason)) return <LandingPage />
    // Tự đăng xuất thì không nhớ trang: người đăng nhập kế tiếp có thể là người khác
    const state = session.reason === 'signedOut' ? null : { from: location.pathname + location.search }
    return <Navigate to="/login" replace state={state} />
  }
  // Lịch sử trình duyệt giữ state qua Back và tải lại: xóa đi để lần đăng xuất sau vẫn về /login
  if (intro) return <Navigate to="/" replace state={null} />
  return <Outlet />
}

/** Chỉ cho khách: đã đăng nhập thì về trang định vào, mặc định Dashboard. */
function Guest() {
  const { session } = useAuth()
  const from = (useLocation().state as { from?: string } | null)?.from
  return session.status === 'signedIn' ? <Navigate to={from ?? '/'} replace /> : <Outlet />
}

export default function App() {
  return (
    <AuthProvider>
      <ToastProvider>
        <Routes>
          <Route element={<Guest />}>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/register" element={<RegisterPage />} />
          </Route>
          <Route element={<Protected />}>
            <Route element={<Layout />}>
              <Route
                path="/documents/:id"
                element={
                  <Suspense fallback={<Loading />}>
                    <DocumentPage />
                  </Suspense>
                }
              />
              <Route path="/search" element={<SearchPage />} />
              <Route path="/wiki/:slug" element={<WikiPage />} />
              {NAV.map(({ to, label }) => (
                <Route key={to} path={to} element={PAGES[to] ?? <PlaceholderPage title={label} />} />
              ))}
            </Route>
          </Route>
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </ToastProvider>
    </AuthProvider>
  )
}
