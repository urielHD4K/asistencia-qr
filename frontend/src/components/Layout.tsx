import { Link, Outlet } from 'react-router-dom';
import { useAuth } from '../hooks/useAuth';
import styles from './Layout.module.css';

export function Layout() {
  const { user, signOut } = useAuth();
  return (
    <div className={styles.shell}>
      <header className={styles.header}>
        <Link to="/groups" className={styles.brand}>
          AsistenciaQR
        </Link>
        <nav className={styles.nav}>
          {user ? (
            <button type="button" className={styles.linkButton} onClick={signOut}>
              Cerrar sesión
            </button>
          ) : (
            <Link to="/login">Iniciar sesión</Link>
          )}
        </nav>
      </header>
      <main className={styles.main}>
        <Outlet />
      </main>
      <footer className={styles.footer}>
        <Link to="/privacidad">Aviso de privacidad</Link>
      </footer>
    </div>
  );
}
