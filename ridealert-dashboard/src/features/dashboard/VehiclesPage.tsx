import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { Plus, Truck } from 'lucide-react';
import { toast } from 'sonner';
import { createVehicle, listVehicles, type VehicleItem } from '../../services/vehiclesApi';
import { parseApiError } from '../../lib/apiClient';
import { EmptyState } from '../../components/EmptyState';
import {
  Banner,
  Modal,
  PageHeader,
  Pagination,
  Skeleton,
  StatusBadge,
} from '../../components/ui';
import type { VehicleType } from '../../lib/types';

export default function VehiclesPage() {
  const [vehicles, setVehicles] = useState<VehicleItem[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [modalOpen, setModalOpen] = useState(false);
  const [modalError, setModalError] = useState<string | null>(null);
  const [regNumber, setRegNumber] = useState('');
  const [vehicleType, setVehicleType] = useState<VehicleType>('TWO_WHEELER');
  const [saving, setSaving] = useState(false);

  const fetchVehicles = useCallback(async () => {
    setError(null);
    try {
      const data = await listVehicles(page, 20);
      setVehicles(data.content);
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
      void fetchVehicles();
    }, 0);
    return () => window.clearTimeout(timer);
  }, [fetchVehicles]);

  const closeModal = () => {
    setModalOpen(false);
    setModalError(null);
    setRegNumber('');
    setVehicleType('TWO_WHEELER');
  };

  const handleCreate = async (e: FormEvent) => {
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
      const created = await createVehicle({ registrationNumber: trimmed, vehicleType });
      const msg = `Registered vehicle ${created.registrationNumber}.`;
      setMessage(msg);
      toast.success(msg);
      closeModal();
      if (page !== 0) {
        setPage(0);
      } else {
        await fetchVehicles();
      }
    } catch (err) {
      setModalError(parseApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <PageHeader
        title="Vehicles"
        subtitle="Fleet vehicle registry scoped to your organization."
        actions={
          <button type="button" className="ra-btn ra-btn-primary" onClick={() => setModalOpen(true)}>
            <Plus size={15} aria-hidden="true" />
            <span>Register vehicle</span>
          </button>
        }
      />

      {message && <Banner tone="healthy">{message}</Banner>}
      {error && <Banner tone="critical">{error}</Banner>}

      <div className="ra-card-flush">
        {loading && vehicles.length === 0 ? (
          <div style={{ padding: '20px', display: 'flex', flexDirection: 'column', gap: '12px' }}>
            <Skeleton height={44} />
            <Skeleton height={44} />
          </div>
        ) : vehicles.length === 0 ? (
          <EmptyState
            title="No vehicles registered"
            message="Register your fleet vehicles here. Driver assignment and device telemetry linkage are not yet exposed by the backend API."
            action={
              <button type="button" className="ra-btn ra-btn-primary ra-btn-sm" onClick={() => setModalOpen(true)}>
                Register vehicle
              </button>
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
                  </tr>
                </thead>
                <tbody>
                  {vehicles.map((v) => (
                    <tr key={v.id}>
                      <td>
                        <div style={{ display: 'inline-flex', alignItems: 'center', gap: '8px', fontWeight: 600 }} className="mono">
                          <Truck size={15} aria-hidden="true" style={{ color: 'var(--text-muted)' }} />
                          <span>{v.registrationNumber}</span>
                        </div>
                      </td>
                      <td><StatusBadge tone="neutral">{v.vehicleType}</StatusBadge></td>
                      <td>
                        <StatusBadge tone={v.active ? 'healthy' : 'neutral'}>
                          {v.active ? 'Active' : 'Inactive'}
                        </StatusBadge>
                      </td>
                      <td className="mono" style={{ fontSize: '12px', color: 'var(--text-muted)' }}>{v.id}</td>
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

      <Modal open={modalOpen} title="Register vehicle" onClose={closeModal}>
        <form onSubmit={(e) => void handleCreate(e)} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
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
            <button type="button" className="ra-btn" onClick={closeModal}>Cancel</button>
            <button type="submit" className="ra-btn ra-btn-primary" disabled={saving}>
              {saving ? 'Saving...' : 'Save vehicle'}
            </button>
          </div>
        </form>
      </Modal>
    </>
  );
}
