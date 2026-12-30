import { useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  ReferenceLine,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { apiClient } from '../api/apiClient';
import type { DashboardResponse } from '../api/types';
import { ErrorMessage } from '../components/ErrorMessage';

const LOW_ATTENDANCE = 80;
const collator = new Intl.Collator('es', { sensitivity: 'base' });

type StudentRow = DashboardResponse['students'][number];
type SortKey = 'name' | 'percentage';
interface Range {
  from: string;
  to: string;
}

function useDashboard(gid: string, range: Range) {
  return useQuery({
    queryKey: ['dashboard', gid, range.from, range.to],
    queryFn: ({ signal }) =>
      apiClient<DashboardResponse>(`/groups/${encodeURIComponent(gid)}/dashboard`, {
        query: { from: range.from, to: range.to },
        signal,
      }),
  });
}

const fmt = (p: number | null | undefined) => (p == null ? '—' : `${p.toFixed(1)} %`);
const isLow = (p: number | null | undefined) => p != null && p < LOW_ATTENDANCE;

function RangeFilter({ onApply }: { onApply: (r: Range) => void }) {
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [error, setError] = useState<string | null>(null);

  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (from && to && from > to) {
      setError('La fecha inicial debe ser anterior o igual a la final.');
      return;
    }
    setError(null);
    onApply({ from, to });
  };
  const clear = () => {
    setFrom('');
    setTo('');
    setError(null);
    onApply({ from: '', to: '' });
  };

  return (
    <form onSubmit={submit} aria-label="Filtrar por fechas">
      <label>
        Desde <input type="date" value={from} onChange={(e) => setFrom(e.target.value)} />
      </label>{' '}
      <label>
        Hasta <input type="date" value={to} onChange={(e) => setTo(e.target.value)} />
      </label>{' '}
      <button type="submit">Filtrar</button>{' '}
      <button type="button" onClick={clear}>
        Limpiar
      </button>
      {error && (
        <p role="alert" style={{ color: 'var(--color-danger)' }}>
          {error}
        </p>
      )}
    </form>
  );
}

function sortRows(rows: StudentRow[], key: SortKey, asc: boolean): StudentRow[] {
  const sorted = [...rows].sort((a, b) => {
    if (key === 'name') return collator.compare(a.name, b.name);
    return (a.percentage ?? -1) - (b.percentage ?? -1);
  });
  return asc ? sorted : sorted.reverse();
}

export default function DashboardPage() {
  const { gid = '' } = useParams();
  const [range, setRange] = useState<Range>({ from: '', to: '' });
  const [sortKey, setSortKey] = useState<SortKey>('name');
  const [asc, setAsc] = useState(true);
  const dashboard = useDashboard(gid, range);
  const data = dashboard.data;

  const toggleSort = (key: SortKey) => {
    if (key === sortKey) setAsc(!asc);
    else {
      setSortKey(key);
      setAsc(true);
    }
  };
  const sortIndicator = (key: SortKey) => (sortKey === key ? (asc ? ' ▲' : ' ▼') : '');
  const ariaSort = (key: SortKey) =>
    sortKey === key ? (asc ? 'ascending' : 'descending') : 'none';

  const rows = data ? sortRows(data.students, sortKey, asc) : [];
  const chartData = (data?.students ?? []).map((s) => ({
    name: s.name,
    percentage: s.percentage ?? 0,
  }));

  return (
    <section>
      <p>
        <Link to={`/groups/${gid}`}>← Volver al grupo</Link>
      </p>
      <h1>Dashboard de asistencia</h1>
      <RangeFilter onApply={setRange} />
      {dashboard.isPending && <p className="muted">Cargando…</p>}
      <ErrorMessage error={dashboard.error} />
      {data && (
        <>
          {data.groupPercentage == null ? (
            <p>Sin sesiones registradas</p>
          ) : (
            <p>
              Asistencia del grupo: <strong>{fmt(data.groupPercentage)}</strong> · Sesiones
              cerradas: <strong>{data.closedSessions}</strong>
            </p>
          )}
          <table>
            <thead>
              <tr>
                <th>Matrícula</th>
                <th aria-sort={ariaSort('name')}>
                  <button type="button" onClick={() => toggleSort('name')}>
                    Nombre{sortIndicator('name')}
                  </button>
                </th>
                <th>Presente</th>
                <th>Retardo</th>
                <th>Ausente</th>
                <th>Justificado</th>
                <th>Sesiones</th>
                <th aria-sort={ariaSort('percentage')}>
                  <button type="button" onClick={() => toggleSort('percentage')}>
                    %{sortIndicator('percentage')}
                  </button>
                </th>
              </tr>
            </thead>
            <tbody>
              {rows.map((s) => {
                const low = isLow(s.percentage);
                return (
                  <tr
                    key={s.matricula}
                    data-low={low || undefined}
                    style={low ? { background: 'rgba(220, 38, 38, 0.12)' } : undefined}
                  >
                    <td>{s.matricula}</td>
                    <td>{s.name}</td>
                    <td>{s.present}</td>
                    <td>{s.late}</td>
                    <td>{s.absent}</td>
                    <td>{s.excused}</td>
                    <td>{s.sessions}</td>
                    <td>
                      {fmt(s.percentage)}
                      {low && (
                        <span style={{ color: 'var(--color-danger)' }}>
                          {' '}
                          <span aria-hidden="true">⚠</span> Menor a 80 %
                        </span>
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
          {chartData.length > 0 && (
            <div style={{ width: '100%', height: 320 }} aria-label="Gráfica de asistencia por alumno">
              <ResponsiveContainer>
                <BarChart data={chartData}>
                  <CartesianGrid strokeDasharray="3 3" />
                  <XAxis dataKey="name" />
                  <YAxis domain={[0, 100]} unit=" %" />
                  <Tooltip formatter={(v) => `${Number(v).toFixed(1)} %`} />
                  <ReferenceLine
                    y={LOW_ATTENDANCE}
                    stroke="#dc2626"
                    strokeDasharray="4 4"
                    label="80 %"
                  />
                  <Bar dataKey="percentage" name="Asistencia">
                    {chartData.map((d) => (
                      <Cell key={d.name} fill={d.percentage < LOW_ATTENDANCE ? '#dc2626' : '#2563eb'} />
                    ))}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </>
      )}
    </section>
  );
}
