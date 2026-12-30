import { Link, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../hooks/useAuth';
import { NavigationSuite, type NavDestination } from './ui/NavigationSuite';
import { TopAppBar } from './ui/TopAppBar';
import styles from './Layout.module.css';

/** Shell adaptativo: top app bar + barra inferior (compacto) o rail lateral (>= 600 px). */
export function Layout() {
  const { user, signOut } = useAuth();
  const navigate = useNavigate();

  async function onSignOut() {
    await signOut();
    navigate('/login', { replace: true });
  }

  const items: NavDestination[] = user
    ? [
        { label: 'Grupos', icon: 'groups', to: '/groups' },
        { label: 'Privacidad', icon: 'privacy', to: '/privacidad' },
        { label: 'Cerrar sesión', icon: 'logout', onSelect: () => void onSignOut() },
      ]
    : [
        { label: 'Iniciar sesión', icon: 'login', to: '/login' },
        { label: 'Privacidad', icon: 'privacy', to: '/privacidad' },
      ];

  return (
    <div className={styles.shell}>
      <a href="#contenido" className={styles.skip}>
        Saltar al contenido
      </a>
      <TopAppBar title={<Link to="/groups">AsistenciaQR</Link>} />
      <NavigationSuite items={items} />
      <main id="contenido" className={styles.main} tabIndex={-1}>
        <Outlet />
      </main>
    </div>
  );
}
