import { useCallback, useEffect, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { LineChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer } from 'recharts';
import { getDriverOverview } from '../../services/fleetApi';
import { useRealtime } from '../../contexts/RealtimeContext';
import { getLocalDateString } from '../../lib/dateUtils';
import { parseApiError } from '../../lib/apiClient';
import { EmptyState } from '../../components/EmptyState';
import { NavigateButton } from '../../components/NavigateButton';
import IncidentMap from './IncidentMap';
import type { DriverOverview as DriverOverviewData } from '../../lib/types';

export default function DriverOverview() {
  const { driverId } = useParams<{ driverId: string }>();
  const today = getLocalDateString();
  const [selectedDate, setSelectedDate] = useState(today);
  const [overview, setOverview] = useState<DriverOverviewData | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const { subscribe } = useRealtime();

  const fetchData = useCallback(async () => {
    if (!driverId) return;
    try {
      setError(null);
      const data = await getDriverOverview(driverId, selectedDate);
      setOverview(data);
    } catch (err) {
      setError(parseApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [driverId, selectedDate]);

  useEffect(() => {
    setLoading(true);
    void fetchData();
  }, [fetchData]);

  // Replace old 3-second polling with STOMP realtime subscription
  useEffect(() => {
    const unsubEvents = subscribe('events', (payload) => {
      if ((payload as { driverId?: string })?.driverId === driverId) {
        void fetchData();
      }
    });
    const unsubTrips = subscribe('trips', (payload) => {
      if ((payload as { driverId?: string })?.driverId === driverId) {
        void fetchData();
      }
    });
    return () => {
      unsubEvents();
      unsubTrips();
    };
  }, [subscribe, driverId, fetchData]);

  const incidents = overview?.incidents ?? [];
  const trendData = [...incidents]
    .sort((a, b) => new Date(a.eventTimestamp).getTime() - new Date(b.eventTimestamp).getTime())
    .map((e) => ({
      time: new Date(e.eventTimestamp).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
      level: e.fatigueLevel === 'CRITICAL' ? 3 : e.fatigueLevel === 'WARNING' ? 2 : 1,
    }));

  return (
    <div className="main-content">
      <div>
        <Link to="/drivers" style={{ color: 'var(--accent-cyan)', textDecoration: 'none', fontWeight: 500 }}>
          &larr; Back to Manage Drivers
        </Link>
      </div>

      <div className="header">
        <div>
          <h1>{overview?.driver.name ?? 'Driver Overview'}</h1>
          <div style={{ color: 'var(--text-muted)' }}>
            Code: {overview?.driver.employeeCode ?? '-'} • Licence: {overview?.driver.hasLicence ? 'Valid' : 'Missing'}
          </div>
        </div>
        <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
          <label htmlFor="driver-date">Date:</label>
          <input
            type="date"
            id="driver-date"
            value={selectedDate}
            onChange={(e) => setSelectedDate(e.target.value)}
            max={today}
            className="glass-input"
          />
        </div>
      </div>

      {error && <div className="error-message">{error}</div>}

      <div className="summary-grid">
        <div className="glass-panel stat-card">
          <span className="stat-title">Status</span>
          <span className={`stat-value ${overview?.status === 'ACTIVE' ? 'good' : ''}`}>{overview?.status ?? 'INACTIVE'}</span>
        </div>
        <div className="glass-panel stat-card">
          <span className="stat-title">Trips</span>
          <span className="stat-value">{overview?.totalTrips ?? 0}</span>
        </div>
        <div className="glass-panel stat-card">
          <span className="stat-title">Fatigue Flags</span>
          <span className={`stat-value ${(overview?.fatigueFlags ?? 0) > 0 ? 'warning' : 'good'}`}>{overview?.fatigueFlags ?? 0}</span>
        </div>
        <div className="glass-panel stat-card">
          <span className="stat-title">Critical Events</span>
          <span className={`stat-value ${(overview?.criticalEvents ?? 0) > 0 ? 'critical' : 'good'}`}>{overview?.criticalEvents ?? 0}</span>
        </div>
      </div>

      <div className="charts-grid">
        <div className="glass-panel chart-container">
          <h2 style={{ marginTop: 0, marginBottom: '24px', fontSize: '1.2rem' }}>Driver Fatigue Trend</h2>
          {loading ? (
            <EmptyState message="Loading..." />
          ) : trendData.length === 0 ? (
            <EmptyState message="No events for this date." />
          ) : (
            <ResponsiveContainer width="100%" height={250}>
              <LineChart data={trendData}>
                <CartesianGrid strokeDasharray="3 3" stroke="rgba(255,255,255,0.1)" vertical={false} />
                <XAxis dataKey="time" stroke="#94a3b8" tick={{ fill: '#94a3b8' }} />
                <YAxis stroke="#94a3b8" tick={{ fill: '#94a3b8' }} ticks={[1, 2, 3]} domain={[1, 3]}
                  tickFormatter={(v) => (v === 1 ? 'Normal' : v === 2 ? 'Warning' : 'Critical')} />
                <Tooltip contentStyle={{ backgroundColor: 'var(--bg-card)', border: '1px solid var(--border-color)', borderRadius: '12px' }} />
                <Line type="stepAfter" dataKey="level" stroke="#FF5238" strokeWidth={3} dot={{ r: 5 }} />
              </LineChart>
            </ResponsiveContainer>
          )}
        </div>

        <div className="glass-panel">
          <h2 style={{ marginTop: 0, marginBottom: '24px', fontSize: '1.2rem' }}>Recent Alerts</h2>
          <div className="event-log">
            {incidents.length > 0 ? (
              incidents.slice(0, 8).map((event) => (
                <div key={event.id} className={`event-item ${event.fatigueLevel.toLowerCase()}`}>
                  <div>
                    <div style={{ fontWeight: 600 }}>{event.primarySignal} ({event.lightCondition})</div>
                    <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>
                      {new Date(event.eventTimestamp).toLocaleTimeString()}
                    </div>
                  </div>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                    <span style={{ fontWeight: 600 }}>{event.fatigueLevel}</span>
                    <NavigateButton latitude={event.latitude} longitude={event.longitude} />
                  </div>
                </div>
              ))
            ) : (
              <EmptyState message="No recent alerts." />
            )}
          </div>
        </div>
      </div>

      <div className="glass-panel" style={{ height: '400px' }}>
        <h2 style={{ marginTop: 0, marginBottom: '24px', fontSize: '1.2rem' }}>Driver Incident Map</h2>
        <IncidentMap events={incidents} />
      </div>
    </div>
  );
}
