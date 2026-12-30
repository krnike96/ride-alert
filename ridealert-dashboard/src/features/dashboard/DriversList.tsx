import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { KeyRound, LogOut, Plus, Search, Trash2 } from 'lucide-react';
import { toast } from 'sonner';
import { archiveDriver, listDrivers, resetDriverPin, revokeDriverSessions } from '../../services/driversApi';
import { useAuth } from '../../contexts/authContextStore';
import { parseApiError } from '../../lib/apiClient';
import { EmptyState } from '../../components/EmptyState';
import {
  Banner,
  ConfirmDialog,
  Modal,
  PageHeader,
  Pagination,
  Skeleton,
  StatusBadge,
} from '../../components/ui';
import type { Driver } from '../../lib/types';

export default function DriversList() {
  const { session } = useAuth();
  const isAdmin = session?.role === 'ADMIN';
  const [drivers, setDrivers] = useState<Driver[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const [query, setQuery] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [archiveTarget, setArchiveTarget] = useState<Driver | null>(null);
  const [archiving, setArchiving] = useState(false);
  const [releaseTarget, setReleaseTarget] = useState<Driver | null>(null);
  const [releasing, setReleasing] = useState(false);
  const [pinTarget, setPinTarget] = useState<Driver | null>(null);
  const [newPin, setNewPin] = useState('');
  const [pinError, setPinError] = useState<string | null>(null);
  const [resettingPin, setResettingPin] = useState(false);

  const fetchDrivers = useCallback(async () => {
    setError(null);
    try {
      const data = await listDrivers(page, 20);
      setDrivers(data.content);
      setTotalPages(data.totalPages);
      setTotalElements(data.totalElements);
    } catch (err) {
      setError(parseApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void fetchDrivers();
    }, 0);
    return () => window.clearTimeout(timer);
  }, [fetchDrivers]);

  const filtered = useMemo(() => {
    const needle = query.trim().toLowerCase();
    if (!needle) return drivers;
    return drivers.filter(
      (d) =>
        d.name.toLowerCase().includes(needle) ||
        d.employeeCode.toLowerCase().includes(needle) ||
        d.defaultVehicleType.toLowerCase().includes(needle) ||
        (d.assignedVehicleRegistrationNumber ?? '').toLowerCase().includes(needle)
    );
  }, [drivers, query]);

  const confirmReleaseSession = async () => {
    if (!releaseTarget) return;
    setReleasing(true);
    setError(null);
    try {
      await revokeDriverSessions(releaseTarget.id);
      const msg = `Released active mobile session for ${releaseTarget.name}. They can now sign in on another device.`;
      setMessage(msg);
      toast.success(msg);
      setReleaseTarget(null);
    } catch (err) {
      const msg = parseApiError(err).message;
      setError(msg);
      toast.error(msg);
    } finally {
      setReleasing(false);
    }
  };

  const confirmArchive = async () => {
    if (!archiveTarget) return;
    setArchiving(true);
    setError(null);
    try {
      await archiveDriver(archiveTarget.id);
      setDrivers((prev) => prev.filter((d) => d.id !== archiveTarget.id));
      setTotalElements((n) => Math.max(0, n - 1));
      const msg = `Archived ${archiveTarget.name} (${archiveTarget.employeeCode}). Historical safety records remain preserved.`;
      setMessage(msg);
      toast.success(msg);
      setArchiveTarget(null);
    } catch (err) {
      setError(parseApiError(err).message);
    } finally {
      setArchiving(false);
    }
  };

  const submitPinReset = async (e: FormEvent) => {
    e.preventDefault();
    if (!pinTarget) return;
    const trimmed = newPin.trim();
    if (trimmed.length < 4) {
      setPinError('PIN must be at least 4 non-space characters.');
      return;
    }
    setResettingPin(true);
    setPinError(null);
    setError(null);
    try {
      await resetDriverPin(pinTarget.id, trimmed);
      const msg = `PIN reset for ${pinTarget.name}. Active mobile sessions were revoked.`;
      setMessage(msg);
      toast.success(msg);
      setPinTarget(null);
      setNewPin('');
    } catch (err) {
      setPinError(parseApiError(err).message);
    } finally {
      setResettingPin(false);
    }
  };

  return (
    <>
      <PageHeader
        title="Drivers"
        subtitle="Manage driver profiles, PIN credentials, and active status."
        actions={
          <Link to="/add-driver" className="ra-btn ra-btn-primary">
            <Plus size={15} aria-hidden="true" />
            <span>Add driver</span>
          </Link>
        }
      />

      {message && <Banner tone="healthy">{message}</Banner>}
      {error && <Banner tone="critical">{error}</Banner>}

      <div className="ra-card-flush">
        <div style={{ padding: '12px 16px', borderBottom: '1px solid var(--border-default)', display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '12px', flexWrap: 'wrap' }}>
          <div style={{ position: 'relative', width: '100%', maxWidth: '320px' }}>
            <Search size={15} aria-hidden="true" style={{ position: 'absolute', left: '10px', top: '11px', color: 'var(--text-muted)' }} />
            <input
              className="ra-input"
              placeholder="Filter current page by name or code..."
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              style={{ paddingLeft: '32px' }}
              aria-label="Filter drivers"
            />
          </div>
          <span className="mono" style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
            {totalElements} active driver{totalElements === 1 ? '' : 's'}
          </span>
        </div>

        {loading && drivers.length === 0 ? (
          <div style={{ padding: '20px', display: 'flex', flexDirection: 'column', gap: '12px' }}>
            <Skeleton height={44} />
            <Skeleton height={44} />
            <Skeleton height={44} />
          </div>
        ) : filtered.length === 0 ? (
          <EmptyState
            title="No drivers found"
            message={query ? 'No drivers on this page matched your search.' : 'Register your first driver to begin monitoring.'}
            action={!query ? <Link to="/add-driver" className="ra-btn ra-btn-primary ra-btn-sm">Add driver</Link> : undefined}
          />
        ) : (
          <>
            <div className="ra-table-wrap">
              <table className="ra-table">
                <thead>
                  <tr>
                    <th>Driver</th>
                    <th>Employee code</th>
                    <th>Assigned vehicle</th>
                    <th>Vehicle type</th>
                    <th>Contact</th>
                    <th>Licence</th>
                    <th style={{ textAlign: 'right' }}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {filtered.map((driver) => (
                    <tr key={driver.id}>
                      <td>
                        <Link
                          to={`/drivers/${driver.id}`}
                          style={{ fontWeight: 600, color: 'var(--text-primary)', textDecoration: 'underline' }}
                        >
                          {driver.name}
                        </Link>
                      </td>
                      <td className="mono">{driver.employeeCode}</td>
                      <td>
                        {driver.assignedVehicleRegistrationNumber ? (
                          <StatusBadge tone="info">{driver.assignedVehicleRegistrationNumber}</StatusBadge>
                        ) : (
                          <span style={{ fontSize: '13px', color: 'var(--text-muted)' }}>Unassigned</span>
                        )}
                      </td>
                      <td><StatusBadge tone="neutral">{driver.defaultVehicleType}</StatusBadge></td>
                      <td className="mono" style={{ fontSize: '12px' }}>{driver.personalContact ?? 'Not set'}</td>
                      <td>
                        <StatusBadge tone={driver.hasLicence ? 'healthy' : 'amber'}>
                          {driver.hasLicence ? 'Valid' : 'Missing'}
                        </StatusBadge>
                      </td>
                      <td style={{ textAlign: 'right' }}>
                        <div style={{ display: 'inline-flex', gap: '6px', flexWrap: 'wrap', justifyContent: 'flex-end' }}>
                          {isAdmin && (
                            <button
                              type="button"
                              className="ra-btn ra-btn-sm"
                              onClick={() => setReleaseTarget(driver)}
                              title="Sign this driver out of their current phone"
                            >
                              <LogOut size={13} aria-hidden="true" />
                              <span>Release session</span>
                            </button>
                          )}
                          <button
                            type="button"
                            className="ra-btn ra-btn-sm"
                            onClick={() => {
                              setPinTarget(driver);
                              setNewPin('');
                              setPinError(null);
                            }}
                          >
                            <KeyRound size={13} aria-hidden="true" />
                            <span>Reset PIN</span>
                          </button>
                          <button
                            type="button"
                            className="ra-btn ra-btn-sm"
                            style={{ color: 'var(--status-critical-text)' }}
                            onClick={() => setArchiveTarget(driver)}
                          >
                            <Trash2 size={13} aria-hidden="true" />
                            <span>Archive</span>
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

      <ConfirmDialog
        open={releaseTarget !== null}
        title="Release mobile session"
        description={
          releaseTarget
            ? `Revoke the active mobile session for ${releaseTarget.name} (${releaseTarget.employeeCode})? Use this if their phone was lost or replaced so they can sign in on a new device. Any offline monitoring currently running on their phone will keep alerting safely until stopped.`
            : ''
        }
        confirmLabel="Release session"
        loading={releasing}
        onConfirm={() => void confirmReleaseSession()}
        onCancel={() => setReleaseTarget(null)}
      />

      <ConfirmDialog
        open={archiveTarget !== null}
        title="Archive driver"
        description={
          archiveTarget
            ? `Archive ${archiveTarget.name} (${archiveTarget.employeeCode})? They will no longer be able to sign in, while historical trips and safety events remain preserved.`
            : ''
        }
        confirmLabel="Archive driver"
        danger
        loading={archiving}
        onConfirm={() => void confirmArchive()}
        onCancel={() => setArchiveTarget(null)}
      />

      <Modal
        open={pinTarget !== null}
        title={`Reset PIN${pinTarget ? ` - ${pinTarget.name}` : ''}`}
        onClose={() => {
          setPinTarget(null);
          setPinError(null);
        }}
      >
        <form onSubmit={(e) => void submitPinReset(e)} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          {pinError && <Banner tone="critical">{pinError}</Banner>}
          <p style={{ margin: 0, fontSize: '13px', color: 'var(--text-secondary)' }}>
            Setting a new PIN immediately revokes existing mobile sessions for this driver.
          </p>
          <div className="ra-field">
            <label htmlFor="reset-pin-input" className="ra-label">New temporary PIN (4 to 32 characters)</label>
            <input
              id="reset-pin-input"
              type="password"
              autoComplete="new-password"
              minLength={4}
              maxLength={32}
              required
              className="ra-input"
              value={newPin}
              onChange={(e) => {
                setNewPin(e.target.value);
                setPinError(null);
              }}
            />
          </div>
          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px' }}>
            <button
              type="button"
              className="ra-btn"
              onClick={() => {
                setPinTarget(null);
                setPinError(null);
              }}
            >
              Cancel
            </button>
            <button type="submit" className="ra-btn ra-btn-primary" disabled={resettingPin}>
              {resettingPin ? 'Updating...' : 'Update PIN'}
            </button>
          </div>
        </form>
      </Modal>
    </>
  );
}
