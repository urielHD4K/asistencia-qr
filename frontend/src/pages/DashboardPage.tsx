import { useEffect, useState, type FormEvent } from 'react';
import { useParams } from 'react-router-dom';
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
import { Banner } from '../components/ui/Banner';
import { Button, ButtonLink } from '../components/ui/Button';
import { Card } from '../components/ui/Card';
import { Chip } from '../components/ui/Chip';
import { Icon } from '../components/ui/Icon';
import { Loading } from '../components/ui/Progress';
import { Table } from '../components/ui/Table';
import { TextField } from '../components/ui/TextField';
import styles from './DashboardPage.module.css';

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

const fmt = (p: number | null | undefined) => (p == null ? 'â€”' : `${p.toFixed(1)} %`);
const isLow = (p: number | null | undefined) => p != null && p < LOW_ATTENDANCE;

interface ChartColors {
  ok: string;
  low: string;
  grid: string;
  text: string;
  line: string;
  tooltipBg: string;
  tooltipText: string;
}

function readChartColors(): ChartColors {
  const css = getComputedStyle(document.documentElement);
  const v = (name: string, fallback: string) => css.getPropertyValue(name).trim() || fallback;
  return {
    ok: v('--md-sys-color-primary', '#515b92'),
    low: v('--md-sys-color-error', '#ba1a1a'),
    grid: v('--md-sys-color-outline-variant', '#c7c5d0'),
    text: v('--md-sys-color-on-surface-variant', '#46464f'),
    line: v('--md-sys-color-tertiary', '#77536d'),
    tooltipBg: v('--md-sys-color-surface-container-high', '#e9e7ef'),
    tooltipText: v('--md-sys-color-on-surface', '#1b1b21'),
  };
}

/** Colores de la grÃ¡fica leÃ­dos de las variables CSS del tema; se releen al cambiar claro/oscuro. */
function useChartColors(): ChartColors {
  const [colors, setColors] = useState(readChartColors);
  useEffect(() => {
    const mq = window.matchMedia?.('(prefers-color-scheme: dark)');
    if (!mq) return;
    const update = () => setColors(readChartColors());
    mq.addEventListener('change', update);
    return () => mq.removeEventListener('change', update);
  }, []);
  return colors;
}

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
    <Card as="form" variant="outlined" onSubmit={submit} aria-label="Filtrar por fechas" className="stack">
      <div className="form-grid form-grid--2">
        <TextField label="Desde" type="date" supportingText="DÃ­a, mes y aÃ±o" value={from} onChange={(e) => setFrom(e.target.value)} />
        <TextField label="Hasta" type="date" supportingText="DÃ­a, mes y aÃ±o" value={to} onChange={(e) => setTo(e.target.value)} />
      </div>
      {error && <Banner tone="error">{error}</Banner>}
      <div className="actions actions--inline">
        <Button type="submit" variant="tonal">
          Filtrar
        </Button>
        <Button variant="text" onClick={clear}>
          Limpiar
        </Button>
      </div>
    </Card>
  );
}

function sortRows(rows: StudentRow[], key: SortKey, asc: boolean): StudentRow[] {
  const sorted = [...rows].sort((a, b) => {
    if (key === 'name') return collator.compare(a.name, b.name);
    return (a.percentage ?? -1) - (b.percentage ?? -1);
  });
  return asc ? sorted : sorted.reverse();
}

const truncate = (s: string, n: number) => (s.length > n ? `${s.slice(0, n - 1)}â€¦` : s);

export default function DashboardPage() {
  const { gid = '' } = useParams();
  const [range, setRange] = useState<Range>({ from: '', to: '' });
  const [sortKey, setSortKey] = useState<SortKey>('name');
  const [asc, setAsc] = useState(true);
  const dashboard = useDashboard(gid, range);
  const colors = useChartColors();
  const data = dashboard.data;

  const toggleSort = (key: SortKey) => {
    if (key === sortKey) setAsc(!asc);
    else {
      setSortKey(key);
      setAsc(true);
    }
  };
  const sortIndicator = (key: SortKey) => (sortKey === key ? (asc ? ' â–²' : ' â–¼') : '');
  const ariaSort = (key: SortKey) =>
    sortKey === key ? (asc ? 'ascending' : 'descending') : 'none';

  const rows = data ? sortRows(data.students, sortKey, asc) : [];
  const chartData = (data?.students ?? []).map((s) => ({
    name: s.name,
    percentage: s.percentage ?? 0,
  }));
  const lowCount = (data?.students ?? []).filter((s) => isLow(s.percentage)).length;

  return (
    <section className="page">
      <div>
        <ButtonLink to={`/groups/${gid}`} variant="text" icon="arrowBack">
          Volver al grupo
        </ButtonLink>
      </div>
      <h1>Dashboard de asistencia</h1>
      <RangeFilter onApply={setRange} />
      {dashboard.isPending && <Loading>Cargandoâ€¦</Loading>}
      <ErrorMessage error={dashboard.error} />
      {data && (
        <>
          {data.groupPercentage == null ? (
            <p>Sin sesiones registradas</p>
          ) : (
            <div className={styles.metrics}>
              <Card variant="elevated" as="div" className={styles.metric}>
                <p className={styles.metricBody}>
                  <span className="md-label-large muted">Asistencia del grupo</span>
                  <strong className={styles.metricValue}>{fmt(data.groupPercentage)}</strong>
                </p>
              </Card>
              <Card variant="elevated" as="div" className={styles.metric}>
                <p className={styles.metricBody}>
                  <span className="md-label-large muted">Sesiones cerradas</span>
                  <strong className={styles.metricValue}>{data.closedSessions}</strong>
                </p>
              </Card>
              <Card variant="elevated" as="div" className={styles.metric}>
                <p className={styles.metricBody}>
                  <span className="md-label-large muted">Alumnos por debajo de 80 %</span>
                  <strong className={lowCount > 0 ? styles.metricLow : styles.metricValue}>
                    {lowCount}
                  </strong>
                </p>
              </Card>
            </div>
          )}

          <Card as="section" variant="elevated" aria-label="Asistencia por alumno" className="stack">
            <div className="row row-between">
              <h2>Alumnos</h2>
              {/* En compacto la tabla se apila y oculta sus encabezados: el orden se elige con chips. */}
              <div className={styles.sortChips} role="group" aria-label="Ordenar alumnos">
                <Chip
                  variant="filter"
                  selected={sortKey === 'name'}
                  onClick={() => toggleSort('name')}
                >
                  Nombre{sortIndicator('name')}
                </Chip>
                <Chip
                  variant="filter"
                  selected={sortKey === 'percentage'}
                  onClick={() => toggleSort('percentage')}
                >
                  Porcentaje{sortIndicator('percentage')}
                </Chip>
              </div>
            </div>
            <Table stack className={styles.table}>
              <thead>
                <tr>
                  <th>MatrÃ­cula</th>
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
                    <tr key={s.matricula} data-low={low || undefined}>
                      <td data-label="MatrÃ­cula" className={styles.cMat}>
                        {s.matricula}
                      </td>
                      <td data-label="Nombre" className={styles.cName}>
                        {s.name}
                      </td>
                      <td data-label="Presente" className={styles.cCount}>
                        {s.present}
                      </td>
                      <td data-label="Retardo" className={styles.cCount}>
                        {s.late}
                      </td>
                      <td data-label="Ausente" className={styles.cCount}>
                        {s.absent}
                      </td>
                      <td data-label="Justificado" className={styles.cCount}>
                        {s.excused}
                      </td>
                      <td data-label="Sesiones" className={styles.cSessions}>
                        {s.sessions}
                      </td>
                      <td data-label="%" className={styles.cPercent}>
                        <span className={styles.percent}>
                          {fmt(s.percentage)}
                          {low && (
                            <span className={styles.lowTag}>
                              <Icon name="warning" size={16} /> Menor a 80 %
                            </span>
                          )}
                        </span>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </Table>
          </Card>

          {chartData.length > 0 && (
            <Card as="section" variant="elevated" className="stack" aria-labelledby="chart-title">
              <h2 id="chart-title">Asistencia por alumno</h2>
              <div
                className={styles.chart}
                style={{ height: Math.max(240, chartData.length * 36 + 72) }}
                role="img"
                aria-label="GrÃ¡fica de asistencia por alumno"
              >
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart
                    data={chartData}
                    layout="vertical"
                    margin={{ top: 28, right: 24, bottom: 8, left: 0 }}
                  >
                    <CartesianGrid stroke={colors.grid} strokeOpacity={0.35} horizontal={false} />
                    <XAxis
                      type="number"
                      domain={[0, 100]}
                      tickFormatter={(v) => `${v} %`}
                      tick={{ fill: colors.text, fontSize: 12 }}
                      stroke={colors.grid}
                    />
                    <YAxis
                      type="category"
                      dataKey="name"
                      width={104}
                      tickFormatter={(v: string) => truncate(v, 14)}
                      tick={{ fill: colors.text, fontSize: 12 }}
                      stroke={colors.grid}
                    />
                    <Tooltip
                      formatter={(v) => `${Number(v).toFixed(1)} %`}
                      contentStyle={{
                        background: colors.tooltipBg,
                        color: colors.tooltipText,
                        border: `1px solid ${colors.grid}`,
                        borderRadius: 8,
                      }}
                      itemStyle={{ color: colors.tooltipText }}
                      cursor={{ fill: colors.grid, opacity: 0.3 }}
                    />
                    <ReferenceLine
                      x={LOW_ATTENDANCE}
                      stroke={colors.line}
                      strokeWidth={3}
                      strokeDasharray="8 4"
                      ifOverflow="visible"
                      label={{
                        value: 'Meta 80 %',
                        fill: colors.line,
                        fontSize: 12,
                        fontWeight: 700,
                        position: 'insideTopRight',
                        offset: 6,
                      }}
                    />
                    <Bar dataKey="percentage" name="Asistencia" radius={[0, 4, 4, 0]} isAnimationActive={false}>
                      {chartData.map((d, i) => (
                        <Cell
                          key={`${i}-${d.name}`}
                          fill={d.percentage < LOW_ATTENDANCE ? colors.low : colors.ok}
                        />
                      ))}
                    </Bar>
                  </BarChart>
                </ResponsiveContainer>
              </div>
              <p className="md-body-small muted">
                Barras en rojo: alumnos por debajo de 80 %. La lÃ­nea gruesa discontinua marca la meta de 80 %.
              </p>
            </Card>
          )}
        </>
      )}
    </section>
  );
}
