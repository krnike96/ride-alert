import { useCallback, useEffect, useState } from 'react';
import { LineChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer } from 'recharts';
import { getFleetIncidents, getFleetSummary } from '../../services/fleetApi';
import { useRealtime } from '../../contexts/RealtimeContext';
import { dayRangeToUtcIso, getLocalDateString } from '../../lib/dateUtils';
import { parseApiError } from '../../lib/apiClient';
import { EmptyState } from '../../components/EmptyState';
import { NavigateButton } from '../../components/NavigateButton';
import IncidentMap from './IncidentMap';
import type { FleetSummary, Incident } from '../../lib/types';

export default function DashboardOverview() {
  const today = getLocalDateString();
  const [selectedDate, setSelectedDate] = useState(today);
  const [summary, setSummary] = useState<FleetSummary | null>(null);
  const [incidents, setIncidents] = useState<Incident[]>([]);
  const [loading, setLoading] = useState(true);
  const [fetchError, setFetchError] = useState<string | null>(null);
  const { subscribe } = useRealtime();

  const fetchData = useCallback(async () => {
    try {
      setFetchError(null);
      const { from, to } = dayRangeToUtcIso(selectedDate);
      const [sumData, incPage] = await Promise.all([
        getFleetSummary(selectedDate),
        getFleetIncidents({ from, to, page: 0, size: 100 }),
      ]);
      setSummary(sumData);
      setIncidents(incPage.content);
    } catch (err) {
      setFetchError(parseApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [selectedDate]);

  useEffect(() => {
    setLoading(true);
    void fetchData();
  }, [fetchData]);

  useEffect(() => {
    const unsubEvents = subscribe('events', () => void fetchData());
    const unsubTrips = subscribe('trips', () => void fetchData());
    const unsubAlerts = subscribe('alerts', () => void fetchData());
    return () => {
      unsubEvents();
      unsubTrips();
      unsubAlerts();
    };
  }, [subscribe, fetchData]);

  const trendData = [...incidents]
    .sort((a, b) => new Date(a.eventTimestamp).getTime() - new Date(b.eventTimestamp).getTime())
    .map((e) => ({
      time: new Date(e.eventTimestamp).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
      level: e.fatigueLevel === 'CRITICAL' ? 3 : e.fatigueLevel === 'WARNING' ? 2 : 1,
    }));

  return (
    <div className="main-content">
      <div className="header">
        <div>
          <h1>Fleet Dashboard</h1>
          <div style={{ color: 'var(--text-muted)' }}>
            {selectedDate === today ? 'Live Monitoring Active' : `Historical View: ${selectedDate}`}
          </div>
        </div>
        <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
          <label htmlFor="overview-date">Date:</label>
          <input
            type="date"
            id="overview-date"
            value={selectedDate}
            onChange={(e) => setSelectedDate(e.target.value)}
            max={today}
            className="glass-input"
          />
        </div>
      </div>

      {fetchError && <div className="error-message">{fetchError}</div>}

      <div className="summary-grid">
        <div className="glass-panel stat-card">
          <span className="stat-title">Active Drivers</span>
          <span className="stat-value">{summary?.activeDrivers ?? 0}</span>
        </div>
        <div className="glass-panel stat-card">
          <span className="stat-title">Fatigue Flags</span>
          <span className={`stat-value ${(summary?.fatigueFlags ?? 0) > 0 ? 'warning' : 'good'}`}>
            {summary?.fatigueFlags ?? 0}
          </span>
        </div>
        <div className="glass-panel stat-card">
          <span className="stat-title">Critical Events</span>
          <span className={`stat-value ${(summary?.criticalEvents ?? 0) > 0 ? 'critical' : 'good'}`}>
            {summary?.criticalEvents ?? 0}
          </span>
        </div>
        <div className="glass-panel stat-card">
          <span className="stat-title">Open Alerts</span>
          <span className={`stat-value ${(summary?.unacknowledgedAlerts ?? 0) > 0 ? 'critical' : 'good'}`}>
            {summary?.unacknowledgedAlerts ?? 0}
          </span>
        </div>
      </div>

      <div className="charts-grid">
        <div className="glass-panel chart-container">
          <h2 style={{ marginTop: 0, marginBottom: '24px', fontSize: '1.2rem' }}>Driver Fatigue Trend</h2>
          {loading ? (
            <EmptyState message="Loading trend..." />
          ) : trendData.length === 0 ? (
            <EmptyState message="No fatigue events recorded for this date." />
          ) : (
            <ResponsiveContainer width="100%" height={250}>
              <LineChart data={trendData}>
                <CartesianGrid strokeDasharray="3 3" stroke="rgba(255,255,255,0.1)" vertical={false} />
                <XAxis dataKey="time" stroke="#94a3b8" tick={{ fill: '#94a3b8' }} />
                <YAxis
                  stroke="#94a3b8"
                  tick={{ fill: '#94a3b8' }}
                  ticks={[1, 2, 3]}
                  tickFormatter={(v) => (v === 1 ? 'Normal' : v === 2 ? 'Warning' : 'Critical')}
                  domain={[1, 3]}
                />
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
              incidents.slice(0, 5).map((event) => (
                <div key={event.id} className={`event-item ${event.fatigueLevel.toLowerCase()}`}>
                  <div>
                    <div style={{ fontWeight: 600 }}>
                      {event.driverName} {event.employeeCode ? `(${event.employeeCode})` : ''}
                    </div>
                    <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>
                      {new Date(event.eventTimestamp).toLocaleTimeString()} • {event.primarySignal} • {event.lightCondition}
                    </div>
                  </div>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                    <span style={{ fontWeight: 600, color: event.fatigueLevel === 'CRITICAL' ? 'var(--critical-red)' : 'var(--warning-yellow)' }}>
                      {event.fatigueLevel}
                    </span>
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
        <h2 style={{ marginTop: 0, marginBottom: '24px', fontSize: '1.2rem' }}>Live Incident Map</h2>
        <IncidentMap events={incidents} />
      </div>
    </div>
  );
}
