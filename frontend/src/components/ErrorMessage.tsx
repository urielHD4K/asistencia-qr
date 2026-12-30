import { ApiError } from '../api/apiClient';
import { Banner } from './ui/Banner';

function errorText(error: unknown): string {
  if (error instanceof ApiError) return error.message;
  if (error instanceof Error && error.message) return error.message;
  return 'Ocurrió un error inesperado.';
}

export function ErrorMessage({ error }: { error: unknown }) {
  if (!error) return null;
  return <Banner tone="error">{errorText(error)}</Banner>;
}
