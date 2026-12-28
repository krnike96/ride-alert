import { useState, type FormEvent } from 'react';
import { createDriver } from '../../services/driversApi';
import { parseApiError, type ApiError } from '../../lib/apiClient';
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

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setIsAdding(true);
    setMessage(null);
    setError(null);
    try {
      const created = await createDriver(form);
      setMessage(`Driver ${created.name} (${created.employeeCode}) registered successfully!`);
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
    <div className="main-content">
      <div className="header">
        <h1>Add New Driver</h1>
      </div>

      <div className="glass-panel" style={{ maxWidth: '600px' }}>
        <h2 style={{ marginTop: 0, marginBottom: '24px', fontSize: '1.2rem' }}>Driver Registration</h2>

        {message && (
          <div style={{ padding: '12px', background: 'rgba(16,185,129,0.2)', color: 'var(--success-green)', borderRadius: '12px', marginBottom: '16px' }}>
            {message}
          </div>
        )}
        {error && (
          <div className="error-message" style={{ marginBottom: '16px' }}>
            <div>{error.message}</div>
            {error.fieldErrors.map((fe) => (
              <div key={fe.field} style={{ fontSize: '0.8rem', marginTop: '4px' }}>
                {fe.field}: {fe.message}
              </div>
            ))}
          </div>
        )}

        <form onSubmit={(e) => void handleSubmit(e)}>
          <div className="input-group" style={{ marginBottom: '16px' }}>
            <label htmlFor="employeeCode">Employee Code (Unique per company)</label>
            <input id="employeeCode" required value={form.employeeCode} onChange={(e) => setForm({ ...form, employeeCode: e.target.value })} className="glass-input" placeholder="e.g., DRV-1001" />
          </div>
          <div className="input-group" style={{ marginBottom: '16px' }}>
            <label htmlFor="initialPin">Initial Driver PIN (min 4 chars)</label>
            <input id="initialPin" type="password" minLength={4} maxLength={32} required value={form.initialPin} onChange={(e) => setForm({ ...form, initialPin: e.target.value })} className="glass-input" />
          </div>
          <div className="input-group" style={{ marginBottom: '16px' }}>
            <label htmlFor="name">Full Name</label>
            <input id="name" required value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} className="glass-input" />
          </div>
          <div className="input-group" style={{ marginBottom: '16px' }}>
            <label htmlFor="defaultVehicleType">Default Vehicle Type</label>
            <select id="defaultVehicleType" value={form.defaultVehicleType} onChange={(e) => setForm({ ...form, defaultVehicleType: e.target.value as VehicleType })} className="glass-input">
              <option value="TWO_WHEELER">Two Wheeler</option>
              <option value="TRUCK">Truck</option>
              <option value="CAR">Car</option>
            </select>
          </div>
          <div className="input-group" style={{ marginBottom: '16px' }}>
            <label htmlFor="personalContact">Personal Contact</label>
            <input id="personalContact" value={form.personalContact} onChange={(e) => setForm({ ...form, personalContact: e.target.value })} className="glass-input" />
          </div>
          <div className="input-group" style={{ marginBottom: '16px' }}>
            <label htmlFor="emergencyContact">Emergency Contact</label>
            <input id="emergencyContact" value={form.emergencyContact} onChange={(e) => setForm({ ...form, emergencyContact: e.target.value })} className="glass-input" />
          </div>
          <div className="input-group" style={{ marginBottom: '16px' }}>
            <label htmlFor="address">Address</label>
            <input id="address" value={form.address} onChange={(e) => setForm({ ...form, address: e.target.value })} className="glass-input" />
          </div>
          <div style={{ marginBottom: '24px' }}>
            <label style={{ display: 'flex', alignItems: 'center', color: 'var(--text-muted)' }}>
              <input type="checkbox" checked={form.hasLicence} onChange={(e) => setForm({ ...form, hasLicence: e.target.checked })} style={{ marginRight: '8px' }} />
              Has Valid Licence
            </label>
          </div>
          <button type="submit" disabled={isAdding} className="action-btn primary" style={{ width: '100%' }}>
            {isAdding ? 'Registering...' : 'Register Driver'}
          </button>
        </form>
      </div>
    </div>
  );
}
