import { useParams } from 'react-router-dom';
import { PagePlaceholder } from '../components/PagePlaceholder';

export function LoginPage() {
  return <PagePlaceholder title="Iniciar sesión" />;
}

export function GroupsPage() {
  return <PagePlaceholder title="Mis grupos" />;
}

export function GroupDetailPage() {
  const { gid } = useParams();
  return <PagePlaceholder title={`Grupo ${gid ?? ''}`} />;
}

export function LiveSessionPage() {
  return <PagePlaceholder title="Sesión en vivo" />;
}

export function DashboardPage() {
  return <PagePlaceholder title="Dashboard de asistencia" />;
}

export function NotFoundPage() {
  return <PagePlaceholder title="Página no encontrada" />;
}
