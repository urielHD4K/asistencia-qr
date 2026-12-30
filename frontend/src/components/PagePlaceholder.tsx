import type { ReactNode } from 'react';
import { Card } from './ui/Card';

export function PagePlaceholder({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <Card as="section" variant="outlined" className="stack">
      <h1>{title}</h1>
      {children ?? <p className="muted">Pantalla en construcción.</p>}
    </Card>
  );
}
