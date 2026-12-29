import { useMemo } from 'react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { EmptyState } from './EmptyState';
import type { Incident } from '../lib/types';

interface HourBucket {
  hour: number;
  label: string;
  rangeLabel: string;
  warning: number;
  critical: number;
  total: number;
}

interface CustomTooltipProps {
  active?: boolean;
  payload?: Array<{ payload: HourBucket }>;
}

function IncidentChartTooltip({ active, payload }: CustomTooltipProps) {
  if (!active || !payload || payload.length === 0) return null;
  const row = payload[0].payload;
  return (
    <div
      style={{
        backgroundColor: 'var(--bg-surface)',
        border: '1px solid var(--border-strong)',
        borderRadius: '10px',
        padding: '10px 12px',
        boxShadow: 'var(--shadow-floating)',
        minWidth: '156px',
        fontSize: '12px',
        color: 'var(--text-primary)',
      }}
    >
      <div className="mono" style={{ fontWeight: 600, marginBottom: '6px', color: 'var(--text-primary)' }}>
        {row.rangeLabel}
      </div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '3px' }}>
        <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', color: 'var(--text-secondary)' }}>
          <span style={{ width: '8px', height: '8px', borderRadius: '2px', background: 'var(--chart-bar-critical)', display: 'inline-block' }} />
          Critical
        </span>
        <span className="mono" style={{ fontWeight: 600 }}>{row.critical}</span>
      </div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '6px' }}>
        <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', color: 'var(--text-secondary)' }}>
          <span style={{ width: '8px', height: '8px', borderRadius: '2px', background: 'var(--chart-bar-warning)', display: 'inline-block' }} />
          Warning
        </span>
        <span className="mono" style={{ fontWeight: 600 }}>{row.warning}</span>
      </div>
      <div
        style={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          paddingTop: '5px',
          borderTop: '1px solid var(--border-default)',
        }}
      >
        <span style={{ color: 'var(--text-muted)' }}>Total</span>
        <span className="mono" style={{ fontWeight: 700 }}>{row.total}</span>
      </div>
    </div>
  );
}

export function IncidentActivityChart({
  incidents,
  height = 248,
  emptyMessage = 'No events recorded in the selected date range.',
}: {
  incidents: Incident[];
  height?: number;
  emptyMessage?: string;
}) {
  const { data, warningTotal, criticalTotal } = useMemo(() => {
    const buckets: HourBucket[] = Array.from({ length: 24 }, (_, hour) => ({
      hour,
      label: `${String(hour).padStart(2, '0')}:00`,
      rangeLabel: `${String(hour).padStart(2, '0')}:00 - ${String(hour).padStart(2, '0')}:59`,
      warning: 0,
      critical: 0,
      total: 0,
    }));

    let warn = 0;
    let crit = 0;
    for (const ev of incidents) {
      const hr = new Date(ev.eventTimestamp).getHours();
      if (hr >= 0 && hr < 24) {
        if (ev.fatigueLevel === 'CRITICAL') {
          buckets[hr].critical += 1;
          buckets[hr].total += 1;
          crit += 1;
        } else if (ev.fatigueLevel === 'WARNING') {
          buckets[hr].warning += 1;
          buckets[hr].total += 1;
          warn += 1;
        }
      }
    }
    return { data: buckets, warningTotal: warn, criticalTotal: crit };
  }, [incidents]);

  if (warningTotal === 0 && criticalTotal === 0) {
    return <EmptyState message={emptyMessage} />;
  }

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
      <div
        style={{
          display: 'flex',
          alignItems: 'center',
          gap: '16px',
          flexWrap: 'wrap',
          fontSize: '12.5px',
          color: 'var(--text-secondary)',
        }}
      >
        <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
          <span style={{ width: '10px', height: '10px', borderRadius: '3px', background: 'var(--chart-bar-warning)', display: 'inline-block' }} />
          Warning
          <strong className="mono" style={{ color: 'var(--text-primary)' }}>{warningTotal}</strong>
        </span>
        <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
          <span style={{ width: '10px', height: '10px', borderRadius: '3px', background: 'var(--chart-bar-critical)', display: 'inline-block' }} />
          Critical
          <strong className="mono" style={{ color: 'var(--text-primary)' }}>{criticalTotal}</strong>
        </span>
      </div>

      <ResponsiveContainer width="100%" height={height}>
        <BarChart data={data} margin={{ top: 4, right: 8, left: -12, bottom: 4 }} barCategoryGap="26%">
          <CartesianGrid strokeDasharray="3 3" stroke="var(--border-default)" vertical={false} />
          <XAxis
            dataKey="label"
            stroke="var(--border-default)"
            tick={{ fill: 'var(--text-muted)', fontSize: 11 }}
            tickLine={false}
            interval={2}
          />
          <YAxis
            stroke="var(--border-default)"
            tick={{ fill: 'var(--text-muted)', fontSize: 11 }}
            tickLine={false}
            axisLine={false}
            allowDecimals={false}
            width={40}
          />
          <Tooltip content={<IncidentChartTooltip />} cursor={{ fill: 'var(--bg-surface-subtle)', opacity: 0.7 }} />
          <Bar
            dataKey="warning"
            name="Warning"
            stackId="events"
            fill="var(--chart-bar-warning)"
            maxBarSize={24}
          />
          <Bar
            dataKey="critical"
            name="Critical"
            stackId="events"
            fill="var(--chart-bar-critical)"
            radius={[4, 4, 0, 0]}
            maxBarSize={24}
          />
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}
