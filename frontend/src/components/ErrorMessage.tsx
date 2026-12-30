import { ApiError } from '../api/apiClient';

function errorText(error: unknown): string {
  if (error instanceof ApiError) return error.message;
  if (error instanceof Error && error.message) return error.message;
  return 'Ocurrió un error inesperado.';
}

export function ErrorMessage({ error }: { error: unknown }) {
  if (!error) return null;
  return (
    <p role="alert" style={{ color: 'var(--color-danger)' }}>
      {errorText(error)}
    </p>
  );
}
