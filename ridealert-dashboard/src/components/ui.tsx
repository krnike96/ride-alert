import { useEffect, useRef, type ReactNode } from 'react';
import {
  AlertOctagon,
  AlertTriangle,
  CheckCircle2,
  Clock,
  Info,
  WifiOff,
  X,
} from 'lucide-react';
import type { FatigueLevel, AlertSeverity } from '../lib/types';

export type BadgeTone = 'amber' | 'critical' | 'healthy' | 'neutral';

export function StatusBadge({
  tone,
  icon,
  children,
}: {
  tone: BadgeTone;
  icon?: ReactNode;
  children: ReactNode;
}) {
  return (
    <span className={`ra-badge ra-badge-${tone}`}>
      {icon}
      <span>{children}</span>
    </span>
  );
}

export function SeverityBadge({ level }: { level: FatigueLevel | AlertSeverity }) {
  if (level === 'CRITICAL') {
    return (
      <StatusBadge tone="critical" icon={<AlertOctagon size={13} aria-hidden="true" />}>
        Critical
      </StatusBadge>
    );
  }
  if (level === 'WARNING') {
    return (
      <StatusBadge tone="amber" icon={<AlertTriangle size={13} aria-hidden="true" />}>
        Warning
      </StatusBadge>
    );
  }
  return (
    <StatusBadge tone="healthy" icon={<CheckCircle2 size={13} aria-hidden="true" />}>
      Normal
    </StatusBadge>
  );
}

export function LiveIndicator({
  status,
}: {
  status: 'CONNECTED' | 'CONNECTING' | 'RECONNECTING' | 'DISCONNECTED';
}) {
  if (status === 'CONNECTED') {
    return (
      <StatusBadge tone="healthy" icon={<span className="ra-dot" aria-hidden="true" />}>
        Live
      </StatusBadge>
    );
  }
  if (status === 'CONNECTING' || status === 'RECONNECTING') {
    return (
      <StatusBadge tone="amber" icon={<Clock size={13} aria-hidden="true" />}>
        {status === 'CONNECTING' ? 'Connecting' : 'Reconnecting'}
      </StatusBadge>
    );
  }
  return (
    <StatusBadge tone="neutral" icon={<WifiOff size={13} aria-hidden="true" />}>
      Connection lost
    </StatusBadge>
  );
}

export function FreshnessLabel({ lastUpdated }: { lastUpdated: Date | null }) {
  if (!lastUpdated) {
    return <span style={{ fontSize: '12px', color: 'var(--text-muted)' }}>Not loaded yet</span>;
  }
  const timeText = lastUpdated.toLocaleTimeString([], {
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  });
  return (
    <span className="mono" style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
      Updated {timeText}
    </span>
  );
}

export function PageHeader({
  title,
  subtitle,
  actions,
}: {
  title: string;
  subtitle?: string;
  actions?: ReactNode;
}) {
  return (
    <header className="ra-page-header">
      <div className="ra-page-header-text">
        <h1>{title}</h1>
        {subtitle && <p className="ra-page-subtitle" style={{ margin: 0 }}>{subtitle}</p>}
      </div>
      {actions && <div className="ra-page-actions">{actions}</div>}
    </header>
  );
}

export function MetricCard({
  label,
  value,
  meta,
  tone = 'default',
  icon,
}: {
  label: string;
  value: string | number;
  meta?: string;
  tone?: 'default' | 'amber' | 'critical';
  icon?: ReactNode;
}) {
  const toneClass = tone === 'default' ? '' : ` tone-${tone}`;
  return (
    <div className={`ra-card ra-kpi-card${toneClass}`}>
      <div className="ra-kpi-label">
        <span>{label}</span>
        {icon}
      </div>
      <div className="ra-kpi-value">{value}</div>
      {meta && <div className="ra-kpi-meta">{meta}</div>}
    </div>
  );
}

export function Banner({
  tone,
  children,
  action,
}: {
  tone: BadgeTone;
  children: ReactNode;
  action?: ReactNode;
}) {
  const icon =
    tone === 'critical' ? (
      <AlertOctagon size={16} aria-hidden="true" />
    ) : tone === 'amber' ? (
      <AlertTriangle size={16} aria-hidden="true" />
    ) : tone === 'healthy' ? (
      <CheckCircle2 size={16} aria-hidden="true" />
    ) : (
      <Info size={16} aria-hidden="true" />
    );

  return (
    <div className={`ra-banner ra-banner-${tone}`} role={tone === 'critical' ? 'alert' : 'status'}>
      <div className="ra-banner-content">
        {icon}
        <span>{children}</span>
      </div>
      {action}
    </div>
  );
}

export function Skeleton({ height = 20, width = '100%' }: { height?: number; width?: string | number }) {
  return <div className="ra-skeleton" style={{ height, width }} aria-hidden="true" />;
}

function useDialogBehavior(open: boolean, onClose: () => void) {
  const onCloseRef = useRef(onClose);
  useEffect(() => {
    onCloseRef.current = onClose;
  }, [onClose]);

  useEffect(() => {
    if (!open) return;
    const prevActive = document.activeElement as HTMLElement | null;
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.preventDefault();
        onCloseRef.current();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => {
      window.removeEventListener('keydown', handleKeyDown);
      document.body.style.overflow = prevOverflow;
      prevActive?.focus?.();
    };
  }, [open]);
}

export function Modal({
  open,
  title,
  onClose,
  children,
}: {
  open: boolean;
  title: string;
  onClose: () => void;
  children: ReactNode;
}) {
  useDialogBehavior(open, onClose);
  if (!open) return null;
  return (
    <div
      className="ra-overlay"
      role="dialog"
      aria-modal="true"
      aria-label={title}
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div className="ra-modal">
        <div className="ra-card-header">
          <h2 style={{ fontSize: '18px' }}>{title}</h2>
          <button type="button" className="ra-btn ra-btn-ghost ra-btn-icon" onClick={onClose} aria-label="Close dialog">
            <X size={18} />
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}

export function Drawer({
  open,
  title,
  onClose,
  children,
}: {
  open: boolean;
  title: string;
  onClose: () => void;
  children: ReactNode;
}) {
  useDialogBehavior(open, onClose);
  if (!open) return null;
  return (
    <div
      className="ra-drawer-overlay"
      role="dialog"
      aria-modal="true"
      aria-label={title}
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div className="ra-drawer">
        <div className="ra-drawer-header">
          <h2 style={{ fontSize: '17px' }}>{title}</h2>
          <button type="button" className="ra-btn ra-btn-ghost ra-btn-icon" onClick={onClose} aria-label="Close panel">
            <X size={18} />
          </button>
        </div>
        <div className="ra-drawer-body">{children}</div>
      </div>
    </div>
  );
}

export function ConfirmDialog({
  open,
  title,
  description,
  confirmLabel,
  danger = false,
  loading = false,
  onConfirm,
  onCancel,
}: {
  open: boolean;
  title: string;
  description: string;
  confirmLabel: string;
  danger?: boolean;
  loading?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}) {
  return (
    <Modal open={open} title={title} onClose={onCancel}>
      <p style={{ margin: '0 0 20px 0', color: 'var(--text-secondary)' }}>{description}</p>
      <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px' }}>
        <button type="button" className="ra-btn" onClick={onCancel} disabled={loading}>
          Cancel
        </button>
        <button
          type="button"
          className={`ra-btn ${danger ? 'ra-btn-danger' : 'ra-btn-primary'}`}
          onClick={onConfirm}
          disabled={loading}
        >
          {loading ? 'Working...' : confirmLabel}
        </button>
      </div>
    </Modal>
  );
}

export function Pagination({
  page,
  totalPages,
  totalElements,
  onPageChange,
}: {
  page: number;
  totalPages: number;
  totalElements?: number;
  onPageChange: (nextPage: number) => void;
}) {
  const safeTotal = Math.max(1, totalPages);
  return (
    <div className="ra-pagination">
      <span className="mono">
        Page {page + 1} of {safeTotal}
        {typeof totalElements === 'number' ? ` (${totalElements} total)` : ''}
      </span>
      <div style={{ display: 'flex', gap: '8px' }}>
        <button
          type="button"
          className="ra-btn ra-btn-sm"
          disabled={page <= 0}
          onClick={() => onPageChange(page - 1)}
        >
          Previous
        </button>
        <button
          type="button"
          className="ra-btn ra-btn-sm"
          disabled={page + 1 >= safeTotal}
          onClick={() => onPageChange(page + 1)}
        >
          Next
        </button>
      </div>
    </div>
  );
}
