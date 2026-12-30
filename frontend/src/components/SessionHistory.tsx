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
import { formatDateTime, formatTime } from '../utils/formatDate';
import { ErrorMessage } from './ErrorMessage';
import { Button } from './ui/Button';
import { Card } from './ui/Card';
import { Chip, type ChipTone } from './ui/Chip';
import { List, ListItem } from './ui/List';
import { Loading } from './ui/Progress';
import { Select } from './ui/Select';
import { Table } from './ui/Table';
import styles from './SessionHistory.module.css';

const ATTENDANCE_STATUSES: AttendanceStatus[] = ['PRESENTE', 'RETARDO', 'AUSENTE', 'JUSTIFICADO'];
const STATUS_LABELS: Record<AttendanceStatus, string> = {
  PRESENTE: 'Presente',
  RETARDO: 'Retardo',
  AUSENTE: 'Ausente',
  JUSTIFICADO: 'Justificado',
};
const STATUS_TONES: Record<AttendanceStatus, ChipTone> = {
  PRESENTE: 'present',
  RETARDO: 'late',
  AUSENTE: 'absent',
  JUSTIFICADO: 'excused',
};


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
      <td data-label="Matrícula" className={styles.cMat}>
        {entry.matricula}
      </td>
      <td data-label="Nombre" className={styles.cName}>
        {entry.name}
        {entry.manual && (
          <small className={`muted ${styles.manual}`} title="Corregido manualmente">
            (corrección manual)
          </small>
        )}
      </td>
      <td data-label="Estado" className={styles.cState}>
        <span className="row">
          {pending ? (
            <Chip variant="status">Pendiente</Chip>
          ) : (
            <Chip variant="status" tone={STATUS_TONES[entry.status]}>
              {STATUS_LABELS[entry.status]}
            </Chip>
          )}
        </span>
      </td>
      <td data-label="Hora" className={styles.cTime}>
        {formatTime(entry.recordedAt)}
      </td>
      <td data-label="Corregir" className={styles.cFix}>
        <Select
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
        </Select>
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
  if (attendance.isPending) return <Loading>Cargando asistencia…</Loading>;
  if (attendance.error) return <ErrorMessage error={attendance.error} />;
  const { entries, sessionStatus } = attendance.data;
  if (entries.length === 0) return <p className="muted">Sin alumnos inscritos.</p>;
  return (
    <Table stack className={styles.table} aria-label="Asistencia de la sesión">
      <thead>
        <tr>
          <th>Matrícula</th>
          <th>Nombre</th>
          <th>Estado</th>
          <th>Hora</th>
          <th>Corregir</th>
        </tr>
      </thead>
      <tbody>
        {entries.map((e) => (
          <AttendanceRow key={e.matricula} gid={gid} sid={sid} entry={e} sessionStatus={sessionStatus} />
        ))}
      </tbody>
    </Table>
  );
}

function SessionItem({ gid, session }: { gid: string; session: ClassSessionResponse }) {
  const [expanded, setExpanded] = useState(false);
  const open = session.status === 'OPEN';
  return (
    <ListItem
      icon={open ? 'qr' : 'checkCircle'}
      headline={<strong>{formatDateTime(session.startedAt)}</strong>}
      supporting={
        <>
          <span>{session.durationMinutes} min</span>
          {' · '}
          {open ? (
            <Link to={`/groups/${gid}/live/${session.id}`}>Abierta: ver QR en vivo</Link>
          ) : (
            <span>Cerrada</span>
          )}
          <br />
          <span>Intentos bloqueados: {session.blockedAttempts}</span>
        </>
      }
      trailing={
        <Button
          variant="outlined"
          icon={expanded ? 'expandLess' : 'expandMore'}
          aria-expanded={expanded}
          onClick={() => setExpanded((v) => !v)}
        >
          {expanded ? 'Ocultar asistencia' : 'Ver asistencia'}
        </Button>
      }
    >
      {expanded && <SessionAttendance gid={gid} sid={session.id} />}
    </ListItem>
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
    <Card variant="elevated" className="stack">
      <h2>Historial de sesiones</h2>
      {sessions.isPending && <Loading>Cargando sesiones…</Loading>}
      <ErrorMessage error={sessions.error} />
      {sessions.data && items.length === 0 && <p className="muted">Aún no hay sesiones.</p>}
      {items.length > 0 && (
        <List aria-label="Sesiones">
          {items.map((s) => (
            <SessionItem key={s.id} gid={gid} session={s} />
          ))}
        </List>
      )}
      {sessions.hasNextPage && (
        <div className="actions actions--inline">
          <Button
            variant="outlined"
            disabled={sessions.isFetchingNextPage}
            onClick={() => void sessions.fetchNextPage()}
          >
            {sessions.isFetchingNextPage ? 'Cargando…' : 'Cargar más'}
          </Button>
        </div>
      )}
    </Card>
  );
}
