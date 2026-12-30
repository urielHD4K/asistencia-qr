import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../api/apiClient';
import type {
  AddStudentRequest,
  CsvImportResponse,
  StudentResponse,
  UploadTicketResponse,
} from '../api/types';

export const MAX_CSV_BYTES = 1024 * 1024;

export const studentKeys = {
  list: (gid: string) => ['groups', gid, 'students'] as const,
};

const base = (gid: string) => `/groups/${encodeURIComponent(gid)}`;

export function useStudents(gid: string) {
  return useQuery({
    queryKey: studentKeys.list(gid),
    queryFn: () => apiClient<StudentResponse[]>(`${base(gid)}/students`),
  });
}

export function useAddStudent(gid: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: AddStudentRequest) =>
      apiClient<StudentResponse>(`${base(gid)}/students`, { method: 'POST', body }),
    onSuccess: () => qc.invalidateQueries({ queryKey: studentKeys.list(gid) }),
  });
}

export function useRemoveStudent(gid: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (matricula: string) =>
      apiClient<void>(`${base(gid)}/students/${encodeURIComponent(matricula)}`, {
        method: 'DELETE',
      }),
    onSuccess: () => qc.invalidateQueries({ queryKey: studentKeys.list(gid) }),
  });
}

export function useAnonymizeStudent(gid: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (matricula: string) =>
      apiClient<void>(`/students/${encodeURIComponent(matricula)}`, { method: 'DELETE' }),
    onSuccess: () => qc.invalidateQueries({ queryKey: studentKeys.list(gid) }),
  });
}

export class CsvUploadError extends Error {}

/** Client-side checks before requesting an upload ticket. Returns an error message or null. */
export function validateCsvFile(file: File): string | null {
  if (!file.name.toLowerCase().endsWith('.csv')) return 'El archivo debe tener extensión .csv.';
  if (file.size > MAX_CSV_BYTES) return 'El archivo excede el tamaño máximo de 1 MB.';
  if (file.size === 0) return 'El archivo está vacío.';
  return null;
}

/** Ticket → PUT to the presigned URL → process. */
export function useCsvImport(gid: string, fetchImpl: typeof fetch = (...a) => fetch(...a)) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (file: File) => {
      const invalid = validateCsvFile(file);
      if (invalid) throw new CsvUploadError(invalid);
      const ticket = await apiClient<UploadTicketResponse>(`${base(gid)}/imports`, {
        method: 'POST',
      });
      if (file.size > ticket.maxBytes) {
        throw new CsvUploadError('El archivo excede el tamaño máximo permitido.');
      }
      let res: Response;
      try {
        res = await fetchImpl(ticket.uploadUrl, {
          method: 'PUT',
          headers: { 'Content-Type': 'text/csv' },
          body: file,
        });
      } catch {
        throw new CsvUploadError('No se pudo subir el archivo. Revisa tu conexión.');
      }
      if (!res.ok) throw new CsvUploadError('No se pudo subir el archivo. Intenta de nuevo.');
      return apiClient<CsvImportResponse>(
        `${base(gid)}/imports/${encodeURIComponent(ticket.uploadId)}/process`,
        { method: 'POST' },
      );
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: studentKeys.list(gid) }),
  });
}

export const CSV_TEMPLATE =
  'matricula,nombre,correo\nA01234567,Ana López,ana.lopez@ejemplo.edu\n';
