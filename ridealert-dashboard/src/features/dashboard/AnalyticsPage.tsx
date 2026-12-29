import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Activity,
  AlertOctagon,
  AlertTriangle,
  BarChart3,
  Clock,
  Moon,
  RefreshCw,
} from 'lucide-react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Legend,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { getFleetIncidents } from '../../services/fleetApi';
import { dayRangeToUtcIso, getBrowserZoneId, getLocalDateString, isValidDateString } from '../../lib/dateUtils';
import { parseApiError } from '../../lib/apiClient';
import { EmptyState } from '../../components/EmptyState';
import {
  Banner,
  FreshnessLabel,
  MetricCard,
  PageHeader,
  Skeleton,
  StatusBadge,
} from '../../components/ui';
import type { Incident } from '../../lib/types';

const PAGE_SIZE = 100;
const MAX_PAGES = 5;
const MAX_RANGE_DAYS = 90;

function shiftLocalDate(baseDateStr: string, deltaDays: number): string {
  const [y, m, d] = baseDateStr.split('-').map(Number);
  const dt = new Date(y, m - 1, d);
  dt.setDate(dt.getDate() + deltaDays);
  return getLocalDateString(dt);
}

function diffDaysInclusive(fromDate: string, toDate: string): number {
  const [y1, m1, d1] = fromDate.split('-').map(Number);
  const [y2, m2, d2] = toDate.split('-').map(Number);
  const a = Date.UTC(y1, m1 - 1, d1);
  const b = Date.UTC(y2, m2 - 1, d2);
  return Math.floor((b - a) / 86_400_000) + 1;
}

export default function AnalyticsPage() {
  const today = getLocalDateString();
  const zoneId = getBrowserZoneId();
  const [fromDate, setFromDate] = useState(() => shiftLocalDate(today, -6));
  const [toDate, setToDate] = useState(today);
  const [incidents, setIncidents] = useState<Incident[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [truncated, setTruncated] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [rangeError, setRangeError] = useState<string | null>(null);
  const [lastUpdated, setLastUpdated] = useState<Date | null>(null);

  const loadAnalytics = useCallback(async () => {
    if (!isValidDateString(fromDate) || !isValidDateString(toDate)) {
      setRangeError('Select valid start and end dates.');
      setLoading(false);
      return;
    }
    if (fromDate > toDate) {
      setRangeError('Start date must be on or before end date.');
      setLoading(false);
      return;
    }
    const span = diffDaysInclusive(fromDate, toDate);
    if (span > MAX_RANGE_DAYS) {
      setRangeError(`Date range cannot exceed ${MAX_RANGE_DAYS} days.`);
      setLoading(false);
      return;
    }

    setRangeError(null);
    setError(null);
    setLoading(true);
    try {
      const { from } = dayRangeToUtcIso(fromDate);
      const { to } = dayRangeToUtcIso(toDate);

      const firstPage = await getFleetIncidents({ from, to, page: 0, size: PAGE_SIZE });
      const collected: Incident[] = [...firstPage.content];
      const total = firstPage.totalElements;
      const remainingPages = Math.min(firstPage.totalPages, MAX_PAGES) - 1;

      if (remainingPages > 0) {
        const rest = await Promise.all(
          Array.from({ length: remainingPages }, (_, idx) =>
            getFleetIncidents({ from, to, page: idx + 1, size: PAGE_SIZE })
          )
        );
        for (const pageRes of rest) {
          collected.push(...pageRes.content);
        }
      }

      setIncidents(collected);
      setTotalElements(total);
      setTruncated(collected.length < total);
      setLastUpdated(new Date());
    } catch (err) {
      setError(parseApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [fromDate, toDate]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void loadAnalytics();
    }, 0);
    return () => window.clearTimeout(timer);
  }, [loadAnalytics]);

  const applyPreset = (days: number) => {
    setToDate(today);
    setFromDate(shiftLocalDate(today, -(days - 1)));
  };

  const summaryCounts = useMemo(() => {
    let warning = 0;
    let critical = 0;
    let lowLight = 0;
    let facial = 0;
    let motion = 0;
    let both = 0;

    for (const ev of incidents) {
      if (ev.fatigueLevel === 'WARNING') warning += 1;
      if (ev.fatigueLevel === 'CRITICAL') critical += 1;
      if (ev.lightCondition === 'LOW') lowLight += 1;
      if (ev.primarySignal === 'FACIAL') facial += 1;
      else if (ev.primarySignal === 'MOTION') motion += 1;
      else if (ev.primarySignal === 'BOTH') both += 1;
    }

    return {
      total: incidents.length,
      warning,
      critical,
      lowLight,
      facial,
      motion,
      both,
    };
  }, [incidents]);

  const dailyData = useMemo(() => {
    const byDay = new Map<string, { date: string; warning: number; critical: number; total: number }>();
    const span = diffDaysInclusive(fromDate, toDate);
    if (span > 0 && span <= MAX_RANGE_DAYS) {
      for (let i = 0; i < span; i += 1) {
        const day = shiftLocalDate(fromDate, i);
        byDay.set(day, { date: day, warning: 0, critical: 0, total: 0 });
      }
    }

    for (const ev of incidents) {
      const localDay = getLocalDateString(new Date(ev.eventTimestamp));
      const row = byDay.get(localDay) ?? { date: localDay, warning: 0, critical: 0, total: 0 };
      if (ev.fatigueLevel === 'WARNING') row.warning += 1;
      if (ev.fatigueLevel === 'CRITICAL') row.critical += 1;
      row.total += 1;
      byDay.set(localDay, row);
    }

    return Array.from(byDay.values()).sort((a, b) => a.date.localeCompare(b.date));
  }, [incidents, fromDate, toDate]);

  const hourlyData = useMemo(() => {
    const buckets = Array.from({ length: 24 }, (_, hour) => ({
      hourLabel: `${String(hour).padStart(2, '0')}:00`,
      events: 0,
    }));
    for (const ev of incidents) {
      const hr = new Date(ev.eventTimestamp).getHours();
      if (hr >= 0 && hr < 24) {
        buckets[hr].events += 1;
      }
    }
    return buckets;
  }, [incidents]);

  const tooltipStyle = {
    backgroundColor: 'var(--bg-surface)',
    border: '1px solid var(--border-strong)',
    borderRadius: '10px',
    color: 'var(--text-primary)',
  };

  return (
    <>
      <PageHeader
        title="Safety analytics"
        subtitle={`Raw fatigue event counts from recorded incidents (${zoneId}). Driving-hour exposure normalization is not yet available from the backend API.`}
        actions={
          <>
            <FreshnessLabel lastUpdated={lastUpdated} />
            <button
              type="button"
              className="ra-btn ra-btn-sm"
              onClick={() => void loadAnalytics()}
              disabled={loading}
            >
              <RefreshCw size={14} aria-hidden="true" />
              <span>Refresh</span>
            </button>
          </>
        }
      />

      <div className="ra-card">
        <div className="ra-filter-bar" style={{ justifyContent: 'space-between' }}>
          <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap', alignItems: 'center' }}>
            <button type="button" className="ra-btn ra-btn-sm" onClick={() => applyPreset(7)}>
              Last 7 days
            </button>
            <button type="button" className="ra-btn ra-btn-sm" onClick={() => applyPreset(30)}>
              Last 30 days
            </button>
            <button type="button" className="ra-btn ra-btn-sm" onClick={() => applyPreset(90)}>
              Last 90 days
            </button>
          </div>
          <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap', alignItems: 'center' }}>
            <label htmlFor="analytics-from" style={{ fontSize: '13px', color: 'var(--text-secondary)' }}>
              From
            </label>
            <input
              id="analytics-from"
              type="date"
              className="ra-input"
              style={{ width: 'auto', minHeight: '34px' }}
              value={fromDate}
              max={toDate || today}
              onChange={(e) => setFromDate(e.target.value)}
            />
            <label htmlFor="analytics-to" style={{ fontSize: '13px', color: 'var(--text-secondary)' }}>
              To
            </label>
            <input
              id="analytics-to"
              type="date"
              className="ra-input"
              style={{ width: 'auto', minHeight: '34px' }}
              value={toDate}
              min={fromDate}
              max={today}
              onChange={(e) => setToDate(e.target.value)}
            />
          </div>
        </div>
        {rangeError && (
          <div style={{ marginTop: '12px' }}>
            <Banner tone="amber">{rangeError}</Banner>
          </div>
        )}
      </div>

      {error && (
        <Banner
          tone="critical"
          action={
            <button type="button" className="ra-btn ra-btn-sm" onClick={() => void loadAnalytics()}>
              Retry
            </button>
          }
        >
          {error}
        </Banner>
      )}

      {truncated && (
        <Banner tone="amber">
          Showing the first {incidents.length} of {totalElements} events in this date range (client cap of {MAX_PAGES * PAGE_SIZE} events). Narrow the date range for complete totals.
        </Banner>
      )}

      <section aria-label="Analytics summary metrics" className="ra-kpi-grid">
        {loading ? (
          <>
            <div className="ra-card"><Skeleton height={74} /></div>
            <div className="ra-card"><Skeleton height={74} /></div>
            <div className="ra-card"><Skeleton height={74} /></div>
            <div className="ra-card"><Skeleton height={74} /></div>
          </>
        ) : (
          <>
            <MetricCard
              label="Loaded events"
              value={summaryCounts.total}
              meta={truncated ? `Capped from ${totalElements} total` : `${fromDate} to ${toDate}`}
              icon={<Activity size={15} aria-hidden="true" style={{ color: 'var(--text-muted)' }} />}
            />
            <MetricCard
              label="Warning events"
              value={summaryCounts.warning}
              meta="Moderate fatigue detections"
              tone={summaryCounts.warning > 0 ? 'amber' : 'default'}
              icon={<AlertTriangle size={15} aria-hidden="true" style={{ color: 'var(--text-muted)' }} />}
            />
            <MetricCard
              label="Critical events"
              value={summaryCounts.critical}
              meta="High-severity detections"
              tone={summaryCounts.critical > 0 ? 'critical' : 'default'}
              icon={<AlertOctagon size={15} aria-hidden="true" style={{ color: 'var(--text-muted)' }} />}
            />
            <MetricCard
              label="Low-light events"
              value={summaryCounts.lowLight}
              meta="Recorded under low light condition"
              icon={<Moon size={15} aria-hidden="true" style={{ color: 'var(--text-muted)' }} />}
            />
          </>
        )}
      </section>

      {loading ? (
        <div className="ra-card"><Skeleton height={280} /></div>
      ) : rangeError ? (
        <div className="ra-card">
          <EmptyState
            title="Adjust date range"
            message={rangeError}
          />
        </div>
      ) : incidents.length === 0 ? (
        <div className="ra-card">
          <EmptyState
            title="No events in selected range"
            message={`No fatigue events were recorded between ${fromDate} and ${toDate}.`}
          />
        </div>
      ) : (
        <>
          <section className="ra-grid-overview">
            <div className="ra-card">
              <div className="ra-card-header">
                <div>
                  <h2 className="ra-card-title">Events by day</h2>
                  <div className="ra-card-subtitle">Daily count of Warning and Critical events ({zoneId})</div>
                </div>
                <BarChart3 size={16} aria-hidden="true" style={{ color: 'var(--text-muted)' }} />
              </div>
              <ResponsiveContainer width="100%" height={260}>
                <BarChart data={dailyData} margin={{ top: 8, right: 16, left: 0, bottom: 8 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--border-default)" vertical={false} />
                  <XAxis
                    dataKey="date"
                    stroke="var(--text-muted)"
                    tick={{ fill: 'var(--text-muted)', fontSize: 11 }}
                    tickFormatter={(v: string) => v.slice(5)}
                  />
                  <YAxis
                    stroke="var(--text-muted)"
                    tick={{ fill: 'var(--text-muted)', fontSize: 12 }}
                    allowDecimals={false}
                    width={36}
                  />
                  <Tooltip
                    contentStyle={tooltipStyle}
                    labelStyle={{ color: 'var(--text-primary)', fontWeight: 600 }}
                    itemStyle={{ color: 'var(--text-secondary)' }}
                    cursor={{ fill: 'var(--bg-surface-hover)', opacity: 0.7 }}
                  />
                  <Legend />
                  <Bar dataKey="warning" name="Warning" stackId="a" fill="var(--chart-bar-warning)" radius={[0, 0, 0, 0]} />
                  <Bar dataKey="critical" name="Critical" stackId="a" fill="var(--chart-bar-critical)" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>

            <div className="ra-card">
              <div className="ra-card-header">
                <div>
                  <h2 className="ra-card-title">Signal breakdown</h2>
                  <div className="ra-card-subtitle">Primary detection source across {incidents.length} loaded events</div>
                </div>
              </div>
              <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <span>Facial signal only</span>
                  <StatusBadge tone="neutral">{summaryCounts.facial}</StatusBadge>
                </div>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <span>Motion signal only</span>
                  <StatusBadge tone="neutral">{summaryCounts.motion}</StatusBadge>
                </div>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <span>Dual signal (both)</span>
                  <StatusBadge tone="amber">{summaryCounts.both}</StatusBadge>
                </div>
                <div
                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    paddingTop: '12px',
                    borderTop: '1px solid var(--border-default)',
                  }}
                >
                  <span>Low-light fallback events</span>
                  <StatusBadge tone={summaryCounts.lowLight > 0 ? 'amber' : 'neutral'}>
                    {summaryCounts.lowLight}
                  </StatusBadge>
                </div>
                <div style={{ fontSize: '12px', color: 'var(--text-muted)', marginTop: '4px' }}>
                  Normal-light events: {summaryCounts.total - summaryCounts.lowLight}
                </div>
              </div>
            </div>
          </section>

          <section className="ra-card">
            <div className="ra-card-header">
              <div>
                <h2 className="ra-card-title">Time-of-day distribution</h2>
                <div className="ra-card-subtitle">Event count by hour of day in {zoneId}</div>
              </div>
              <Clock size={16} aria-hidden="true" style={{ color: 'var(--text-muted)' }} />
            </div>
            <ResponsiveContainer width="100%" height={240}>
              <BarChart data={hourlyData} margin={{ top: 8, right: 16, left: 0, bottom: 8 }}>
                <CartesianGrid strokeDasharray="3 3" stroke="var(--border-default)" vertical={false} />
                <XAxis
                  dataKey="hourLabel"
                  stroke="var(--text-muted)"
                  tick={{ fill: 'var(--text-muted)', fontSize: 11 }}
                  interval={2}
                />
                <YAxis
                  stroke="var(--text-muted)"
                  tick={{ fill: 'var(--text-muted)', fontSize: 12 }}
                  allowDecimals={false}
                  width={36}
                />
                <Tooltip
                  contentStyle={tooltipStyle}
                  labelStyle={{ color: 'var(--text-primary)', fontWeight: 600 }}
                  itemStyle={{ color: 'var(--text-secondary)' }}
                  cursor={{ fill: 'var(--bg-surface-hover)', opacity: 0.7 }}
                />
                <Bar dataKey="events" name="Events" fill="var(--chart-bar-neutral)" radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </section>

          <section className="ra-card">
            <div className="ra-card-header">
              <div>
                <h2 className="ra-card-title">Daily summary table</h2>
                <div className="ra-card-subtitle">Accessible numeric breakdown of events per day ({zoneId})</div>
              </div>
            </div>
            <div className="ra-table-wrap">
              <table className="ra-table">
                <thead>
                  <tr>
                    <th>Date</th>
                    <th>Warning</th>
                    <th>Critical</th>
                    <th>Total</th>
                  </tr>
                </thead>
                <tbody>
                  {dailyData.map((row) => (
                    <tr key={row.date}>
                      <td className="mono">{row.date}</td>
                      <td className="mono">{row.warning}</td>
                      <td className="mono">{row.critical}</td>
                      <td className="mono" style={{ fontWeight: 600 }}>{row.total}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>
        </>
      )}
    </>
  );
}
