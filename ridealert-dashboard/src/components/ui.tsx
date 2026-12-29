import type { ReactNode } from 'react';
import * as Dialog from '@radix-ui/react-dialog';
import { cva, type VariantProps } from 'class-variance-authority';
import {
  AlertOctagon,
  AlertTriangle,
  CheckCircle2,
  Clock,
  Info,
  WifiOff,
  X,
} from 'lucide-react';
import { cn } from '../lib/utils';
import type { FatigueLevel, AlertSeverity } from '../lib/types';

export type BadgeTone = 'amber' | 'critical' | 'healthy' | 'neutral' | 'info';

const badgeVariants = cva('ra-badge', {
  variants: {
    tone: {
      amber: 'ra-badge-amber',
      critical: 'ra-badge-critical',
      healthy: 'ra-badge-healthy',
      neutral: 'ra-badge-neutral',
      info: 'ra-badge-info',
    },
  },
  defaultVariants: {
    tone: 'neutral',
  },
});

export function StatusBadge({
  tone,
  icon,
  className,
  children,
}: VariantProps<typeof badgeVariants> & {
  icon?: ReactNode;
  className?: string;
  children: ReactNode;
}) {
  return (
    <span className={cn(badgeVariants({ tone }), className)}>
      {icon}
      <span>{children}</span>
    </span>
  );
}

export function SeverityBadge({ level }: { level: FatigueLevel | AlertSeverity }) {
  if (level === 'CRITICAL') {
    return (
      <StatusBadge tone="critical" icon={<AlertOctagon size={12.5} aria-hidden="true" />}>
        Critical
      </StatusBadge>
    );
  }
  if (level === 'WARNING') {
    return (
      <StatusBadge tone="amber" icon={<AlertTriangle size={12.5} aria-hidden="true" />}>
        Warning
      </StatusBadge>
    );
  }
  return (
    <StatusBadge tone="healthy" icon={<CheckCircle2 size={12.5} aria-hidden="true" />}>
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
      <StatusBadge tone="amber" icon={<Clock size={12.5} aria-hidden="true" />}>
        {status === 'CONNECTING' ? 'Connecting' : 'Reconnecting'}
      </StatusBadge>
    );
  }
  return (
    <StatusBadge tone="neutral" icon={<WifiOff size={12.5} aria-hidden="true" />}>
      Offline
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
        {subtitle && <p className="ra-page-subtitle m-0">{subtitle}</p>}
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
  const toneClass = tone === 'default' ? '' : `tone-${tone}`;
  return (
    <div className={cn('ra-card ra-kpi-card', toneClass)}>
      <div className="ra-kpi-label">
        <span>{label}</span>
        {icon && <span className="ra-kpi-icon-box">{icon}</span>}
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
  return (
    <Dialog.Root
      open={open}
      onOpenChange={(nextOpen) => {
        if (!nextOpen) onClose();
      }}
    >
      <Dialog.Portal>
        <Dialog.Overlay className="ra-overlay" />
        <Dialog.Content className="ra-modal" aria-describedby={undefined}>
          <div className="ra-card-header">
            <Dialog.Title style={{ fontSize: '17px', fontWeight: 600 }}>{title}</Dialog.Title>
            <Dialog.Close asChild>
              <button type="button" className="ra-btn ra-btn-ghost ra-btn-icon" aria-label="Close dialog">
                <X size={17} />
              </button>
            </Dialog.Close>
          </div>
          {children}
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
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
  return (
    <Dialog.Root
      open={open}
      onOpenChange={(nextOpen) => {
        if (!nextOpen) onClose();
      }}
    >
      <Dialog.Portal>
        <Dialog.Overlay className="ra-drawer-overlay" />
        <Dialog.Content className="ra-drawer" aria-describedby={undefined}>
          <div className="ra-drawer-header">
            <Dialog.Title style={{ fontSize: '16px', fontWeight: 600 }}>{title}</Dialog.Title>
            <Dialog.Close asChild>
              <button type="button" className="ra-btn ra-btn-ghost ra-btn-icon" aria-label="Close panel">
                <X size={17} />
              </button>
            </Dialog.Close>
          </div>
          <div className="ra-drawer-body">{children}</div>
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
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
      <p style={{ margin: '0 0 20px 0', color: 'var(--text-secondary)', fontSize: '13.5px' }}>
        {description}
      </p>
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
