import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import {
  History,
  Pencil,
  Plus,
  Power,
  RotateCcw,
  Search,
  Truck,
  UserMinus,
  UserPlus,
} from 'lucide-react';
import { toast } from 'sonner';
import {
  assignVehicle,
  createVehicle,
  deactivateVehicle,
  listVehicleAssignments,
  listVehicles,
  unassignVehicle,
  updateVehicle,
  type VehicleAssignmentItem,
  type VehicleItem,
} from '../../services/vehiclesApi';
import { listDrivers } from '../../services/driversApi';
import { useAuth } from '../../contexts/authContextStore';
import { parseApiError } from '../../lib/apiClient';
import { formatEnumLabel } from '../../lib/dateUtils';
import { EmptyState } from '../../components/EmptyState';
import {
  Banner,
  ConfirmDialog,
  Drawer,
  Modal,
  PageHeader,
  Pagination,
  Skeleton,
  StatusBadge,
} from '../../components/ui';
import type { Driver, VehicleType } from '../../lib/types';

type StatusFilter = 'ACTIVE' | 'ALL';

export default function VehiclesPage() {
  const { session } = useAuth();
  const isAdmin = session?.role === 'ADMIN';
  const canViewHistory = session?.role === 'ADMIN' || session?.role === 'OPERATOR';

  const [vehicles, setVehicles] = useState<VehicleItem[]>([]);
  const [filter, setFilter] = useState<StatusFilter>('ACTIVE');
  const [query, setQuery] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  const [createOpen, setCreateOpen] = useState(false);
  const [editTarget, setEditTarget] = useState<VehicleItem | null>(null);
  const [modalError, setModalError] = useState<string | null>(null);
  const [regNumber, setRegNumber] = useState('');
  const [vehicleType, setVehicleType] = useState<VehicleType>('TWO_WHEELER');
  const [saving, setSaving] = useState(false);

  const [assignTarget, setAssignTarget] = useState<VehicleItem | null>(null);
  const [drivers, setDrivers] = useState<Driver[]>([]);
  const [driversLoading, setDriversLoading] = useState(false);
  const [selectedDriverId, setSelectedDriverId] = useState('');
  const [assignError, setAssignError] = useState<string | null>(null);
  const [assignSaving, setAssignSaving] = useState(false);

  const [unassignTarget, setUnassignTarget] = useState<VehicleItem | null>(null);
  const [deactivateTarget, setDeactivateTarget] = useState<VehicleItem | null>(null);
  const [statusBusyId, setStatusBusyId] = useState<string | null>(null);

  const [historyTarget, setHistoryTarget] = useState<VehicleItem | null>(null);
  const [historyItems, setHistoryItems] = useState<VehicleAssignmentItem[]>([]);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [historyError, setHistoryError] = useState<string | null>(null);

  const requestSeqRef = useRef(0);

  const fetchVehicles = useCallback(async () => {
    const seq = ++requestSeqRef.current;
    setError(null);
    try {
      const data = await listVehicles(page, 20, filter === 'ALL');
      if (seq !== requestSeqRef.current) return;
      setVehicles(data.content);
      setTotalPages(data.totalPages);
      setTotalElements(data.totalElements);
    } catch (err) {
      if (seq !== requestSeqRef.current) return;
      setError(parseApiError(err).message);
    } finally {
      if (seq === requestSeqRef.current) {
        setLoading(false);
      }
    }
  }, [page, filter]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void fetchVehicles();
    }, 0);
    return () => window.clearTimeout(timer);
  }, [fetchVehicles]);

  const filtered = useMemo(() => {
    const needle = query.trim().toLowerCase();
    if (!needle) return vehicles;
    return vehicles.filter(
      (v) =>
        v.registrationNumber.toLowerCase().includes(needle) ||
        formatEnumLabel(v.vehicleType).toLowerCase().includes(needle) ||
        v.vehicleType.toLowerCase().includes(needle) ||
        (v.assignedDriverName ?? '').toLowerCase().includes(needle) ||
        (v.assignedDriverCode ?? '').toLowerCase().includes(needle) ||
        v.id.toLowerCase().includes(needle)
    );
  }, [vehicles, query]);

  const driverVehicleMap = useMemo(() => {
    const map = new Map<string, string>();
    for (const v of vehicles) {
      if (v.assignedDriverId) {
        map.set(v.assignedDriverId, v.registrationNumber);
      }
    }
    return map;
  }, [vehicles]);

  const openCreateModal = () => {
    setEditTarget(null);
    setRegNumber('');
    setVehicleType('TWO_WHEELER');
    setModalError(null);
    setCreateOpen(true);
  };

  const openEditModal = (vehicle: VehicleItem) => {
    setCreateOpen(false);
    setEditTarget(vehicle);
    setRegNumber(vehicle.registrationNumber);
    setVehicleType(vehicle.vehicleType);
    setModalError(null);
  };

  const closeFormModal = () => {
    setCreateOpen(false);
    setEditTarget(null);
    setModalError(null);
    setRegNumber('');
    setVehicleType('TWO_WHEELER');
  };

  const openAssignModal = async (vehicle: VehicleItem) => {
    setAssignTarget(vehicle);
    setSelectedDriverId(vehicle.assignedDriverId ?? '');
    setAssignError(null);
    setDriversLoading(true);
    try {
      const data = await listDrivers(0, 100);
      setDrivers(data.content.filter((d) => d.active));
    } catch (err) {
      setAssignError(parseApiError(err).message);
    } finally {
      setDriversLoading(false);
    }
  };

  const closeAssignModal = () => {
    setAssignTarget(null);
    setSelectedDriverId('');
    setAssignError(null);
  };

  const openHistoryDrawer = async (vehicle: VehicleItem) => {
    setHistoryTarget(vehicle);
    setHistoryItems([]);
    setHistoryError(null);
    setHistoryLoading(true);
    try {
      const data = await listVehicleAssignments(vehicle.id, 0, 50);
      setHistoryItems(data.content);
    } catch (err) {
      setHistoryError(parseApiError(err).message);
    } finally {
      setHistoryLoading(false);
    }
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    const trimmed = regNumber.trim();
    if (!trimmed) {
      setModalError('Registration number is required.');
      return;
    }

    setSaving(true);
    setModalError(null);
    setError(null);
    try {
      if (editTarget) {
        const updated = await updateVehicle(editTarget.id, {
          registrationNumber: trimmed,
          vehicleType,
        });
        setVehicles((prev) => prev.map((v) => (v.id === updated.id ? updated : v)));
        const msg = `Updated vehicle ${updated.registrationNumber}.`;
        setMessage(msg);
        toast.success(msg);
        closeFormModal();
      } else {
        const created = await createVehicle({ registrationNumber: trimmed, vehicleType });
        const msg = `Registered vehicle ${created.registrationNumber}.`;
        setMessage(msg);
        toast.success(msg);
        closeFormModal();
        if (page !== 0) {
          setLoading(true);
          setPage(0);
        } else {
          await fetchVehicles();
        }
      }
    } catch (err) {
      setModalError(parseApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  const handleAssignSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (!assignTarget || !selectedDriverId) {
      setAssignError('Please select a driver.');
      return;
    }
    setAssignSaving(true);
    setAssignError(null);
    setError(null);
    try {
      const updated = await assignVehicle(assignTarget.id, selectedDriverId);
      const msg = `Assigned ${updated.registrationNumber} to ${updated.assignedDriverName ?? 'driver'}.`;
      setMessage(msg);
      toast.success(msg);
      closeAssignModal();
      await fetchVehicles();
    } catch (err) {
      setAssignError(parseApiError(err).message);
    } finally {
      setAssignSaving(false);
    }
  };

  const confirmUnassign = async () => {
    if (!unassignTarget) return;
    setStatusBusyId(unassignTarget.id);
    setError(null);
    try {
      const updated = await unassignVehicle(unassignTarget.id);
      const msg = `Removed driver assignment from ${updated.registrationNumber}.`;
      setMessage(msg);
      toast.success(msg);
      setUnassignTarget(null);
      await fetchVehicles();
    } catch (err) {
      const msg = parseApiError(err).message;
      setError(msg);
      toast.error(msg);
    } finally {
      setStatusBusyId(null);
    }
  };

  const confirmDeactivate = async () => {
    if (!deactivateTarget) return;
    setStatusBusyId(deactivateTarget.id);
    setError(null);
    try {
      await deactivateVehicle(deactivateTarget.id);
      const msg = `Deactivated vehicle ${deactivateTarget.registrationNumber}.`;
      setMessage(msg);
      toast.success(msg);
      setDeactivateTarget(null);
      await fetchVehicles();
    } catch (err) {
      const msg = parseApiError(err).message;
      setError(msg);
      toast.error(msg);
    } finally {
      setStatusBusyId(null);
    }
  };

  const handleReactivate = async (vehicle: VehicleItem) => {
    setStatusBusyId(vehicle.id);
    setError(null);
    try {
      const updated = await updateVehicle(vehicle.id, { active: true });
      const msg = `Reactivated vehicle ${updated.registrationNumber}.`;
      setMessage(msg);
      toast.success(msg);
      await fetchVehicles();
    } catch (err) {
      const msg = parseApiError(err).message;
      setError(msg);
      toast.error(msg);
    } finally {
      setStatusBusyId(null);
    }
  };

  const formModalOpen = createOpen || editTarget !== null;

  return (
    <>
      <PageHeader
        title="Vehicles"
        subtitle="Manage your fleet registry, assign drivers, and trace historical vehicle usage."
        actions={
          <>
            <div className="ra-tabs" role="tablist" aria-label="Vehicle status filter">
              {([
                { key: 'ACTIVE', label: 'Active' },
                { key: 'ALL', label: 'All' },
              ] as const).map((tab) => (
                <button
                  key={tab.key}
                  type="button"
                  role="tab"
                  aria-selected={filter === tab.key}
                  className={`ra-tab${filter === tab.key ? ' active' : ''}`}
                  onClick={() => {
                    if (filter === tab.key) return;
                    setLoading(true);
                    setPage(0);
                    setFilter(tab.key);
                  }}
                >
                  {tab.label}
                </button>
              ))}
            </div>
            {isAdmin && (
              <button type="button" className="ra-btn ra-btn-primary" onClick={openCreateModal}>
                <Plus size={15} aria-hidden="true" />
                <span>Register vehicle</span>
              </button>
            )}
          </>
        }
      />

      {message && <Banner tone="healthy">{message}</Banner>}
      {error && <Banner tone="critical">{error}</Banner>}

      <div className="ra-card-flush">
        <div
          style={{
            padding: '12px 16px',
            borderBottom: '1px solid var(--border-default)',
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            gap: '12px',
            flexWrap: 'wrap',
          }}
        >
          <div style={{ position: 'relative', width: '100%', maxWidth: '340px' }}>
            <Search
              size={15}
              aria-hidden="true"
              style={{ position: 'absolute', left: '10px', top: '11px', color: 'var(--text-muted)' }}
            />
            <input
              className="ra-input"
              placeholder="Filter by registration, type, or driver..."
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              style={{ paddingLeft: '32px' }}
              aria-label="Filter vehicles"
            />
          </div>
          <span className="mono" style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
            {totalElements} {filter === 'ACTIVE' ? 'active ' : ''}vehicle{totalElements === 1 ? '' : 's'}
          </span>
        </div>

        {loading && vehicles.length === 0 ? (
          <div style={{ padding: '20px', display: 'flex', flexDirection: 'column', gap: '12px' }}>
            <Skeleton height={44} />
            <Skeleton height={44} />
            <Skeleton height={44} />
          </div>
        ) : filtered.length === 0 ? (
          <EmptyState
            title={query ? 'No matching vehicles' : filter === 'ACTIVE' ? 'No active vehicles' : 'No vehicles registered'}
            message={
              query
                ? 'No vehicles on this page matched your filter.'
                : 'Add your fleet vehicles to assign them to drivers and trace trips and incidents.'
            }
            action={
              !query && isAdmin ? (
                <button type="button" className="ra-btn ra-btn-primary ra-btn-sm" onClick={openCreateModal}>
                  Register vehicle
                </button>
              ) : undefined
            }
          />
        ) : (
          <>
            <div className="ra-table-wrap">
              <table className="ra-table">
                <thead>
                  <tr>
                    <th>Registration</th>
                    <th>Type</th>
                    <th>Assigned driver</th>
                    <th>Status</th>
                    {(isAdmin || canViewHistory) && <th style={{ textAlign: 'right' }}>Actions</th>}
                  </tr>
                </thead>
                <tbody>
                  {filtered.map((v) => {
                    const busy = statusBusyId === v.id;
                    return (
                      <tr key={v.id}>
                        <td>
                          <div
                            style={{ display: 'inline-flex', alignItems: 'center', gap: '8px', fontWeight: 600 }}
                            className="mono"
                          >
                            <Truck size={15} aria-hidden="true" style={{ color: 'var(--text-muted)' }} />
                            <span>{v.registrationNumber}</span>
                          </div>
                        </td>
                        <td>
                          <StatusBadge tone="neutral">{formatEnumLabel(v.vehicleType)}</StatusBadge>
                        </td>
                        <td>
                          {v.assignedDriverId ? (
                            <div style={{ display: 'flex', flexDirection: 'column', gap: '2px' }}>
                              <Link
                                to={`/drivers/${v.assignedDriverId}`}
                                style={{ fontWeight: 600, color: 'var(--text-primary)', textDecoration: 'underline' }}
                              >
                                {v.assignedDriverName ?? 'Assigned driver'}
                              </Link>
                              {v.assignedDriverCode && (
                                <span className="mono" style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                                  {v.assignedDriverCode}
                                </span>
                              )}
                            </div>
                          ) : (
                            <span style={{ color: 'var(--text-muted)', fontSize: '13px' }}>Unassigned</span>
                          )}
                        </td>
                        <td>
                          <StatusBadge tone={v.active ? 'healthy' : 'neutral'}>
                            {v.active ? 'Active' : 'Inactive'}
                          </StatusBadge>
                        </td>
                        {(isAdmin || canViewHistory) && (
                          <td style={{ textAlign: 'right' }}>
                            <div style={{ display: 'inline-flex', gap: '6px', flexWrap: 'wrap', justifyContent: 'flex-end' }}>
                              {isAdmin && v.active && (
                                <button
                                  type="button"
                                  className="ra-btn ra-btn-sm ra-btn-primary"
                                  disabled={busy}
                                  onClick={() => void openAssignModal(v)}
                                >
                                  <UserPlus size={13} aria-hidden="true" />
                                  <span>{v.assignedDriverId ? 'Reassign' : 'Assign'}</span>
                                </button>
                              )}
                              {isAdmin && v.assignedDriverId && (
                                <button
                                  type="button"
                                  className="ra-btn ra-btn-sm"
                                  disabled={busy}
                                  onClick={() => setUnassignTarget(v)}
                                >
                                  <UserMinus size={13} aria-hidden="true" />
                                  <span>Unassign</span>
                                </button>
                              )}
                              {canViewHistory && (
                                <button
                                  type="button"
                                  className="ra-btn ra-btn-sm"
                                  onClick={() => void openHistoryDrawer(v)}
                                >
                                  <History size={13} aria-hidden="true" />
                                  <span>History</span>
                                </button>
                              )}
                              {isAdmin && (
                                <button
                                  type="button"
                                  className="ra-btn ra-btn-sm"
                                  disabled={busy}
                                  onClick={() => openEditModal(v)}
                                >
                                  <Pencil size={13} aria-hidden="true" />
                                  <span>Edit</span>
                                </button>
                              )}
                              {isAdmin && (
                                v.active ? (
                                  <button
                                    type="button"
                                    className="ra-btn ra-btn-sm"
                                    style={{ color: 'var(--status-critical-text)' }}
                                    disabled={busy}
                                    onClick={() => setDeactivateTarget(v)}
                                  >
                                    <Power size={13} aria-hidden="true" />
                                    <span>Deactivate</span>
                                  </button>
                                ) : (
                                  <button
                                    type="button"
                                    className="ra-btn ra-btn-sm"
                                    disabled={busy}
                                    onClick={() => void handleReactivate(v)}
                                  >
                                    <RotateCcw size={13} aria-hidden="true" />
                                    <span>{busy ? 'Working...' : 'Reactivate'}</span>
                                  </button>
                                )
                              )}
                            </div>
                          </td>
                        )}
                      </tr>
                    );
                  })}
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

      <Modal
        open={formModalOpen}
        title={editTarget ? `Edit vehicle - ${editTarget.registrationNumber}` : 'Register vehicle'}
        onClose={closeFormModal}
      >
        <form onSubmit={(e) => void handleSubmit(e)} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          {modalError && <Banner tone="critical">{modalError}</Banner>}
          <div className="ra-field">
            <label htmlFor="veh-reg" className="ra-label">Registration number</label>
            <input
              id="veh-reg"
              required
              maxLength={50}
              className="ra-input"
              placeholder="MH12AB1234"
              value={regNumber}
              onChange={(e) => {
                setRegNumber(e.target.value);
                setModalError(null);
              }}
            />
          </div>
          <div className="ra-field">
            <label htmlFor="veh-type" className="ra-label">Vehicle type</label>
            <select
              id="veh-type"
              className="ra-select"
              value={vehicleType}
              onChange={(e) => setVehicleType(e.target.value as VehicleType)}
            >
              <option value="TWO_WHEELER">Two Wheeler</option>
              <option value="TRUCK">Truck</option>
              <option value="CAR">Car</option>
            </select>
          </div>
          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px' }}>
            <button type="button" className="ra-btn" onClick={closeFormModal} disabled={saving}>
              Cancel
            </button>
            <button type="submit" className="ra-btn ra-btn-primary" disabled={saving}>
              {saving ? 'Saving...' : editTarget ? 'Save changes' : 'Save vehicle'}
            </button>
          </div>
        </form>
      </Modal>

      <Modal
        open={assignTarget !== null}
        title={
          assignTarget
            ? `${assignTarget.assignedDriverId ? 'Reassign' : 'Assign'} ${assignTarget.registrationNumber}`
            : 'Assign vehicle'
        }
        onClose={closeAssignModal}
      >
        <form onSubmit={(e) => void handleAssignSubmit(e)} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          {assignError && <Banner tone="critical">{assignError}</Banner>}
          <p style={{ margin: 0, fontSize: '13px', color: 'var(--text-secondary)' }}>
            One driver can hold one active vehicle at a time. Selecting a driver who already has another vehicle automatically moves them here.
          </p>
          <div className="ra-field">
            <label htmlFor="veh-assign-driver" className="ra-label">Driver</label>
            {driversLoading ? (
              <Skeleton height={38} />
            ) : drivers.length === 0 ? (
              <p style={{ margin: 0, fontSize: '13px', color: 'var(--text-muted)' }}>
                No active drivers found. <Link to="/add-driver" style={{ textDecoration: 'underline' }}>Add a driver</Link> first.
              </p>
            ) : (
              <select
                id="veh-assign-driver"
                className="ra-select"
                required
                value={selectedDriverId}
                onChange={(e) => {
                  setSelectedDriverId(e.target.value);
                  setAssignError(null);
                }}
              >
                <option value="">Select a driver...</option>
                {drivers.map((d) => {
                  const heldVehicle = driverVehicleMap.get(d.id);
                  const note =
                    heldVehicle && assignTarget && heldVehicle !== assignTarget.registrationNumber
                      ? ` (currently ${heldVehicle})`
                      : '';
                  return (
                    <option key={d.id} value={d.id}>
                      {d.name} ({d.employeeCode}){note}
                    </option>
                  );
                })}
              </select>
            )}
          </div>
          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px' }}>
            <button type="button" className="ra-btn" onClick={closeAssignModal} disabled={assignSaving}>
              Cancel
            </button>
            <button
              type="submit"
              className="ra-btn ra-btn-primary"
              disabled={assignSaving || driversLoading || drivers.length === 0 || !selectedDriverId}
            >
              {assignSaving ? 'Assigning...' : assignTarget?.assignedDriverId ? 'Reassign vehicle' : 'Assign vehicle'}
            </button>
          </div>
        </form>
      </Modal>

      <ConfirmDialog
        open={unassignTarget !== null}
        title="Unassign driver"
        description={
          unassignTarget
            ? `Remove ${unassignTarget.assignedDriverName ?? 'this driver'} from ${unassignTarget.registrationNumber}? Historical trips and safety incidents will keep this vehicle linked.`
            : ''
        }
        confirmLabel="Unassign"
        loading={unassignTarget !== null && statusBusyId === unassignTarget.id}
        onConfirm={() => void confirmUnassign()}
        onCancel={() => setUnassignTarget(null)}
      />

      <ConfirmDialog
        open={deactivateTarget !== null}
        title="Deactivate vehicle"
        description={
          deactivateTarget
            ? `Deactivate ${deactivateTarget.registrationNumber}? Any current driver assignment will be closed, and you can reactivate it anytime from the All tab.`
            : ''
        }
        confirmLabel="Deactivate"
        danger
        loading={deactivateTarget !== null && statusBusyId === deactivateTarget.id}
        onConfirm={() => void confirmDeactivate()}
        onCancel={() => setDeactivateTarget(null)}
      />

      <Drawer
        open={historyTarget !== null}
        title={historyTarget ? `Assignment history - ${historyTarget.registrationNumber}` : 'Assignment history'}
        onClose={() => setHistoryTarget(null)}
      >
        {historyLoading ? (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
            <Skeleton height={54} />
            <Skeleton height={54} />
          </div>
        ) : historyError ? (
          <Banner tone="critical">{historyError}</Banner>
        ) : historyItems.length === 0 ? (
          <EmptyState
            title="No assignment history"
            message="This vehicle has not been assigned to any driver yet."
          />
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
            {historyItems.map((item) => (
              <div
                key={item.id}
                style={{
                  padding: '12px',
                  borderRadius: 'var(--radius-control)',
                  border: '1px solid var(--border-default)',
                  display: 'flex',
                  flexDirection: 'column',
                  gap: '6px',
                }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '8px' }}>
                  <div style={{ fontWeight: 600, fontSize: '13.5px' }}>
                    {item.driverName}
                    {item.driverEmployeeCode ? ` (${item.driverEmployeeCode})` : ''}
                  </div>
                  <StatusBadge tone={item.unassignedAt ? 'neutral' : 'healthy'}>
                    {item.unassignedAt ? 'Ended' : 'Current'}
                  </StatusBadge>
                </div>
                <div className="mono" style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                  Assigned: {new Date(item.assignedAt).toLocaleString()}
                  {item.assignedByUsername ? ` by ${item.assignedByUsername}` : ''}
                </div>
                {item.unassignedAt && (
                  <div className="mono" style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                    Ended: {new Date(item.unassignedAt).toLocaleString()}
                    {item.unassignedByUsername ? ` by ${item.unassignedByUsername}` : ''}
                  </div>
                )}
              </div>
            ))}
          </div>
        )}
      </Drawer>
    </>
  );
}
