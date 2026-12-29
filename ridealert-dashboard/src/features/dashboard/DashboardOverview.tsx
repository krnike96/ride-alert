import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Activity,
  AlertOctagon,
  AlertTriangle,
  ArrowRight,
  Bell,
  RefreshCw,
  Users,
} from 'lucide-react';
import { getFleetIncidents, getFleetSummary } from '../../services/fleetApi';
import { useRealtime } from '../../contexts/realtimeContextStore';
import { dayRangeToUtcIso, getBrowserZoneId, getLocalDateString, isValidDateString } from '../../lib/dateUtils';
import { parseApiError } from '../../lib/apiClient';
import { EmptyState } from '../../components/EmptyState';
import { IncidentActivityChart } from '../../components/IncidentChart';
import { NavigateButton } from '../../components/NavigateButton';
import {
  Banner,
  FreshnessLabel,
  MetricCard,
  PageHeader,
  SeverityBadge,
  Skeleton,
  StatusBadge,
} from '../../components/ui';
import IncidentMap from './IncidentMap';
import type { FleetSummary, Incident } from '../../lib/types';

export default function DashboardOverview() {
  const today = getLocalDateString();
  const zoneId = getBrowserZoneId();
  const [selectedDate, setSelectedDate] = useState(today);
  const [summary, setSummary] = useState<FleetSummary | null>(null);
  const [incidents, setIncidents] = useState<Incident[]>([]);
  const [totalIncidents, setTotalIncidents] = useState(0);
  const [loading, setLoading] = useState(true);
  const [fetchError, setFetchError] = useState<string | null>(null);
  const [lastUpdated, setLastUpdated] = useState<Date | null>(null);
  const requestSeqRef = useRef(0);
  const { subscribe, status } = useRealtime();

  const fetchData = useCallback(async () => {
    if (!isValidDateString(selectedDate)) return;
    const seq = ++requestSeqRef.current;
    try {
      setFetchError(null);
      const { from, to } = dayRangeToUtcIso(selectedDate);
      const [sumData, incPage] = await Promise.all([
        getFleetSummary(selectedDate),
        getFleetIncidents({ from, to, page: 0, size: 100 }),
      ]);
      if (seq !== requestSeqRef.current) return;
      setSummary(sumData);
      setIncidents(incPage.content);
      setTotalIncidents(incPage.totalElements);
      setLastUpdated(new Date());
    } catch (err) {
      if (seq !== requestSeqRef.current) return;
      setFetchError(parseApiError(err).message);
    } finally {
      if (seq === requestSeqRef.current) {
        setLoading(false);
      }
    }
  }, [selectedDate]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void fetchData();
    }, 0);
    return () => window.clearTimeout(timer);
  }, [fetchData]);

  useEffect(() => {
    let debounceTimer: number | null = null;
    const scheduleRefresh = () => {
      if (debounceTimer !== null) window.clearTimeout(debounceTimer);
      debounceTimer = window.setTimeout(() => {
        void fetchData();
      }, 350);
    };
    const unsubEvents = subscribe('events', scheduleRefresh);
    const unsubTrips = subscribe('trips', scheduleRefresh);
    const unsubAlerts = subscribe('alerts', scheduleRefresh);
    return () => {
      if (debounceTimer !== null) window.clearTimeout(debounceTimer);
      unsubEvents();
      unsubTrips();
      unsubAlerts();
    };
  }, [subscribe, fetchData]);

  const signalBreakdown = useMemo(() => {
    const counts = { FACIAL: 0, MOTION: 0, BOTH: 0, LOW: 0 };
    for (const ev of incidents) {
      if (ev.primarySignal in counts) {
        counts[ev.primarySignal] += 1;
      }
      if (ev.lightCondition === 'LOW') counts.LOW += 1;
    }
    return counts;
  }, [incidents]);

  const isToday = selectedDate === today;

  return (
    <>
      <PageHeader
        title="Fleet overview"
        subtitle={`${isToday ? 'Live operational summary' : `Historical summary for ${selectedDate}`} (${zoneId})`}
        actions={
          <>
            <FreshnessLabel lastUpdated={lastUpdated} />
            <label htmlFor="overview-date" className="sr-only">
              Select date
            </label>
            <input
              type="date"
              id="overview-date"
              value={selectedDate}
              onChange={(e) => {
                if (isValidDateString(e.target.value)) {
                  setLoading(true);
                  setSelectedDate(e.target.value);
                }
              }}
              max={today}
              className="ra-input"
              style={{ width: 'auto', minHeight: '34px' }}
            />
            <button
              type="button"
              className="ra-btn ra-btn-sm"
              onClick={() => {
                setLoading(true);
                void fetchData();
              }}
            >
              <RefreshCw size={14} aria-hidden="true" />
              <span>Refresh</span>
            </button>
          </>
        }
      />

      {(status === 'DISCONNECTED' || status === 'RECONNECTING') && (
        <Banner tone="neutral">
          {status === 'RECONNECTING'
            ? 'Real-time connection interrupted. Reconnecting while showing last fetched values.'
            : 'Real-time connection is unavailable. Showing last fetched values until reconnected.'}
        </Banner>
      )}

      {totalIncidents > incidents.length && (
        <Banner tone="amber">
          Charts and map preview show the latest {incidents.length} of {totalIncidents} events on {selectedDate}. KPI cards reflect full backend totals.
        </Banner>
      )}

      {fetchError && (
        <Banner
          tone="critical"
          action={
            <button type="button" className="ra-btn ra-btn-sm" onClick={() => void fetchData()}>
              Retry
            </button>
          }
        >
          {fetchError}
        </Banner>
      )}

      {(summary?.unacknowledgedAlerts ?? 0) > 0 && (
        <Banner
          tone="critical"
          action={
            <Link to="/alerts" className="ra-btn ra-btn-sm ra-btn-danger">
              Review alerts
              <ArrowRight size={14} aria-hidden="true" />
            </Link>
          }
        >
          <strong>{summary?.unacknowledgedAlerts}</strong> unacknowledged critical alert
          {summary?.unacknowledgedAlerts === 1 ? '' : 's'} awaiting operator review.
        </Banner>
      )}

      <section aria-label="Fleet key metrics" className="ra-kpi-grid">
        {loading && !summary ? (
          <>
            <div className="ra-card"><Skeleton height={74} /></div>
            <div className="ra-card"><Skeleton height={74} /></div>
            <div className="ra-card"><Skeleton height={74} /></div>
            <div className="ra-card"><Skeleton height={74} /></div>
          </>
        ) : (
          <>
            <MetricCard
              label="Active drivers"
              value={summary?.activeDrivers ?? 0}
              meta="Trips active in last 2 hours"
              icon={<Users size={15} aria-hidden="true" style={{ color: 'var(--text-muted)' }} />}
            />
            <MetricCard
              label="Fatigue flags"
              value={summary?.fatigueFlags ?? 0}
              meta={`Warnings and critical on ${selectedDate}`}
              tone={(summary?.fatigueFlags ?? 0) > 0 ? 'amber' : 'default'}
              icon={<AlertTriangle size={15} aria-hidden="true" style={{ color: 'var(--text-muted)' }} />}
            />
            <MetricCard
              label="Critical events"
              value={summary?.criticalEvents ?? 0}
              meta={`Recorded on ${selectedDate}`}
              tone={(summary?.criticalEvents ?? 0) > 0 ? 'critical' : 'default'}
              icon={<AlertOctagon size={15} aria-hidden="true" style={{ color: 'var(--text-muted)' }} />}
            />
            <MetricCard
              label="Open alerts"
              value={summary?.unacknowledgedAlerts ?? 0}
              meta="Company-wide awaiting review"
              tone={(summary?.unacknowledgedAlerts ?? 0) > 0 ? 'critical' : 'default'}
              icon={<Bell size={15} aria-hidden="true" style={{ color: 'var(--text-muted)' }} />}
            />
          </>
        )}
      </section>

      <section className="ra-grid-overview">
        <div className="ra-card" style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
          <div className="ra-card-header" style={{ marginBottom: 0 }}>
            <div>
              <h2 className="ra-card-title">Incident locations</h2>
              <div className="ra-card-subtitle">
                Event coordinates recorded for {selectedDate} (not continuous vehicle GPS)
              </div>
            </div>
            <Link to="/live" className="ra-btn ra-btn-sm">
              Open map view
              <ArrowRight size={14} aria-hidden="true" />
            </Link>
          </div>
          <div style={{ height: '360px' }}>
            <IncidentMap events={incidents} />
          </div>
        </div>

        <div className="ra-card" style={{ display: 'flex', flexDirection: 'column' }}>
          <div className="ra-card-header">
            <div>
              <h2 className="ra-card-title">Recent safety events</h2>
              <div className="ra-card-subtitle">Latest 6 events on {selectedDate}</div>
            </div>
            <Link to="/events" className="ra-btn ra-btn-sm ra-btn-ghost">
              View all
            </Link>
          </div>

          {loading && incidents.length === 0 ? (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
              <Skeleton height={48} />
              <Skeleton height={48} />
              <Skeleton height={48} />
            </div>
          ) : incidents.length === 0 ? (
            <EmptyState
              title="No safety events"
              message={`No warning or critical fatigue events were recorded on ${selectedDate}.`}
            />
          ) : (
            <div className="ra-event-list">
              {incidents.slice(0, 6).map((event) => (
                <div key={event.id} className="ra-event-row">
                  <div style={{ minWidth: 0, display: 'flex', flexDirection: 'column', gap: '4px' }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                      <SeverityBadge level={event.fatigueLevel} />
                      <span style={{ fontWeight: 600, color: 'var(--text-primary)' }}>
                        {event.driverName}
                      </span>
                      {event.employeeCode && (
                        <span className="mono" style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                          {event.employeeCode}
                        </span>
                      )}
                    </div>
                    <div className="mono" style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                      {new Date(event.eventTimestamp).toLocaleTimeString()} | {event.primarySignal} | {event.lightCondition}
                    </div>
                  </div>
                  <NavigateButton latitude={event.latitude} longitude={event.longitude} />
                </div>
              ))}
            </div>
          )}
        </div>
      </section>

      <section className="ra-grid-overview">
        <div className="ra-card">
          <div className="ra-card-header">
            <div>
              <h2 className="ra-card-title">Events by hour</h2>
              <div className="ra-card-subtitle">
                Warning and critical event counts on {selectedDate} ({zoneId})
              </div>
            </div>
            <Activity size={16} aria-hidden="true" style={{ color: 'var(--text-muted)' }} />
          </div>
          {loading ? (
            <Skeleton height={248} />
          ) : (
            <IncidentActivityChart
              incidents={incidents}
              height={248}
              emptyMessage="No events recorded in the selected date range."
            />
          )}
        </div>

        <div className="ra-card">
          <div className="ra-card-header">
            <div>
              <h2 className="ra-card-title">Signal breakdown</h2>
              <div className="ra-card-subtitle">From {incidents.length} loaded events on {selectedDate}</div>
            </div>
          </div>
          <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <span>Facial signal</span>
              <StatusBadge tone="neutral">{signalBreakdown.FACIAL}</StatusBadge>
            </div>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <span>Motion signal</span>
              <StatusBadge tone="neutral">{signalBreakdown.MOTION}</StatusBadge>
            </div>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <span>Dual signal (both)</span>
              <StatusBadge tone="amber">{signalBreakdown.BOTH}</StatusBadge>
            </div>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', paddingTop: '12px', borderTop: '1px solid var(--border-default)' }}>
              <span>Low-light fallback events</span>
              <StatusBadge tone={signalBreakdown.LOW > 0 ? 'amber' : 'neutral'}>{signalBreakdown.LOW}</StatusBadge>
            </div>
          </div>
        </div>
      </section>
    </>
  );
}
