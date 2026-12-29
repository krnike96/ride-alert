import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent } from 'react';
import { Pencil, Plus, Power, RotateCcw, Search, Truck } from 'lucide-react';
import { toast } from 'sonner';
import {
  createVehicle,
  deactivateVehicle,
  listVehicles,
  updateVehicle,
  type VehicleItem,
} from '../../services/vehiclesApi';
import { useAuth } from '../../contexts/authContextStore';
import { parseApiError } from '../../lib/apiClient';
import { formatEnumLabel } from '../../lib/dateUtils';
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
import type { VehicleType } from '../../lib/types';

type StatusFilter = 'ACTIVE' | 'ALL';

export default function VehiclesPage() {
  const { session } = useAuth();
  const isAdmin = session?.role === 'ADMIN';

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

  const [deactivateTarget, setDeactivateTarget] = useState<VehicleItem | null>(null);
  const [statusBusyId, setStatusBusyId] = useState<string | null>(null);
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
        v.id.toLowerCase().includes(needle)
    );
  }, [vehicles, query]);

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
        subtitle="Manage your organization fleet registry, vehicle types, and active status."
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
          <div style={{ position: 'relative', width: '100%', maxWidth: '320px' }}>
            <Search
              size={15}
              aria-hidden="true"
              style={{ position: 'absolute', left: '10px', top: '11px', color: 'var(--text-muted)' }}
            />
            <input
              className="ra-input"
              placeholder="Filter current page by registration or type..."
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
                : 'Add your fleet vehicles to track registration numbers, types, and active status.'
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
                    <th>Registration number</th>
                    <th>Type</th>
                    <th>Status</th>
                    <th>Vehicle ID</th>
                    {isAdmin && <th style={{ textAlign: 'right' }}>Actions</th>}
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
                          <StatusBadge tone={v.active ? 'healthy' : 'neutral'}>
                            {v.active ? 'Active' : 'Inactive'}
                          </StatusBadge>
                        </td>
                        <td className="mono" style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                          {v.id}
                        </td>
                        {isAdmin && (
                          <td style={{ textAlign: 'right' }}>
                            <div style={{ display: 'inline-flex', gap: '6px' }}>
                              <button
                                type="button"
                                className="ra-btn ra-btn-sm"
                                disabled={busy}
                                onClick={() => openEditModal(v)}
                              >
                                <Pencil size={13} aria-hidden="true" />
                                <span>Edit</span>
                              </button>
                              {v.active ? (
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

      <ConfirmDialog
        open={deactivateTarget !== null}
        title="Deactivate vehicle"
        description={
          deactivateTarget
            ? `Deactivate ${deactivateTarget.registrationNumber}? It will be hidden from the active list, and you can reactivate it anytime from the All tab.`
            : ''
        }
        confirmLabel="Deactivate"
        danger
        loading={deactivateTarget !== null && statusBusyId === deactivateTarget.id}
        onConfirm={() => void confirmDeactivate()}
        onCancel={() => setDeactivateTarget(null)}
      />
    </>
  );
}
