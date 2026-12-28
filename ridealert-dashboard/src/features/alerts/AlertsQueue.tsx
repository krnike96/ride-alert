import { useCallback, useEffect, useState } from 'react';
import { acknowledgeAlert, listAlerts } from '../../services/alertsApi';
import { useRealtime } from '../../contexts/RealtimeContext';
import { EmptyState } from '../../components/EmptyState';
import { parseApiError } from '../../lib/apiClient';
import type { AlertItem } from '../../lib/types';

export default function AlertsQueue() {
  const [filter, setFilter] = useState<'ALL' | 'OPEN' | 'ACK'>('OPEN');
  const [alerts, setAlerts] = useState<AlertItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [noteById, setNoteById] = useState<Record<string, string>>({});
  const { subscribe } = useRealtime();

  const fetchAlerts = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const acknowledged = filter === 'ALL' ? undefined : filter === 'ACK';
      const data = await listAlerts({ acknowledged, size: 50 });
      setAlerts(data.content);
    } catch (err) {
      setError(parseApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [filter]);

  useEffect(() => {
    void fetchAlerts();
  }, [fetchAlerts]);

  useEffect(() => {
    return subscribe('alerts', () => {
      void fetchAlerts();
    });
  }, [subscribe, fetchAlerts]);

  const handleAck = async (alertId: string) => {
    try {
      const updated = await acknowledgeAlert(alertId, noteById[alertId]);
      setAlerts((prev) =>
        filter === 'OPEN'
          ? prev.filter((a) => a.id !== alertId)
          : prev.map((a) => (a.id === alertId ? updated : a))
      );
    } catch (err) {
      setError(parseApiError(err).message);
    }
  };

  return (
    <div className="main-content">
      <div className="header">
        <h1>Alert Queue</h1>
        <div style={{ display: 'flex', gap: '8px' }}>
          {(['OPEN', 'ACK', 'ALL'] as const).map((tab) => (
            <button
              key={tab}
              type="button"
              className={`action-btn ${filter === tab ? 'primary' : ''}`}
              onClick={() => setFilter(tab)}
              style={filter === tab ? undefined : { background: 'var(--bg-card)', color: 'var(--text-main)' }}
            >
              {tab === 'OPEN' ? 'Unacknowledged' : tab === 'ACK' ? 'Acknowledged' : 'All'}
            </button>
          ))}
        </div>
      </div>

      {error && <div className="error-message">{error}</div>}

      <div className="glass-panel">
        {loading ? (
          <EmptyState message="Loading alerts..." />
        ) : alerts.length === 0 ? (
          <EmptyState message="No alerts match the current filter." />
        ) : (
          <div className="event-log">
            {alerts.map((alert) => (
              <div key={alert.id} className={`event-item ${alert.severity.toLowerCase()}`} style={{ flexWrap: 'wrap', gap: '12px' }}>
                <div>
                  <div style={{ fontWeight: 600 }}>
                    {alert.driverName} {alert.employeeCode ? `(${alert.employeeCode})` : ''}
                  </div>
                  <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>
                    {new Date(alert.createdAt).toLocaleString()} • {alert.severity}
                    {alert.acknowledged && alert.acknowledgedAt
                      ? ` • Acknowledged ${new Date(alert.acknowledgedAt).toLocaleString()}`
                      : ''}
                  </div>
                  {alert.note && <div style={{ fontSize: '0.85rem', marginTop: '4px' }}>Note: {alert.note}</div>}
                </div>
                {!alert.acknowledged && (
                  <div style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
                    <input
                      className="glass-input"
                      placeholder="Optional operator note"
                      value={noteById[alert.id] ?? ''}
                      onChange={(e) => setNoteById((prev) => ({ ...prev, [alert.id]: e.target.value }))}
                    />
                    <button type="button" className="action-btn primary" onClick={() => void handleAck(alert.id)}>
                      Acknowledge
                    </button>
                  </div>
                )}
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
