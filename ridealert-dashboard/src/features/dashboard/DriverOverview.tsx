import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, RefreshCw } from 'lucide-react';
import { getDriverOverview } from '../../services/fleetApi';
import { listTrips } from '../../services/tripsApi';
import { useRealtime } from '../../contexts/realtimeContextStore';
import { formatEnumLabel, getLocalDateString, isValidDateString } from '../../lib/dateUtils';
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
import type { DriverOverview as DriverOverviewData, TripItem } from '../../lib/types';

export default function DriverOverview() {
  const { driverId } = useParams<{ driverId: string }>();
  const today = getLocalDateString();
  const [selectedDate, setSelectedDate] = useState(today);
  const [tab, setTab] = useState<'OVERVIEW' | 'TRIPS' | 'EVENTS'>('OVERVIEW');
  const [overview, setOverview] = useState<DriverOverviewData | null>(null);
  const [trips, setTrips] = useState<TripItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [lastUpdated, setLastUpdated] = useState<Date | null>(null);
  const requestSeqRef = useRef(0);
  const { subscribe } = useRealtime();

  const fetchData = useCallback(async () => {
    if (!driverId || !isValidDateString(selectedDate)) return;
    const seq = ++requestSeqRef.current;
    try {
      setError(null);
      const [ov, tripPage] = await Promise.all([
        getDriverOverview(driverId, selectedDate),
        listTrips({ driverId, page: 0, size: 25 }),
      ]);
      if (seq !== requestSeqRef.current) return;
      setOverview(ov);
      setTrips(tripPage.content);
      setLastUpdated(new Date());
    } catch (err) {
      if (seq !== requestSeqRef.current) return;
      setError(parseApiError(err).message);
    } finally {
      if (seq === requestSeqRef.current) {
        setLoading(false);
      }
    }
  }, [driverId, selectedDate]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void fetchData();
    }, 0);
    return () => window.clearTimeout(timer);
  }, [fetchData]);

  useEffect(() => {
    const unsubEvents = subscribe('events', (payload) => {
      if ((payload as { driverId?: string })?.driverId === driverId) void fetchData();
    });
    const unsubTrips = subscribe('trips', (payload) => {
      if ((payload as { driverId?: string })?.driverId === driverId) void fetchData();
    });
    return () => {
      unsubEvents();
      unsubTrips();
    };
  }, [subscribe, driverId, fetchData]);

  const incidents = useMemo(() => overview?.incidents ?? [], [overview]);

  return (
    <>
      <div>
        <Link to="/drivers" className="ra-btn ra-btn-sm ra-btn-ghost">
          <ArrowLeft size={14} aria-hidden="true" />
          <span>Back to drivers</span>
        </Link>
      </div>

      <PageHeader
        title={overview?.driver.name ?? 'Driver profile'}
        subtitle={
          overview
            ? `Employee code ${overview.driver.employeeCode} | Default vehicle: ${formatEnumLabel(overview.driver.defaultVehicleType)}`
            : 'Loading driver record...'
        }
        actions={
          <>
            <FreshnessLabel lastUpdated={lastUpdated} />
            <input
              type="date"
              aria-label="Select date"
              value={selectedDate}
              max={today}
              onChange={(e) => {
                if (isValidDateString(e.target.value)) {
                  setLoading(true);
                  setSelectedDate(e.target.value);
                }
              }}
              className="ra-input"
              style={{ width: 'auto', minHeight: '34px' }}
            />
            <button type="button" className="ra-btn ra-btn-sm" onClick={() => void fetchData()}>
              <RefreshCw size={14} aria-hidden="true" />
              <span>Refresh</span>
            </button>
          </>
        }
      />

      {error && <Banner tone="critical">{error}</Banner>}

      <div className="ra-tabs" role="tablist" aria-label="Driver profile sections" style={{ alignSelf: 'flex-start' }}>
        {(['OVERVIEW', 'TRIPS', 'EVENTS'] as const).map((t) => (
          <button
            key={t}
            type="button"
            role="tab"
            aria-selected={tab === t}
            className={`ra-tab${tab === t ? ' active' : ''}`}
            onClick={() => setTab(t)}
          >
            {t === 'OVERVIEW' ? 'Overview' : t === 'TRIPS' ? `Trips (${trips.length})` : `Safety events (${incidents.length})`}
          </button>
        ))}
      </div>

      {tab === 'OVERVIEW' && (
        <>
          <section className="ra-kpi-grid">
            <MetricCard
              label="Driver status"
              value={overview?.status ?? 'INACTIVE'}
              meta="Based on trips active in last 2 hours"
              tone={overview?.status === 'ACTIVE' ? 'amber' : 'default'}
            />
            <MetricCard label="Trips" value={overview?.totalTrips ?? 0} meta={`On ${selectedDate}`} />
            <MetricCard
              label="Fatigue flags"
              value={overview?.fatigueFlags ?? 0}
              tone={(overview?.fatigueFlags ?? 0) > 0 ? 'amber' : 'default'}
              meta={`On ${selectedDate}`}
            />
            <MetricCard
              label="Critical events"
              value={overview?.criticalEvents ?? 0}
              tone={(overview?.criticalEvents ?? 0) > 0 ? 'critical' : 'default'}
              meta={`On ${selectedDate}`}
            />
          </section>

          <section className="ra-grid-overview">
            <div className="ra-card">
              <div className="ra-card-header">
                <div>
                  <h2 className="ra-card-title">Events by hour</h2>
                  <div className="ra-card-subtitle">Warning and critical counts on {selectedDate}</div>
                </div>
              </div>
              {loading ? (
                <Skeleton height={240} />
              ) : (
                <IncidentActivityChart
                  incidents={incidents}
                  height={240}
                  emptyMessage="No fatigue events recorded for this date."
                />
              )}
            </div>

            <div className="ra-card">
              <div className="ra-card-header">
                <h2 className="ra-card-title">Driver details</h2>
              </div>
              <dl style={{ margin: 0, display: 'grid', gridTemplateColumns: '120px 1fr', gap: '10px 12px', fontSize: '13px' }}>
                <dt style={{ color: 'var(--text-muted)' }}>Assigned vehicle</dt>
                <dd style={{ margin: 0 }}>
                  {overview?.driver.assignedVehicleRegistrationNumber ? (
                    <Link to="/vehicles" style={{ textDecoration: 'none' }}>
                      <StatusBadge tone="info">
                        {overview.driver.assignedVehicleRegistrationNumber}
                        {overview.driver.assignedVehicleType
                          ? ` (${formatEnumLabel(overview.driver.assignedVehicleType)})`
                          : ''}
                      </StatusBadge>
                    </Link>
                  ) : (
                    <span style={{ color: 'var(--text-muted)' }}>Not assigned</span>
                  )}
                </dd>
                <dt style={{ color: 'var(--text-muted)' }}>Licence</dt>
                <dd style={{ margin: 0 }}>
                  <StatusBadge tone={overview?.driver.hasLicence ? 'healthy' : 'amber'}>
                    {overview?.driver.hasLicence ? 'Valid' : 'Missing'}
                  </StatusBadge>
                </dd>
                <dt style={{ color: 'var(--text-muted)' }}>Contact</dt>
                <dd className="mono" style={{ margin: 0 }}>{overview?.driver.personalContact ?? 'Not set'}</dd>
                <dt style={{ color: 'var(--text-muted)' }}>Emergency</dt>
                <dd className="mono" style={{ margin: 0 }}>{overview?.driver.emergencyContact ?? 'Not set'}</dd>
                <dt style={{ color: 'var(--text-muted)' }}>Address</dt>
                <dd style={{ margin: 0 }}>{overview?.driver.address ?? 'Not set'}</dd>
              </dl>
            </div>
          </section>

          <div className="ra-card" style={{ height: '380px', display: 'flex', flexDirection: 'column', gap: '12px' }}>
            <h2 className="ra-card-title">Incident locations ({selectedDate})</h2>
            <div style={{ flex: 1 }}>
              <IncidentMap events={incidents} />
            </div>
          </div>
        </>
      )}

      {tab === 'TRIPS' && (
        <div className="ra-card-flush">
          {trips.length === 0 ? (
            <EmptyState title="No trips recorded" message="This driver has not started any trips yet." />
          ) : (
            <>
              <div style={{ padding: '10px 16px', fontSize: '12px', color: 'var(--text-muted)', borderBottom: '1px solid var(--border-default)' }}>
                Showing the latest 25 trips for this driver.
              </div>
              <div className="ra-table-wrap">
                <table className="ra-table">
                  <thead>
                    <tr>
                      <th>Start time</th>
                      <th>End time</th>
                      <th>Status</th>
                      <th>Trip ID</th>
                    </tr>
                  </thead>
                  <tbody>
                    {trips.map((trip) => (
                      <tr key={trip.id}>
                        <td className="mono">{new Date(trip.startTimestamp).toLocaleString()}</td>
                        <td className="mono">{trip.endTimestamp ? new Date(trip.endTimestamp).toLocaleString() : 'In progress'}</td>
                        <td>
                          <StatusBadge tone={trip.status === 'ACTIVE' ? 'amber' : 'neutral'}>
                            {trip.status}
                          </StatusBadge>
                        </td>
                        <td className="mono" style={{ fontSize: '12px', color: 'var(--text-muted)' }}>{trip.id}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </>
          )}
        </div>
      )}

      {tab === 'EVENTS' && (
        <div className="ra-card-flush">
          {incidents.length === 0 ? (
            <EmptyState title="No safety events" message={`No warning or critical events recorded on ${selectedDate}.`} />
          ) : (
            <div className="ra-table-wrap">
              <table className="ra-table">
                <thead>
                  <tr>
                    <th>Time</th>
                    <th>Severity</th>
                    <th>Signal</th>
                    <th>Light</th>
                    <th>Directions</th>
                  </tr>
                </thead>
                <tbody>
                  {incidents.map((ev) => (
                    <tr key={ev.id}>
                      <td className="mono">{new Date(ev.eventTimestamp).toLocaleString()}</td>
                      <td><SeverityBadge level={ev.fatigueLevel} /></td>
                      <td><StatusBadge tone="neutral">{ev.primarySignal}</StatusBadge></td>
                      <td><StatusBadge tone={ev.lightCondition === 'LOW' ? 'amber' : 'neutral'}>{ev.lightCondition}</StatusBadge></td>
                      <td><NavigateButton latitude={ev.latitude} longitude={ev.longitude} label="Maps" /></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}
    </>
  );
}
