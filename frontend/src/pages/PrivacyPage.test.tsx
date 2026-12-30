import { render, screen } from '@testing-library/react';
import PrivacyPage from './PrivacyPage';

describe('PrivacyPage', () => {
  it('renders the key sections of the privacy notice', () => {
    render(<PrivacyPage />);
    expect(
      screen.getByRole('heading', { level: 1, name: 'Aviso de privacidad' }),
    ).toBeInTheDocument();
    for (const name of [
      'Responsable',
      'Datos que recabamos',
      'Finalidad',
      'Conservación',
      'Cómo solicitar la eliminación',
      'Tus derechos',
    ]) {
      expect(screen.getByRole('heading', { level: 2, name })).toBeInTheDocument();
    }
    expect(screen.getByText(/Última actualización/)).toBeInTheDocument();
  });
});
