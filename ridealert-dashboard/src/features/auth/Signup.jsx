import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../../contexts/AuthContext';
import { parseApiError } from '../../lib/apiClient';
import { getBrowserZoneId } from '../../lib/dateUtils';

export default function Signup() {
  const [companyName, setCompanyName] = useState('');
  const [username, setUsername] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState([]);
  const [loading, setLoading] = useState(false);
  const { signup } = useAuth();
  const navigate = useNavigate();

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setFieldErrors([]);
    setLoading(true);

    try {
      await signup({ companyName, username, email, password, timezone: getBrowserZoneId() });
      navigate('/');
    } catch (err) {
      const apiErr = parseApiError(err);
      setError(apiErr.message);
      setFieldErrors(apiErr.fieldErrors);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', minHeight: '100vh', width: '100%' }}>
      <div className="glass-panel" style={{ maxWidth: '400px', width: '100%', padding: '40px', margin: '20px', display: 'flex', flexDirection: 'column', gap: '24px' }}>
        <div style={{ textAlign: 'center' }}>
          <h1 style={{ margin: '0 0 8px 0', fontSize: '2rem' }}>RideAlert</h1>
          <p style={{ color: 'var(--text-muted)', margin: 0 }}>Register your company fleet</p>
        </div>

        <form onSubmit={handleSubmit} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          {error && (
            <div className="error-message">
              <div>{error}</div>
              {fieldErrors.map((fe) => (
                <div key={fe.field} style={{ fontSize: '0.8rem', marginTop: '4px' }}>
                  {fe.field}: {fe.message}
                </div>
              ))}
            </div>
          )}

          <div className="input-group">
            <label htmlFor="companyName">Company Name</label>
            <input id="companyName" type="text" value={companyName} onChange={(e) => setCompanyName(e.target.value)} required className="glass-input" placeholder="e.g., Acme Logistics" />
          </div>
          <div className="input-group">
            <label htmlFor="username">Admin Username</label>
            <input id="username" type="text" value={username} onChange={(e) => setUsername(e.target.value)} required className="glass-input" placeholder="e.g., admin_acme" />
          </div>
          <div className="input-group">
            <label htmlFor="email">Admin Email</label>
            <input id="email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} required className="glass-input" placeholder="admin@company.com" />
          </div>
          <div className="input-group">
            <label htmlFor="password">Password (min 8 chars)</label>
            <input id="password" type="password" value={password} onChange={(e) => setPassword(e.target.value)} minLength={8} required className="glass-input" placeholder="••••••••" />
          </div>

          <button type="submit" disabled={loading} className="action-btn primary" style={{ width: '100%' }}>
            {loading ? 'Creating Account...' : 'Sign Up'}
          </button>
        </form>

        <div style={{ textAlign: 'center', fontSize: '0.9rem', color: 'var(--text-muted)' }}>
          Already have an account? <Link to="/login" style={{ color: 'var(--accent-coral)', textDecoration: 'none', fontWeight: 600 }}>Sign In</Link>
        </div>
      </div>
    </div>
  );
}
