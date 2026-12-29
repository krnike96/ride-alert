import { useState, type FormEvent } from 'react';
import { toast } from 'sonner';
import { createDriver } from '../../services/driversApi';
import { parseApiError, type ApiError } from '../../lib/apiClient';
import { Banner, PageHeader } from '../../components/ui';
import type { VehicleType } from '../../lib/types';

export default function AddDriver() {
  const [form, setForm] = useState({
    employeeCode: '',
    initialPin: '',
    name: '',
    address: '',
    personalContact: '',
    emergencyContact: '',
    hasLicence: true,
    defaultVehicleType: 'TWO_WHEELER' as VehicleType,
  });
  const [isAdding, setIsAdding] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<ApiError | null>(null);

  const getFieldError = (field: string) => error?.fieldErrors.find((fe) => fe.field === field)?.message;

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setIsAdding(true);
    setMessage(null);
    setError(null);
    try {
      const created = await createDriver(form);
      const msg = `Driver ${created.name} (${created.employeeCode}) registered successfully.`;
      setMessage(msg);
      toast.success(msg);
      setForm({
        employeeCode: '',
        initialPin: '',
        name: '',
        address: '',
        personalContact: '',
        emergencyContact: '',
        hasLicence: true,
        defaultVehicleType: 'TWO_WHEELER',
      });
    } catch (err) {
      setError(parseApiError(err));
    } finally {
      setIsAdding(false);
    }
  };

  return (
    <>
      <PageHeader
        title="Add new driver"
        subtitle="Create a driver record with an employee code and initial PIN for Android sign-in."
      />

      <div className="ra-card" style={{ maxWidth: '640px' }}>
        <form onSubmit={(e) => void handleSubmit(e)} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          {message && <Banner tone="healthy">{message}</Banner>}
          {error && <Banner tone="critical">{error.message}</Banner>}

          <div className="ra-grid-2">
            <div className="ra-field">
              <label htmlFor="employeeCode" className="ra-label">Employee Code (Unique per company)</label>
              <input
                id="employeeCode"
                required
                value={form.employeeCode}
                onChange={(e) => setForm({ ...form, employeeCode: e.target.value })}
                className="ra-input"
                placeholder="DRV-1001"
              />
              {getFieldError('employeeCode') && <span className="ra-field-error">{getFieldError('employeeCode')}</span>}
            </div>

            <div className="ra-field">
              <label htmlFor="initialPin" className="ra-label">Initial Driver PIN (min 4 chars)</label>
              <input
                id="initialPin"
                type="password"
                autoComplete="new-password"
                minLength={4}
                maxLength={32}
                required
                value={form.initialPin}
                onChange={(e) => setForm({ ...form, initialPin: e.target.value })}
                className="ra-input"
              />
              {getFieldError('initialPin') && <span className="ra-field-error">{getFieldError('initialPin')}</span>}
            </div>
          </div>

          <div className="ra-grid-2">
            <div className="ra-field">
              <label htmlFor="name" className="ra-label">Full Name</label>
              <input
                id="name"
                required
                value={form.name}
                onChange={(e) => setForm({ ...form, name: e.target.value })}
                className="ra-input"
              />
              {getFieldError('name') && <span className="ra-field-error">{getFieldError('name')}</span>}
            </div>

            <div className="ra-field">
              <label htmlFor="defaultVehicleType" className="ra-label">Default Vehicle Type</label>
              <select
                id="defaultVehicleType"
                value={form.defaultVehicleType}
                onChange={(e) => setForm({ ...form, defaultVehicleType: e.target.value as VehicleType })}
                className="ra-select"
              >
                <option value="TWO_WHEELER">Two Wheeler</option>
                <option value="TRUCK">Truck</option>
                <option value="CAR">Car</option>
              </select>
            </div>
          </div>

          <div className="ra-grid-2">
            <div className="ra-field">
              <label htmlFor="personalContact" className="ra-label">Personal Contact</label>
              <input
                id="personalContact"
                type="tel"
                value={form.personalContact}
                onChange={(e) => setForm({ ...form, personalContact: e.target.value })}
                className="ra-input"
              />
              {getFieldError('personalContact') && <span className="ra-field-error">{getFieldError('personalContact')}</span>}
            </div>

            <div className="ra-field">
              <label htmlFor="emergencyContact" className="ra-label">Emergency Contact</label>
              <input
                id="emergencyContact"
                type="tel"
                value={form.emergencyContact}
                onChange={(e) => setForm({ ...form, emergencyContact: e.target.value })}
                className="ra-input"
              />
              {getFieldError('emergencyContact') && <span className="ra-field-error">{getFieldError('emergencyContact')}</span>}
            </div>
          </div>

          <div className="ra-field">
            <label htmlFor="address" className="ra-label">Address</label>
            <input
              id="address"
              value={form.address}
              onChange={(e) => setForm({ ...form, address: e.target.value })}
              className="ra-input"
            />
            {getFieldError('address') && <span className="ra-field-error">{getFieldError('address')}</span>}
          </div>

          <label style={{ display: 'inline-flex', alignItems: 'center', gap: '8px', fontSize: '13px', color: 'var(--text-primary)' }}>
            <input
              type="checkbox"
              checked={form.hasLicence}
              onChange={(e) => setForm({ ...form, hasLicence: e.target.checked })}
            />
            Has valid driving licence
          </label>

          <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
            <button type="submit" disabled={isAdding} className="ra-btn ra-btn-primary">
              {isAdding ? 'Registering...' : 'Register Driver'}
            </button>
          </div>
        </form>
      </div>
    </>
  );
}
