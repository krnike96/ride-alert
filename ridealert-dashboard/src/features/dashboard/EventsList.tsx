import { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { Eye, RefreshCw } from 'lucide-react';
import { getFleetIncidents } from '../../services/fleetApi';
import { useRealtime } from '../../contexts/realtimeContextStore';
import { dayRangeToUtcIso, getBrowserZoneId, getLocalDateString, isValidDateString } from '../../lib/dateUtils';
import { parseApiError } from '../../lib/apiClient';
import { EmptyState } from '../../components/EmptyState';
import { NavigateButton } from '../../components/NavigateButton';
import {
  Banner,
  Drawer,
  FreshnessLabel,
  PageHeader,
  Pagination,
  SeverityBadge,
  Skeleton,
  StatusBadge,
} from '../../components/ui';
import type { FatigueLevel, Incident } from '../../lib/types';

export default function EventsList() {
  const today = getLocalDateString();
  const zoneId = getBrowserZoneId();
  const [selectedDate, setSelectedDate] = useState(today);
  const [severity, setSeverity] = useState<'' | FatigueLevel>('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const [events, setEvents] = useState<Incident[]>([]);
  const [selectedEvent, setSelectedEvent] = useState<Incident | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [lastUpdated, setLastUpdated] = useState<Date | null>(null);
  const requestSeqRef = useRef(0);
  const { subscribe } = useRealtime();

  const fetchEvents = useCallback(async () => {
    if (!isValidDateString(selectedDate)) return;
    const seq = ++requestSeqRef.current;
    setError(null);
    try {
      const { from, to } = dayRangeToUtcIso(selectedDate);
      const data = await getFleetIncidents({
        from,
        to,
        severity: severity || undefined,
        page,
        size: 20,
      });
      if (seq !== requestSeqRef.current) return;
      setEvents(data.content);
      setTotalPages(data.totalPages);
      setTotalElements(data.totalElements);
      setLastUpdated(new Date());
    } catch (err) {
      if (seq !== requestSeqRef.current) return;
      setError(parseApiError(err).message);
    } finally {
      if (seq === requestSeqRef.current) {
        setLoading(false);
      }
    }
  }, [selectedDate, severity, page]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void fetchEvents();
    }, 0);
    return () => window.clearTimeout(timer);
  }, [fetchEvents]);

  useEffect(() => {
    let debounceTimer: number | null = null;
    return subscribe('events', () => {
      if (debounceTimer !== null) window.clearTimeout(debounceTimer);
      debounceTimer = window.setTimeout(() => void fetchEvents(), 400);
    });
  }, [subscribe, fetchEvents]);

  return (
    <>
      <PageHeader
        title="Safety events"
        subtitle={`Warning and critical fatigue events for ${selectedDate} (${zoneId}).`}
        actions={
          <>
            <FreshnessLabel lastUpdated={lastUpdated} />
            <Link to="/alerts" className="ra-btn ra-btn-sm">
              Open alert queue
            </Link>
            <select
              aria-label="Filter by severity"
              value={severity}
              onChange={(e) => {
                setLoading(true);
                setPage(0);
                setSeverity(e.target.value as '' | FatigueLevel);
              }}
              className="ra-select"
              style={{ width: 'auto', minHeight: '34px' }}
            >
              <option value="">All severities</option>
              <option value="CRITICAL">Critical</option>
              <option value="WARNING">Warning</option>
            </select>
            <input
              type="date"
              aria-label="Select date"
              value={selectedDate}
              max={today}
              onChange={(e) => {
                if (isValidDateString(e.target.value)) {
                  setLoading(true);
                  setPage(0);
                  setSelectedDate(e.target.value);
                }
              }}
              className="ra-input"
              style={{ width: 'auto', minHeight: '34px' }}
            />
            <button type="button" className="ra-btn ra-btn-sm" onClick={() => void fetchEvents()}>
              <RefreshCw size={14} aria-hidden="true" />
              <span>Refresh</span>
            </button>
          </>
        }
      />

      {error && <Banner tone="critical">{error}</Banner>}

      <div className="ra-card-flush">
        {loading && events.length === 0 ? (
          <div style={{ padding: '20px', display: 'flex', flexDirection: 'column', gap: '12px' }}>
            <Skeleton height={44} />
            <Skeleton height={44} />
            <Skeleton height={44} />
          </div>
        ) : events.length === 0 ? (
          <EmptyState
            title="No safety events"
            message="No warning or critical fatigue events matched the selected date and severity filter."
          />
        ) : (
          <>
            <div className="ra-table-wrap">
              <table className="ra-table">
                <thead>
                  <tr>
                    <th>Time</th>
                    <th>Severity</th>
                    <th>Driver</th>
                    <th>Vehicle</th>
                    <th>Signal</th>
                    <th>Light</th>
                    <th>Location</th>
                    <th style={{ textAlign: 'right' }}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {events.map((event) => (
                    <tr key={event.id}>
                      <td className="mono">{new Date(event.eventTimestamp).toLocaleString()}</td>
                      <td><SeverityBadge level={event.fatigueLevel} /></td>
                      <td>
                        <div style={{ fontWeight: 600 }}>{event.driverName}</div>
                        {event.employeeCode && (
                          <div className="mono" style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                            {event.employeeCode}
                          </div>
                        )}
                      </td>
                      <td className="mono" style={{ fontSize: '12px', color: event.vehicleRegistrationNumber ? 'var(--text-primary)' : 'var(--text-muted)' }}>
                        {event.vehicleRegistrationNumber ?? 'Unlinked'}
                      </td>
                      <td><StatusBadge tone="neutral">{event.primarySignal}</StatusBadge></td>
                      <td>
                        <StatusBadge tone={event.lightCondition === 'LOW' ? 'amber' : 'neutral'}>
                          {event.lightCondition}
                        </StatusBadge>
                      </td>
                      <td className="mono" style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                        {event.latitude !== null && event.longitude !== null
                          ? `${event.latitude.toFixed(4)}, ${event.longitude.toFixed(4)}`
                          : 'Unavailable'}
                      </td>
                      <td style={{ textAlign: 'right' }}>
                        <div style={{ display: 'inline-flex', gap: '6px', alignItems: 'center' }}>
                          <NavigateButton latitude={event.latitude} longitude={event.longitude} />
                          <button
                            type="button"
                            className="ra-btn ra-btn-sm"
                            onClick={() => setSelectedEvent(event)}
                          >
                            <Eye size={14} aria-hidden="true" />
                            <span>Details</span>
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination
              page={page}
              totalPages={totalPages}
              totalElements={totalElements}
              onPageChange={(next) => {
                setLoading(true);
                setPage(next);
              }}
            />
          </>
        )}
      </div>

      <Drawer
        open={selectedEvent !== null}
        title="Safety event details"
        onClose={() => setSelectedEvent(null)}
      >
        {selectedEvent && (
          <>
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
              <SeverityBadge level={selectedEvent.fatigueLevel} />
              <StatusBadge tone="neutral">{selectedEvent.primarySignal}</StatusBadge>
              <StatusBadge tone={selectedEvent.lightCondition === 'LOW' ? 'amber' : 'neutral'}>
                {selectedEvent.lightCondition} light
              </StatusBadge>
            </div>

            <dl style={{ margin: 0, display: 'grid', gridTemplateColumns: '130px 1fr', gap: '10px 12px', fontSize: '13px' }}>
              <dt style={{ color: 'var(--text-muted)' }}>Driver</dt>
              <dd style={{ margin: 0, fontWeight: 600 }}>
                {selectedEvent.driverId ? (
                  <Link to={`/drivers/${selectedEvent.driverId}`} style={{ textDecoration: 'underline' }}>
                    {selectedEvent.driverName}
                  </Link>
                ) : (
                  selectedEvent.driverName
                )}
              </dd>

              <dt style={{ color: 'var(--text-muted)' }}>Employee code</dt>
              <dd className="mono" style={{ margin: 0 }}>{selectedEvent.employeeCode ?? 'Not recorded'}</dd>

              <dt style={{ color: 'var(--text-muted)' }}>Vehicle</dt>
              <dd className="mono" style={{ margin: 0 }}>{selectedEvent.vehicleRegistrationNumber ?? 'Not linked'}</dd>

              <dt style={{ color: 'var(--text-muted)' }}>Occurred at</dt>
              <dd className="mono" style={{ margin: 0 }}>{new Date(selectedEvent.eventTimestamp).toLocaleString()}</dd>

              <dt style={{ color: 'var(--text-muted)' }}>Trip ID</dt>
              <dd className="mono" style={{ margin: 0, wordBreak: 'break-all' }}>{selectedEvent.tripId}</dd>

              <dt style={{ color: 'var(--text-muted)' }}>Coordinates</dt>
              <dd className="mono" style={{ margin: 0 }}>
                {selectedEvent.latitude !== null && selectedEvent.longitude !== null
                  ? `${selectedEvent.latitude.toFixed(5)}, ${selectedEvent.longitude.toFixed(5)}`
                  : 'No GPS coordinate recorded'}
              </dd>
            </dl>

            <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap', paddingTop: '12px', borderTop: '1px solid var(--border-default)' }}>
              <NavigateButton latitude={selectedEvent.latitude} longitude={selectedEvent.longitude} label="Open in Google Maps" />
              {selectedEvent.fatigueLevel === 'CRITICAL' && (
                <Link to="/alerts" className="ra-btn ra-btn-sm ra-btn-primary">
                  Open alert queue
                </Link>
              )}
            </div>
          </>
        )}
      </Drawer>
    </>
  );
}
