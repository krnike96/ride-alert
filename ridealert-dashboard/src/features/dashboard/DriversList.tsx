import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { archiveDriver, listDrivers, resetDriverPin } from '../../services/driversApi';
import { runRetention } from '../../services/fleetApi';
import { parseApiError } from '../../lib/apiClient';
import { EmptyState } from '../../components/EmptyState';
import type { Driver } from '../../lib/types';

export default function DriversList() {
  const [drivers, setDrivers] = useState<Driver[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  const fetchDrivers = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await listDrivers(page, 20);
      setDrivers(data.content);
      setTotalPages(Math.max(1, data.totalPages));
    } catch (err) {
      setError(parseApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    void fetchDrivers();
  }, [fetchDrivers]);

  const handleRetention = async () => {
    if (!window.confirm('Run data retention policy to remove old fatigue events?')) return;
    try {
      const res = await runRetention();
      setMessage(`Retention complete: removed ${res.deletedEvents} events older than ${res.retentionDays} days.`);
    } catch (err) {
      setError(parseApiError(err).message);
    }
  };

  const handleArchive = async (driver: Driver) => {
    if (!window.confirm(`Archive driver ${driver.name} (${driver.employeeCode})? Historical trips & safety records will be preserved.`)) {
      return;
    }
    try {
      await archiveDriver(driver.id);
      setDrivers((prev) => prev.filter((d) => d.id !== driver.id));
    } catch (err) {
      setError(parseApiError(err).message);
    }
  };

  const handleResetPin = async (driver: Driver) => {
    const newPin = window.prompt(`Enter a new temporary PIN (4-32 chars) for ${driver.name}:`);
    if (!newPin) return;
    try {
      await resetDriverPin(driver.id, newPin.trim());
      setMessage(`PIN reset for ${driver.name}. Active mobile sessions were revoked.`);
    } catch (err) {
      setError(parseApiError(err).message);
    }
  };

  return (
    <div className="main-content">
      <div className="header">
        <h1>Manage Drivers</h1>
        <button type="button" onClick={() => void handleRetention()} className="action-btn" style={{ background: 'rgba(239,68,68,0.2)', color: 'var(--accent-coral)', border: '1px solid var(--accent-coral)' }}>
          Run Retention Cleanup
        </button>
      </div>

      {message && <div style={{ padding: '12px', background: 'rgba(16,185,129,0.2)', color: 'var(--success-green)', borderRadius: '12px' }}>{message}</div>}
      {error && <div className="error-message">{error}</div>}

      <div className="glass-panel">
        {loading ? (
          <EmptyState message="Loading drivers..." />
        ) : drivers.length === 0 ? (
          <EmptyState message="No active drivers found." />
        ) : (
          <>
            <div style={{ overflowX: 'auto' }}>
              <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
                <thead>
                  <tr style={{ borderBottom: '1px solid rgba(255,255,255,0.1)' }}>
                    <th style={{ padding: '12px 16px' }}>Name</th>
                    <th style={{ padding: '12px 16px' }}>Employee Code</th>
                    <th style={{ padding: '12px 16px' }}>Vehicle Type</th>
                    <th style={{ padding: '12px 16px' }}>Contact</th>
                    <th style={{ padding: '12px 16px' }}>Licence</th>
                    <th style={{ padding: '12px 16px', textAlign: 'right' }}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {drivers.map((driver) => (
                    <tr key={driver.id} style={{ borderBottom: '1px solid rgba(255,255,255,0.05)' }}>
                      <td style={{ padding: '16px', fontWeight: 600 }}>
                        <Link to={`/drivers/${driver.id}`} style={{ color: 'var(--accent-cyan)', textDecoration: 'none' }}>
                          {driver.name}
                        </Link>
                      </td>
                      <td style={{ padding: '16px' }}>{driver.employeeCode}</td>
                      <td style={{ padding: '16px' }}>{driver.defaultVehicleType}</td>
                      <td style={{ padding: '16px' }}>{driver.personalContact ?? '-'}</td>
                      <td style={{ padding: '16px' }}>{driver.hasLicence ? 'Yes' : 'No'}</td>
                      <td style={{ padding: '16px', textAlign: 'right', display: 'flex', justifyContent: 'flex-end', gap: '12px' }}>
                        <button type="button" onClick={() => void handleResetPin(driver)} style={{ background: 'transparent', color: 'var(--text-muted)', border: 'none', cursor: 'pointer', textDecoration: 'underline' }}>
                          Reset PIN
                        </button>
                        <button type="button" onClick={() => void handleArchive(driver)} style={{ background: 'transparent', color: 'var(--accent-coral)', border: 'none', cursor: 'pointer', textDecoration: 'underline' }}>
                          Archive
                        </button>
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
