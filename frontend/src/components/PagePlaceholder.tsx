import type { ReactNode } from 'react';

export function PagePlaceholder({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <section className="card">
      <h1>{title}</h1>
      {children ?? <p className="muted">Pantalla en construcción.</p>}
    </section>
  );
}
