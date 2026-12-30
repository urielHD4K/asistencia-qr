import { lazy, Suspense } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { Layout } from './components/Layout';
import { RequireAuth } from './auth/RequireAuth';
import { Loading } from './components/ui/Progress';
import { NotFoundPage } from './pages/placeholders';
const DashboardPage = lazy(() => import('./pages/DashboardPage'));
const LiveSessionPage = lazy(() => import('./pages/LiveSessionPage'));
const GroupsPage = lazy(() => import('./pages/GroupsPage'));
const GroupDetailPage = lazy(() => import('./pages/GroupDetailPage'));

const RegisterPage = lazy(() => import('./pages/RegisterPage'));
const PrivacyPage = lazy(() => import('./pages/PrivacyPage'));
const LoginPage = lazy(() => import('./pages/LoginPage'));
const SignUpPage = lazy(() => import('./pages/SignUpPage'));
const VerifyPage = lazy(() => import('./pages/VerifyPage'));

export function AppRoutes() {
  return (
    <Suspense fallback={<Loading>Cargando…</Loading>}>
      <Routes>
        <Route path="/r" element={<RegisterPage />} />
        <Route element={<Layout />}>
          <Route index element={<Navigate to="/groups" replace />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/signup" element={<SignUpPage />} />
          <Route path="/verify" element={<VerifyPage />} />
          <Route path="/privacidad" element={<PrivacyPage />} />
          <Route
            path="/groups"
            element={
              <RequireAuth>
                <GroupsPage />
              </RequireAuth>
            }
          />
          <Route
            path="/groups/:gid"
            element={
              <RequireAuth>
                <GroupDetailPage />
              </RequireAuth>
            }
          />
          <Route
            path="/groups/:gid/live/:sid"
            element={
              <RequireAuth>
                <LiveSessionPage />
              </RequireAuth>
            }
          />
          <Route
            path="/groups/:gid/dashboard"
            element={
              <RequireAuth>
                <DashboardPage />
              </RequireAuth>
            }
          />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Routes>
    </Suspense>
  );
}
