import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Download, Eye, EyeOff, QrCode, ShieldAlert, Smartphone } from 'lucide-react';
import { useAuth } from '../../contexts/authContextStore';
import { useBackendWakeup } from '../../hooks/useBackendWakeup';
import { parseApiError } from '../../lib/apiClient';
import { ANDROID_APK_URL, ANDROID_APP_VERSION } from '../../lib/appDownload';
import { AppDownloadActions, AppDownloadQr, AppMetaSummary } from '../../components/AppDownloadQr';
import { Banner, Modal } from '../../components/ui';

export default function Login() {
  const [identifier, setIdentifier] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState('');
  const [isLoading, setIsLoading] = useState(false);
  const [appModalOpen, setAppModalOpen] = useState(false);
  const waking = useBackendWakeup();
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
            {waking && !error && (
              <Banner tone="amber">
                Waking up backend server (free tier cold start can take 30 to 60 seconds)...
              </Banner>
            )}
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
            <div style={{ display: 'inline-flex', gap: '6px' }}>
              <a
                href={ANDROID_APK_URL}
                download
                rel="noopener noreferrer"
                className="ra-btn ra-btn-sm"
              >
                <Download size={13} aria-hidden="true" />
                <span>Get APK</span>
              </a>
              <button
                type="button"
                className="ra-btn ra-btn-sm ra-btn-ghost"
                onClick={() => setAppModalOpen(true)}
                aria-label="Show QR code to download Android app"
              >
                <QrCode size={14} aria-hidden="true" />
                <span>QR</span>
              </button>
            </div>
          </div>
        </div>
      </main>

      <Modal open={appModalOpen} title="Get RideAlert for Android" onClose={() => setAppModalOpen(false)}>
        <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '16px', textAlign: 'center' }}>
          <AppDownloadQr size={176} />
          <div>
            <p style={{ margin: '0 0 4px 0', fontSize: '13.5px', color: 'var(--text-secondary)' }}>
              Scan this QR code with an Android phone or download the APK directly.
            </p>
            <AppMetaSummary />
          </div>
          <AppDownloadActions compact />
        </div>
      </Modal>
    </div>
  );
}
