import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { RefreshCw, Search } from 'lucide-react';
import { getFleetIncidents } from '../../services/fleetApi';
import { useRealtime } from '../../contexts/realtimeContextStore';
import { dayRangeToUtcIso, getBrowserZoneId, getLocalDateString, isValidDateString } from '../../lib/dateUtils';
import { parseApiError } from '../../lib/apiClient';
import { EmptyState } from '../../components/EmptyState';
import { NavigateButton } from '../../components/NavigateButton';
import { Banner, FreshnessLabel, PageHeader, SeverityBadge, StatusBadge } from '../../components/ui';
import IncidentMap from './IncidentMap';
import type { FatigueLevel, Incident } from '../../lib/types';

export default function LiveIncidentsPage() {
  const today = getLocalDateString();
  const zoneId = getBrowserZoneId();
  const [selectedDate, setSelectedDate] = useState(today);
  const [severityFilter, setSeverityFilter] = useState<'' | FatigueLevel>('');
  const [query, setQuery] = useState('');
  const [incidents, setIncidents] = useState<Incident[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [lastUpdated, setLastUpdated] = useState<Date | null>(null);
  const requestSeqRef = useRef(0);
  const { subscribe } = useRealtime();

  const fetchIncidents = useCallback(async () => {
    if (!isValidDateString(selectedDate)) return;
    const seq = ++requestSeqRef.current;
    try {
      setError(null);
      const { from, to } = dayRangeToUtcIso(selectedDate);
      const page = await getFleetIncidents({
        from,
        to,
        severity: severityFilter || undefined,
        page: 0,
        size: 100,
      });
      if (seq !== requestSeqRef.current) return;
      setIncidents(page.content);
      setTotalElements(page.totalElements);
      setLastUpdated(new Date());
    } catch (err) {
      if (seq !== requestSeqRef.current) return;
      setError(parseApiError(err).message);
    } finally {
      if (seq === requestSeqRef.current) {
        setLoading(false);
      }
    }
  }, [selectedDate, severityFilter]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void fetchIncidents();
    }, 0);
    return () => window.clearTimeout(timer);
  }, [fetchIncidents]);

  useEffect(() => {
    let debounceTimer: number | null = null;
    return subscribe('events', () => {
      if (debounceTimer !== null) window.clearTimeout(debounceTimer);
      debounceTimer = window.setTimeout(() => void fetchIncidents(), 350);
    });
  }, [subscribe, fetchIncidents]);

  const filtered = useMemo(() => {
    const needle = query.trim().toLowerCase();
    if (!needle) return incidents;
    return incidents.filter(
      (ev) =>
        ev.driverName.toLowerCase().includes(needle) ||
        (ev.employeeCode ?? '').toLowerCase().includes(needle) ||
        (ev.vehicleRegistrationNumber ?? '').toLowerCase().includes(needle) ||
        ev.primarySignal.toLowerCase().includes(needle)
    );
  }, [incidents, query]);

  const selectedEvent = filtered.find((e) => e.id === selectedId) ?? null;

  return (
    <>
      <PageHeader
        title="Live incidents map"
        subtitle={`Recorded fatigue event locations for ${selectedDate} (${zoneId}). Pins show event coordinates, not continuous vehicle tracking.`}
        actions={
          <>
            <FreshnessLabel lastUpdated={lastUpdated} />
            <select
              aria-label="Filter by severity"
              className="ra-select"
              style={{ width: 'auto', minHeight: '34px' }}
              value={severityFilter}
              onChange={(e) => {
                setLoading(true);
                setSeverityFilter(e.target.value as '' | FatigueLevel);
              }}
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
                  setSelectedDate(e.target.value);
                }
              }}
              className="ra-input"
              style={{ width: 'auto', minHeight: '34px' }}
            />
            <button type="button" className="ra-btn ra-btn-sm" onClick={() => void fetchIncidents()}>
              <RefreshCw size={14} aria-hidden="true" />
              <span>Refresh</span>
            </button>
          </>
        }
      />

      {error && <Banner tone="critical">{error}</Banner>}
      {totalElements > incidents.length && (
        <Banner tone="amber">
          Showing the latest {incidents.length} of {totalElements} events for {selectedDate}. Use Safety Events for full pagination.
        </Banner>
      )}

      <div className="ra-live-layout">
        <div className="ra-card-flush" style={{ display: 'flex', flexDirection: 'column', minHeight: '320px' }}>
          <div style={{ padding: '12px', borderBottom: '1px solid var(--border-default)' }}>
            <div style={{ position: 'relative' }}>
              <Search size={15} aria-hidden="true" style={{ position: 'absolute', left: '10px', top: '11px', color: 'var(--text-muted)' }} />
              <input
                className="ra-input"
                placeholder="Search driver, vehicle, or signal..."
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                style={{ paddingLeft: '32px' }}
                aria-label="Search incidents"
              />
            </div>
          </div>

          <div style={{ flex: 1, overflowY: 'auto', padding: '8px' }}>
            {loading && incidents.length === 0 ? (
              <EmptyState message="Loading incidents..." />
            ) : filtered.length === 0 ? (
              <EmptyState title="No incidents" message="No events match your current filters." />
            ) : (
              filtered.map((ev) => {
                const isSelected = ev.id === selectedId;
                return (
                  <button
                    key={ev.id}
                    type="button"
                    onClick={() => setSelectedId(ev.id)}
                    style={{
                      width: '100%',
                      textAlign: 'left',
                      padding: '10px 12px',
                      marginBottom: '4px',
                      borderRadius: 'var(--radius-control)',
                      border: isSelected ? '1px solid var(--border-focus)' : '1px solid transparent',
                      background: isSelected ? 'var(--bg-surface-subtle)' : 'transparent',
                      cursor: 'pointer',
                      display: 'flex',
                      flexDirection: 'column',
                      gap: '4px',
                      color: 'var(--text-primary)',
                    }}
                  >
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '8px' }}>
                      <span style={{ fontWeight: 600, fontSize: '13px' }}>{ev.driverName}</span>
                      <SeverityBadge level={ev.fatigueLevel} />
                    </div>
                    <div className="mono" style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>
                      {new Date(ev.eventTimestamp).toLocaleTimeString()} | {ev.primarySignal} | {ev.lightCondition}
                      {ev.vehicleRegistrationNumber ? ` | ${ev.vehicleRegistrationNumber}` : ''}
                    </div>
                    {ev.latitude === null || ev.longitude === null ? (
                      <span style={{ fontSize: '11px', color: 'var(--text-muted)' }}>No GPS recorded</span>
                    ) : null}
                  </button>
                );
              })
            )}
          </div>
        </div>

        <div style={{ display: 'flex', flexDirection: 'column', gap: '12px', minHeight: '420px' }}>
          <div style={{ flex: 1, minHeight: '360px' }}>
            <IncidentMap
              events={filtered}
              selectedEventId={selectedId}
              onSelectEvent={(id) => setSelectedId(id)}
            />
          </div>

          {selectedEvent && (
            <div className="ra-card" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '16px', flexWrap: 'wrap' }}>
              <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                  <SeverityBadge level={selectedEvent.fatigueLevel} />
                  <strong>{selectedEvent.driverName}</strong>
                  {selectedEvent.employeeCode && <StatusBadge tone="neutral">{selectedEvent.employeeCode}</StatusBadge>}
                  {selectedEvent.vehicleRegistrationNumber && (
                    <StatusBadge tone="info">{selectedEvent.vehicleRegistrationNumber}</StatusBadge>
                  )}
                </div>
                <div className="mono" style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                  {new Date(selectedEvent.eventTimestamp).toLocaleString()} | Signal: {selectedEvent.primarySignal} | Light: {selectedEvent.lightCondition}
                </div>
              </div>
              <div style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
                {selectedEvent.driverId && (
                  <Link to={`/drivers/${selectedEvent.driverId}`} className="ra-btn ra-btn-sm">
                    View driver
                  </Link>
                )}
                <NavigateButton latitude={selectedEvent.latitude} longitude={selectedEvent.longitude} label="Directions" />
              </div>
            </div>
          )}
        </div>
      </div>
    </>
  );
}
