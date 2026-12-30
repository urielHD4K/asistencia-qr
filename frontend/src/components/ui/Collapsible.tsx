import { useId, useState, type FormEventHandler, type ReactNode } from 'react';
import { useIsCompact } from '../../hooks/useIsCompact';
import { Card } from './Card';
import { Icon } from './Icon';
import styles from './Collapsible.module.css';

interface Props {
  title: string;
  children: ReactNode;
  /** Etiqueta accesible de la región (por defecto, el título). */
  'aria-label'?: string;
  as?: 'section' | 'form';
  onSubmit?: FormEventHandler;
  noValidate?: boolean;
}

/**
 * Tarjeta con título. En compacto (< 600 px) arranca cerrada y el título es un botón
 * mostrar/ocultar; en anchos mayores siempre está abierta.
 */
export function Collapsible({ title, children, as = 'section', ...rest }: Props) {
  const compact = useIsCompact();
  const [open, setOpen] = useState(false);
  const id = useId();
  const expanded = !compact || open;
  return (
    <Card as={as} variant="elevated" aria-label={rest['aria-label']} onSubmit={rest.onSubmit} noValidate={rest.noValidate} className="stack">
      {compact ? (
        <h2 className={styles.heading}>
          <button
            type="button"
            className={styles.toggle}
            aria-expanded={open}
            aria-controls={id}
            onClick={() => setOpen((v) => !v)}
          >
            <span>{title}</span>
            <Icon name={open ? 'expandLess' : 'expandMore'} size={24} />
          </button>
        </h2>
      ) : (
        <h2>{title}</h2>
      )}
      <div id={id} hidden={!expanded} className="stack">
        {children}
      </div>
    </Card>
  );
}
