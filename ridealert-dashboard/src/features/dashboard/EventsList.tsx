import { useCallback, useEffect, useState } from 'react';
import { getFleetIncidents } from '../../services/fleetApi';
import { dayRangeToUtcIso, getLocalDateString } from '../../lib/dateUtils';
import { parseApiError } from '../../lib/apiClient';
import { EmptyState } from '../../components/EmptyState';
import { NavigateButton } from '../../components/NavigateButton';
import type { FatigueLevel, Incident } from '../../lib/types';

export default function EventsList() {
  const today = getLocalDateString();
  const [selectedDate, setSelectedDate] = useState(today);
  const [severity, setSeverity] = useState<'' | FatigueLevel>('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [events, setEvents] = useState<Incident[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const fetchEvents = useCallback(async () => {
    setLoading(true);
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
      setEvents(data.content);
      setTotalPages(Math.max(1, data.totalPages));
    } catch (err) {
      setError(parseApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [selectedDate, severity, page]);

  useEffect(() => {
    void fetchEvents();
  }, [fetchEvents]);

  return (
    <div className="main-content">
      <div className="header">
        <h1>Fatigue Event Log</h1>
        <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
          <select value={severity} onChange={(e) => { setPage(0); setSeverity(e.target.value as '' | FatigueLevel); }} className="glass-input">
            <option value="">All Severities</option>
            <option value="WARNING">Warning</option>
            <option value="CRITICAL">Critical</option>
          </select>
          <input type="date" value={selectedDate} onChange={(e) => { setPage(0); setSelectedDate(e.target.value); }} max={today} className="glass-input" />
        </div>
      </div>

      {error && <div className="error-message">{error}</div>}

      <div className="glass-panel">
        {loading ? (
          <EmptyState message="Loading events..." />
        ) : events.length === 0 ? (
          <EmptyState message="No fatigue alerts found for the selected filters." />
        ) : (
          <>
            <div style={{ overflowX: 'auto' }}>
              <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
                <thead>
                  <tr style={{ borderBottom: '1px solid rgba(255,255,255,0.1)' }}>
                    <th style={{ padding: '12px 16px' }}>Time</th>
                    <th style={{ padding: '12px 16px' }}>Driver</th>
                    <th style={{ padding: '12px 16px' }}>Severity</th>
                    <th style={{ padding: '12px 16px' }}>Signal / Light</th>
                    <th style={{ padding: '12px 16px' }}>Navigation</th>
                  </tr>
                </thead>
                <tbody>
                  {events.map((event) => (
                    <tr key={event.id} style={{ borderBottom: '1px solid rgba(255,255,255,0.05)' }}>
                      <td style={{ padding: '16px' }}>{new Date(event.eventTimestamp).toLocaleString()}</td>
                      <td style={{ padding: '16px' }}>
                        {event.driverName} {event.employeeCode ? `(${event.employeeCode})` : ''}
                      </td>
                      <td style={{ padding: '16px' }}>{event.fatigueLevel}</td>
                      <td style={{ padding: '16px' }}>{event.primarySignal} / {event.lightCondition}</td>
                      <td style={{ padding: '16px' }}>
                        <NavigateButton latitude={event.latitude} longitude={event.longitude} label="Maps" />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '16px' }}>
              <button type="button" disabled={page === 0} onClick={() => setPage((p) => p - 1)} className="action-btn">Previous</button>
              <span style={{ alignSelf: 'center' }}>Page {page + 1} / {totalPages}</span>
              <button type="button" disabled={page + 1 >= totalPages} onClick={() => setPage((p) => p + 1)} className="action-btn">Next</button>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
