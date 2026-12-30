import { lazy, Suspense } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { Layout } from './components/Layout';
import {
  DashboardPage,
  GroupDetailPage,
  GroupsPage,
  LiveSessionPage,
  LoginPage,
  NotFoundPage,
} from './pages/placeholders';

const RegisterPage = lazy(() => import('./pages/RegisterPage'));
const PrivacyPage = lazy(() => import('./pages/PrivacyPage'));

export function AppRoutes() {
  return (
    <Suspense fallback={<p className="muted">Cargando…</p>}>
      <Routes>
        <Route path="/r" element={<RegisterPage />} />
        <Route element={<Layout />}>
          <Route index element={<Navigate to="/groups" replace />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/groups" element={<GroupsPage />} />
          <Route path="/groups/:gid" element={<GroupDetailPage />} />
          <Route path="/groups/:gid/live/:sid" element={<LiveSessionPage />} />
          <Route path="/groups/:gid/dashboard" element={<DashboardPage />} />
          <Route path="/privacidad" element={<PrivacyPage />} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Routes>
    </Suspense>
  );
}
