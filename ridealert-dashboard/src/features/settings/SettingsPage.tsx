import { useState } from 'react';
import { Moon, ShieldCheck, Sun, Trash2 } from 'lucide-react';
import { toast } from 'sonner';
import { useAuth } from '../../contexts/authContextStore';
import { runRetention } from '../../services/fleetApi';
import { getBrowserZoneId } from '../../lib/dateUtils';
import { parseApiError } from '../../lib/apiClient';
import { Banner, ConfirmDialog, PageHeader, StatusBadge } from '../../components/ui';

type ThemeMode = 'light' | 'dark';

export default function SettingsPage({
  theme,
  onToggleTheme,
}: {
  theme: ThemeMode;
  onToggleTheme: () => void;
}) {
  const { session } = useAuth();
  const zoneId = getBrowserZoneId();
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [running, setRunning] = useState(false);
  const [retentionResult, setRetentionResult] = useState<{
    retentionDays: number;
    cutoff: string;
    deletedEvents: number;
  } | null>(null);
  const [retentionError, setRetentionError] = useState<string | null>(null);

  const isAdmin = session?.role === 'ADMIN';

  const handleRunRetention = async () => {
    setRunning(true);
    setRetentionError(null);
    setRetentionResult(null);
    try {
      const result = await runRetention();
      setRetentionResult(result);
      toast.success(`Deleted ${result.deletedEvents} expired event${result.deletedEvents === 1 ? '' : 's'}.`);
    } catch (err) {
      const msg = parseApiError(err).message;
      setRetentionError(msg);
      toast.error(msg);
    } finally {
      setRunning(false);
      setConfirmOpen(false);
    }
  };

  return (
    <>
      <PageHeader
        title="Settings"
        subtitle="Display preferences, active session details, and supported fleet maintenance actions."
      />

      <div style={{ display: 'flex', flexDirection: 'column', gap: '16px', maxWidth: '760px' }}>
        <section className="ra-card">
          <div className="ra-card-header">
            <div>
              <h2 className="ra-card-title">Display and theme</h2>
              <div className="ra-card-subtitle">
                Stored locally in this browser. Light mode is the default for daytime fleet rooms.
              </div>
            </div>
          </div>
          <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
            <button
              type="button"
              className={`ra-btn${theme === 'light' ? ' ra-btn-primary' : ''}`}
              aria-pressed={theme === 'light'}
              onClick={() => {
                if (theme !== 'light') onToggleTheme();
              }}
            >
              <Sun size={15} aria-hidden="true" />
              <span>Light</span>
            </button>
            <button
              type="button"
              className={`ra-btn${theme === 'dark' ? ' ra-btn-primary' : ''}`}
              aria-pressed={theme === 'dark'}
              onClick={() => {
                if (theme !== 'dark') onToggleTheme();
              }}
            >
              <Moon size={15} aria-hidden="true" />
              <span>Dark</span>
            </button>
          </div>
        </section>

        <section className="ra-card">
          <div className="ra-card-header">
            <div>
              <h2 className="ra-card-title">Workspace and account</h2>
              <div className="ra-card-subtitle">
                Read-only values from your active access token. Profile editing and notification preferences are not exposed by the backend API.
              </div>
            </div>
            <ShieldCheck size={16} aria-hidden="true" style={{ color: 'var(--text-muted)' }} />
          </div>
          <dl className="ra-detail-grid" style={{ margin: 0 }}>
            <div>
              <dt>Handle</dt>
              <dd className="mono">{session?.handle || 'Unavailable'}</dd>
            </div>
            <div>
              <dt>Role</dt>
              <dd>
                <StatusBadge tone={isAdmin ? 'amber' : 'neutral'}>
                  {session?.role ?? 'UNKNOWN'}
                </StatusBadge>
              </dd>
            </div>
            <div>
              <dt>Company ID</dt>
              <dd className="mono" style={{ wordBreak: 'break-all' }}>
                {session?.companyId ?? 'Unavailable'}
              </dd>
            </div>
            <div>
              <dt>Browser timezone</dt>
              <dd className="mono">{zoneId}</dd>
            </div>
          </dl>
        </section>

        <section className="ra-card">
          <div className="ra-card-header">
            <div>
              <h2 className="ra-card-title">Data retention cleanup</h2>
              <div className="ra-card-subtitle">
                Permanently deletes expired fatigue events older than the server-configured retention window.
              </div>
            </div>
          </div>

          {retentionResult && (
            <div style={{ marginBottom: '12px' }}>
              <Banner tone="healthy">
                Retention run completed: deleted {retentionResult.deletedEvents} event
                {retentionResult.deletedEvents === 1 ? '' : 's'} older than{' '}
                {retentionResult.retentionDays} days (cutoff {new Date(retentionResult.cutoff).toLocaleString()}).
              </Banner>
            </div>
          )}

          {retentionError && (
            <div style={{ marginBottom: '12px' }}>
              <Banner tone="critical">{retentionError}</Banner>
            </div>
          )}

          {isAdmin ? (
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '12px', flexWrap: 'wrap' }}>
              <span style={{ fontSize: '13px', color: 'var(--text-secondary)' }}>
                This action executes immediately on the backend and cannot be undone.
              </span>
              <button
                type="button"
                className="ra-btn ra-btn-danger"
                onClick={() => setConfirmOpen(true)}
                disabled={running}
              >
                <Trash2 size={15} aria-hidden="true" />
                <span>Run retention cleanup</span>
              </button>
            </div>
          ) : (
            <Banner tone="neutral">
              Data retention cleanup requires an Admin account.
            </Banner>
          )}
        </section>
      </div>

      <ConfirmDialog
        open={confirmOpen}
        title="Run data retention cleanup?"
        description="This permanently removes fatigue events older than the configured retention period for your fleet. Proceed only if you intend to run cleanup now."
        confirmLabel="Run cleanup"
        danger
        loading={running}
        onConfirm={() => void handleRunRetention()}
        onCancel={() => setConfirmOpen(false)}
      />
    </>
  );
}
