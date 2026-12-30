import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../api/apiClient';
import type {
  ClassSessionResponse,
  GroupRequest,
  GroupResponse,
  SessionPageResponse,
  StartSessionRequest,
} from '../api/types';

export const groupKeys = {
  all: ['groups'] as const,
  detail: (gid: string) => ['groups', gid] as const,
  sessions: (gid: string) => ['groups', gid, 'sessions'] as const,
};

export function useGroups() {
  return useQuery({
    queryKey: groupKeys.all,
    queryFn: () => apiClient<GroupResponse[]>('/groups'),
  });
}

export function useGroup(gid: string) {
  return useQuery({
    queryKey: groupKeys.detail(gid),
    queryFn: () => apiClient<GroupResponse>(`/groups/${encodeURIComponent(gid)}`),
  });
}

export function useSaveGroup() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, body }: { id?: string; body: GroupRequest }) =>
      id
        ? apiClient<GroupResponse>(`/groups/${encodeURIComponent(id)}`, { method: 'PUT', body })
        : apiClient<GroupResponse>('/groups', { method: 'POST', body }),
    onSuccess: (group) => {
      void qc.invalidateQueries({ queryKey: groupKeys.all, exact: true });
      qc.setQueryData(groupKeys.detail(group.id), group);
    },
  });
}

export function useDeleteGroup() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: string) =>
      apiClient<void>(`/groups/${encodeURIComponent(id)}`, { method: 'DELETE' }),
    onSuccess: () => qc.invalidateQueries({ queryKey: groupKeys.all, exact: true }),
  });
}

export function useStartSession(gid: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body?: StartSessionRequest) =>
      apiClient<ClassSessionResponse>(`/groups/${encodeURIComponent(gid)}/sessions`, {
        method: 'POST',
        body,
      }),
    onSuccess: () => qc.invalidateQueries({ queryKey: groupKeys.sessions(gid) }),
  });
}

/** Looks for the currently open session in the first page of the history. */
export async function findOpenSession(gid: string): Promise<ClassSessionResponse | undefined> {
  const page = await apiClient<SessionPageResponse>(`/groups/${encodeURIComponent(gid)}/sessions`);
  return page.items.find((s) => s.status === 'OPEN');
}
