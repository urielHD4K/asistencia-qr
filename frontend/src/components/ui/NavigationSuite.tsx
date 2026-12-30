import { NavLink } from 'react-router-dom';
import { Icon, type IconName } from './Icon';
import styles from './NavigationSuite.module.css';

export interface NavDestination {
  label: string;
  icon: IconName;
  /** Destino de ruta; si falta, es una acción (`onSelect`). */
  to?: string;
  onSelect?: () => void;
}

/**
 * Navegación adaptativa M3 con un solo `<nav>`: barra inferior en compacto (< 600 px) y
 * navigation rail lateral desde 600 px (mediano y expandido). Máx. 5 destinos.
 */
export function NavigationSuite({ items, label = 'Navegación principal' }: { items: NavDestination[]; label?: string }) {
  return (
    <nav className={styles.nav} aria-label={label}>
      <ul className={styles.list}>
        {items.map((item) => {
          const inner = (
            <>
              <span className={`${styles.indicator} md-state`}>
                <Icon name={item.icon} size={24} />
              </span>
              <span className={styles.label}>{item.label}</span>
            </>
          );
          return (
            <li key={item.label} className={styles.item}>
              {item.to ? (
                <NavLink
                  to={item.to}
                  className={({ isActive }) => `${styles.dest} ${isActive ? styles.active : ''}`}
                >
                  {inner}
                </NavLink>
              ) : (
                <button type="button" className={styles.dest} onClick={item.onSelect}>
                  {inner}
                </button>
              )}
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
