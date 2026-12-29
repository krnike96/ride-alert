import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Eye, EyeOff, ShieldAlert } from 'lucide-react';
import { useAuth } from '../../contexts/authContextStore';
import { parseApiError } from '../../lib/apiClient';
import { Banner } from '../../components/ui';

export default function Login() {
  const [identifier, setIdentifier] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState('');
  const [isLoading, setIsLoading] = useState(false);
  const navigate = useNavigate();
  const { login } = useAuth();

  const handleLogin = async (e: FormEvent) => {
    e.preventDefault();
    setIsLoading(true);
    setError('');
    try {
      await login({ identifier, password });
      navigate('/');
    } catch (err) {
      setError(parseApiError(err).message);
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div className="ra-auth-shell">
      <aside className="ra-auth-aside">
        <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
          <img src="/assets/logo/logo-symbol.svg" alt="RideAlert" width={36} height={36} />
          <span style={{ fontFamily: 'var(--font-display)', fontWeight: 700, fontSize: '20px' }}>
            RideAlert
          </span>
        </div>

        <div style={{ maxWidth: '420px' }}>
          <h2 style={{ color: '#FFFFFF', fontSize: '30px', lineHeight: 1.2, marginBottom: '12px' }}>
            Fleet safety control center
          </h2>
          <p style={{ color: '#CBD5E1', margin: 0, fontSize: '15px', lineHeight: 1.6 }}>
            Monitor fatigue warnings, critical microsleep alerts, and driver safety events across your organization with tenant-isolated real-time updates.
          </p>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '8px', color: '#94A3B8', fontSize: '12.5px' }}>
          <ShieldAlert size={15} aria-hidden="true" />
          <span>On-device detection. Camera frames never leave the driver device.</span>
        </div>
      </aside>

      <main className="ra-auth-main">
        <div className="ra-card ra-auth-card" style={{ padding: '32px' }}>
          <div style={{ marginBottom: '24px' }}>
            <h1 style={{ fontSize: '24px', marginBottom: '6px' }}>Sign in</h1>
            <p style={{ margin: 0, color: 'var(--text-secondary)', fontSize: '14px' }}>
              Enter your fleet administrator credentials.
            </p>
          </div>

          <form onSubmit={(e) => void handleLogin(e)} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
            {error && <Banner tone="critical">{error}</Banner>}

            <div className="ra-field">
              <label htmlFor="identifier" className="ra-label">
                Email or username
              </label>
              <input
                type="text"
                id="identifier"
                value={identifier}
                onChange={(e) => setIdentifier(e.target.value)}
                placeholder="admin@company.com"
                autoComplete="username"
                required
                className="ra-input"
              />
            </div>

            <div className="ra-field">
              <label htmlFor="password" className="ra-label">
                Password
              </label>
              <div style={{ position: 'relative' }}>
                <input
                  type={showPassword ? 'text' : 'password'}
                  id="password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="Enter password"
                  autoComplete="current-password"
                  required
                  className="ra-input"
                  style={{ paddingRight: '42px' }}
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  className="ra-btn ra-btn-ghost ra-btn-icon"
                  style={{ position: 'absolute', right: '2px', top: '1px', minWidth: '36px', minHeight: '36px' }}
                >
                  {showPassword ? <EyeOff size={16} /> : <Eye size={16} />}
                </button>
              </div>
            </div>

            <button
              type="submit"
              className="ra-btn ra-btn-primary"
              disabled={isLoading}
              style={{ width: '100%', minHeight: '42px', marginTop: '4px' }}
            >
              {isLoading ? 'Signing in...' : 'Sign in'}
            </button>
          </form>

          <p style={{ margin: '20px 0 0 0', textAlign: 'center', fontSize: '13px', color: 'var(--text-secondary)' }}>
            Need a fleet workspace?{' '}
            <Link to="/signup" style={{ color: 'var(--color-brand-primary)', fontWeight: 600, textDecoration: 'none' }}>
              Register fleet
            </Link>
          </p>
        </div>
      </main>
    </div>
  );
}
