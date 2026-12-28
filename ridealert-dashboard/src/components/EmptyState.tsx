export function EmptyState({ message }: { message: string }) {
  return (
    <div style={{ color: 'var(--text-muted)', textAlign: 'center', padding: '2rem 1rem' }}>
      {message}
    </div>
  );
}
