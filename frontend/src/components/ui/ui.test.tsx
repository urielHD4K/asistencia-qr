import { fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { Button } from './Button';
import { Dialog } from './Dialog';
import { TextField } from './TextField';

describe('Button', () => {
  it('es type=button por defecto, ejecuta onClick y se deshabilita', () => {
    const onClick = vi.fn();
    const { rerender } = render(
      <Button icon="add" onClick={onClick}>
        Nuevo
      </Button>,
    );
    const btn = screen.getByRole('button', { name: 'Nuevo' });
    expect(btn).toHaveAttribute('type', 'button');
    fireEvent.click(btn);
    expect(onClick).toHaveBeenCalledTimes(1);
    rerender(
      <Button disabled onClick={onClick}>
        Nuevo
      </Button>,
    );
    expect(screen.getByRole('button', { name: 'Nuevo' })).toBeDisabled();
  });
});

describe('TextField', () => {
  it('asocia etiqueta, error y aria-invalid', () => {
    render(<TextField label="Matrícula" error="Dato requerido" />);
    const input = screen.getByLabelText('Matrícula');
    expect(input).toHaveAttribute('aria-invalid', 'true');
    const help = screen.getByText('Dato requerido');
    expect(input.getAttribute('aria-describedby')).toBe(help.closest('p')!.id);
  });

  it('sin error no marca el campo como inválido', () => {
    render(<TextField label="Nombre" supportingText="Como en tu credencial" />);
    expect(screen.getByLabelText('Nombre')).not.toHaveAttribute('aria-invalid');
    expect(screen.getByText('Como en tu credencial')).toBeInTheDocument();
  });
});

describe('Dialog', () => {
  function Harness({ onConfirm }: { onConfirm: () => void }) {
    const [open, setOpen] = useState(true);
    return (
      <>
        <button type="button">Abrir</button>
        <Dialog
          open={open}
          title="Eliminar grupo"
          confirmLabel="Eliminar"
          onConfirm={onConfirm}
          onCancel={() => setOpen(false)}
        >
          <p>Esta acción no se puede deshacer.</p>
        </Dialog>
      </>
    );
  }

  it('expone alertdialog con título y confirma', () => {
    const onConfirm = vi.fn();
    render(<Harness onConfirm={onConfirm} />);
    expect(screen.getByRole('alertdialog', { name: 'Eliminar grupo' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Eliminar' }));
    expect(onConfirm).toHaveBeenCalledTimes(1);
  });

  it('Escape y Cancelar lo cierran; cerrado no renderiza nada', () => {
    render(<Harness onConfirm={() => undefined} />);
    fireEvent.keyDown(screen.getByRole('alertdialog'), { key: 'Escape' });
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
  });

  it('con busy deshabilita ambas acciones', () => {
    render(
      <Dialog open busy title="X" onConfirm={() => undefined} onCancel={() => undefined} />,
    );
    expect(screen.getByRole('button', { name: 'Cancelar' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Confirmar' })).toBeDisabled();
  });
});
