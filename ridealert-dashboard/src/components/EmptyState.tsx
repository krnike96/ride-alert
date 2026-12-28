import type { ReactNode } from 'react';
import { Inbox } from 'lucide-react';

export function EmptyState({
  message,
  title,
  action,
}: {
  message: string;
  title?: string;
  action?: ReactNode;
}) {
  return (
    <div
      style={{
        display: 'flex',
        flexDirection: 'column',
        alignItems: 'center',
        justifyContent: 'center',
        gap: '8px',
        color: 'var(--text-muted)',
        textAlign: 'center',
        padding: '32px 16px',
      }}
    >
      <Inbox size={24} aria-hidden="true" style={{ opacity: 0.7 }} />
      {title && <div style={{ fontWeight: 600, color: 'var(--text-primary)' }}>{title}</div>}
      <div style={{ fontSize: '13px', maxWidth: '360px' }}>{message}</div>
      {action && <div style={{ marginTop: '8px' }}>{action}</div>}
    </div>
  );
}
