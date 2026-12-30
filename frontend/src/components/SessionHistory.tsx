import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { apiClient } from '../api/apiClient';
import type {
  AttendanceEntry,
  AttendanceStatus,
  ClassSessionResponse,
  SessionAttendanceResponse,
  SessionPageResponse,
} from '../api/types';
import { groupKeys } from '../hooks/useGroups';
import { ErrorMessage } from './ErrorMessage';

const ATTENDANCE_STATUSES: AttendanceStatus[] = ['PRESENTE', 'RETARDO', 'AUSENTE', 'JUSTIFICADO'];

const STATUS_LABELS: Record<AttendanceStatus, string> = {
  PRESENTE: 'Presente',
  RETARDO: 'Retardo',
  AUSENTE: 'Ausente',
  JUSTIFICADO: 'Justificado',
};

const dateTimeFmt = new Intl.DateTimeFormat('es-MX', { dateStyle: 'medium', timeStyle: 'short' });
const timeFmt = new Intl.DateTimeFormat('es-MX', { timeStyle: 'short' });

const attendanceKey = (gid: string, sid: string) =>
  [...groupKeys.sessions(gid), sid, 'attendance'] as const;

/** An entry without a record while the session is still open has not been registered yet. */
function isPending(entry: AttendanceEntry, sessionStatus: ClassSessionResponse['status']) {
  return sessionStatus === 'OPEN' && !entry.recordedAt && !entry.manual;
}

function AttendanceRow({
  gid,
  sid,
  entry,
  sessionStatus,
}: {
  gid: string;
  sid: string;
  entry: AttendanceEntry;
  sessionStatus: ClassSessionResponse['status'];
}) {
  const qc = useQueryClient();
  const correct = useMutation({
    mutationFn: (status: AttendanceStatus) =>
      apiClient<void>(
        `/groups/${encodeURIComponent(gid)}/sessions/${encodeURIComponent(sid)}/attendance/${encodeURIComponent(entry.matricula)}`,
        { method: 'PUT', body: { status } },
      ),
    onSuccess: () => qc.invalidateQueries({ queryKey: attendanceKey(gid, sid) }),
  });
  const pending = isPending(entry, sessionStatus);
  return (
    <tr>
      <td>{entry.matricula}</td>
      <td>{entry.name}</td>
      <td>
        {pending ? 'Pendiente' : STATUS_LABELS[entry.status]}
        {entry.manual && (
          <span className="muted" title="Corregido manualmente">
            {' '}
            (corrección manual)
          </span>
        )}
      </td>
      <td>{entry.recordedAt ? timeFmt.format(new Date(entry.recordedAt)) : '—'}</td>
      <td>
        <select
          aria-label={`Corregir estado de ${entry.matricula}`}
          value={pending ? '' : entry.status}
          disabled={correct.isPending}
          onChange={(e) => {
            if (e.target.value) correct.mutate(e.target.value as AttendanceStatus);
          }}
        >
          {pending && <option value="">Pendiente</option>}
          {ATTENDANCE_STATUSES.map((s) => (
            <option key={s} value={s}>
              {STATUS_LABELS[s]}
            </option>
          ))}
        </select>
        <ErrorMessage error={correct.error} />
      </td>
    </tr>
  );
}

function SessionAttendance({ gid, sid }: { gid: string; sid: string }) {
  const attendance = useQuery({
    queryKey: attendanceKey(gid, sid),
    queryFn: () =>
      apiClient<SessionAttendanceResponse>(
        `/groups/${encodeURIComponent(gid)}/sessions/${encodeURIComponent(sid)}/attendance`,
      ),
  });
  if (attendance.isPending) return <p className="muted">Cargando asistencia…</p>;
  if (attendance.error) return <ErrorMessage error={attendance.error} />;
  const { entries, sessionStatus } = attendance.data;
  if (entries.length === 0) return <p className="muted">Sin alumnos inscritos.</p>;
  return (
    <table style={{ width: '100%' }} aria-label="Asistencia de la sesión">
      <thead>
        <tr>
          <th align="left">Matrícula</th>
          <th align="left">Nombre</th>
          <th align="left">Estado</th>
          <th align="left">Hora</th>
          <th align="left">Corregir</th>
        </tr>
      </thead>
      <tbody>
        {entries.map((e) => (
          <AttendanceRow key={e.matricula} gid={gid} sid={sid} entry={e} sessionStatus={sessionStatus} />
        ))}
      </tbody>
    </table>
  );
}

function SessionItem({ gid, session }: { gid: string; session: ClassSessionResponse }) {
  const [expanded, setExpanded] = useState(false);
  return (
    <li className="card" style={{ marginTop: 'var(--space-2)' }}>
      <div style={{ display: 'flex', gap: 'var(--space-2)', flexWrap: 'wrap', alignItems: 'center' }}>
        <strong>{dateTimeFmt.format(new Date(session.startedAt))}</strong>
        <span>{session.durationMinutes} min</span>
        {session.status === 'OPEN' ? (
          <Link to={`/groups/${gid}/live/${session.id}`}>Abierta: ver QR en vivo</Link>
        ) : (
          <span>Cerrada</span>
        )}
        <span>Intentos bloqueados: {session.blockedAttempts}</span>
        <button type="button" aria-expanded={expanded} onClick={() => setExpanded((v) => !v)}>
          {expanded ? 'Ocultar asistencia' : 'Ver asistencia'}
        </button>
      </div>
      {expanded && <SessionAttendance gid={gid} sid={session.id} />}
    </li>
  );
}

export function SessionHistory({ gid }: { gid: string }) {
  const sessions = useInfiniteQuery({
    queryKey: [...groupKeys.sessions(gid), 'history'],
    queryFn: ({ pageParam }) =>
      apiClient<SessionPageResponse>(`/groups/${encodeURIComponent(gid)}/sessions`, {
        query: { cursor: pageParam },
      }),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (last) => last.nextCursor ?? undefined,
  });
  const items = sessions.data?.pages.flatMap((p) => p.items) ?? [];
  return (
    <div className="card" style={{ marginTop: 'var(--space-4)' }}>
      <h2>Historial de sesiones</h2>
      {sessions.isPending && <p className="muted">Cargando sesiones…</p>}
      <ErrorMessage error={sessions.error} />
      {sessions.data && items.length === 0 && <p className="muted">Aún no hay sesiones.</p>}
      <ul style={{ listStyle: 'none', padding: 0 }}>
        {items.map((s) => (
          <SessionItem key={s.id} gid={gid} session={s} />
        ))}
      </ul>
      {sessions.hasNextPage && (
        <button
          type="button"
          disabled={sessions.isFetchingNextPage}
          onClick={() => void sessions.fetchNextPage()}
        >
          {sessions.isFetchingNextPage ? 'Cargando…' : 'Cargar más'}
        </button>
      )}
    </div>
  );
}
