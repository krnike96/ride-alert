import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Download, Eye, EyeOff, ShieldAlert, Smartphone } from 'lucide-react';
import { useAuth } from '../../contexts/authContextStore';
import { useBackendWakeup } from '../../hooks/useBackendWakeup';
import { parseApiError } from '../../lib/apiClient';
import { ANDROID_APK_URL, ANDROID_APP_VERSION } from '../../lib/appDownload';
import { getBrowserZoneId } from '../../lib/dateUtils';
import { Banner } from '../../components/ui';
import type { ApiFieldError } from '../../lib/types';

export default function Signup() {
  const [companyName, setCompanyName] = useState('');
  const [username, setUsername] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState<ApiFieldError[]>([]);
  const [loading, setLoading] = useState(false);
  const waking = useBackendWakeup();
  const { signup } = useAuth();
  const navigate = useNavigate();

  const getFieldError = (field: string) => fieldErrors.find((fe) => fe.field === field)?.message;

  const handleSubmit = async (e: FormEvent) => {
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
            Create your company workspace
          </h2>
          <p style={{ color: '#CBD5E1', margin: 0, fontSize: '15px', lineHeight: 1.6 }}>
            Register your organization to onboard drivers, issue secure PIN credentials, track safety incidents, and manage alert acknowledgements.
          </p>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '8px', color: '#94A3B8', fontSize: '12.5px' }}>
          <ShieldAlert size={15} aria-hidden="true" />
          <span>Strict multi-tenant isolation enforced at database and API layers.</span>
        </div>
      </aside>

      <main className="ra-auth-main">
        <div className="ra-card ra-auth-card" style={{ padding: '32px' }}>
          <div style={{ marginBottom: '24px' }}>
            <h1 style={{ fontSize: '24px', marginBottom: '6px' }}>Register fleet</h1>
            <p style={{ margin: 0, color: 'var(--text-secondary)', fontSize: '14px' }}>
              Set up the primary administrator account for your fleet.
            </p>
          </div>

          <form onSubmit={(e) => void handleSubmit(e)} style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
            {waking && !error && (
              <Banner tone="amber">
                Waking up backend server (free tier cold start can take 30 to 60 seconds)...
              </Banner>
            )}
            {error && <Banner tone="critical">{error}</Banner>}

            <div className="ra-field">
              <label htmlFor="companyName" className="ra-label">
                Company name
              </label>
              <input
                id="companyName"
                type="text"
                value={companyName}
                onChange={(e) => setCompanyName(e.target.value)}
                required
                className="ra-input"
                placeholder="Acme Logistics"
              />
              {getFieldError('companyName') && <span className="ra-field-error">{getFieldError('companyName')}</span>}
            </div>

            <div className="ra-field">
              <label htmlFor="username" className="ra-label">
                Admin username
              </label>
              <input
                id="username"
                type="text"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                required
                autoComplete="username"
                className="ra-input"
                placeholder="admin_acme"
              />
              {getFieldError('username') && <span className="ra-field-error">{getFieldError('username')}</span>}
            </div>

            <div className="ra-field">
              <label htmlFor="email" className="ra-label">
                Admin email
              </label>
              <input
                id="email"
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                required
                autoComplete="email"
                className="ra-input"
                placeholder="admin@company.com"
              />
              {getFieldError('email') && <span className="ra-field-error">{getFieldError('email')}</span>}
            </div>

            <div className="ra-field">
              <label htmlFor="password" className="ra-label">
                Password (minimum 8 characters)
              </label>
              <div style={{ position: 'relative' }}>
                <input
                  id="password"
                  type={showPassword ? 'text' : 'password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  minLength={8}
                  required
                  autoComplete="new-password"
                  className="ra-input"
                  placeholder="Create a strong password"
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
              {getFieldError('password') && <span className="ra-field-error">{getFieldError('password')}</span>}
            </div>

            <button
              type="submit"
              disabled={loading}
              className="ra-btn ra-btn-primary"
              style={{ width: '100%', minHeight: '42px', marginTop: '4px' }}
            >
              {loading ? 'Creating workspace...' : 'Create workspace'}
            </button>
          </form>

          <p style={{ margin: '20px 0 0 0', textAlign: 'center', fontSize: '13px', color: 'var(--text-secondary)' }}>
            Already registered?{' '}
            <Link to="/login" style={{ color: 'var(--color-brand-primary)', fontWeight: 600, textDecoration: 'none' }}>
              Sign in
            </Link>
          </p>

          <div
            style={{
              marginTop: '20px',
              paddingTop: '16px',
              borderTop: '1px solid var(--border-default)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              gap: '8px',
              flexWrap: 'wrap',
            }}
          >
            <div style={{ display: 'inline-flex', alignItems: 'center', gap: '8px', fontSize: '12.5px', color: 'var(--text-secondary)' }}>
              <Smartphone size={15} aria-hidden="true" style={{ color: 'var(--color-brand-primary)' }} />
              <span>Driver app ({ANDROID_APP_VERSION})</span>
            </div>
            <a
              href={ANDROID_APK_URL}
              download
              rel="noopener noreferrer"
              className="ra-btn ra-btn-sm"
            >
              <Download size={13} aria-hidden="true" />
              <span>Get APK</span>
            </a>
          </div>
        </div>
      </main>
    </div>
  );
}
