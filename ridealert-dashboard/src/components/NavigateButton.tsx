interface NavigateButtonProps {
  latitude: number | null;
  longitude: number | null;
  label?: string;
}

export function NavigateButton({ latitude, longitude, label }: NavigateButtonProps) {
  if (latitude === null || longitude === null) {
    return null;
  }
  const href = `https://www.google.com/maps/dir/?api=1&destination=${latitude},${longitude}`;
  return (
    <a
      href={href}
      target="_blank"
      rel="noopener noreferrer"
      title="Navigate to Location"
      style={{
        display: 'inline-flex',
        alignItems: 'center',
        justifyContent: 'center',
        gap: '6px',
        background: 'rgba(255,255,255,0.1)',
        padding: label ? '6px 10px' : '6px',
        borderRadius: '6px',
        color: '#fff',
        textDecoration: 'none',
        fontSize: '0.85rem',
      }}
    >
      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
        <polygon points="3 11 22 2 13 21 11 13 3 11"></polygon>
      </svg>
      {label}
    </a>
  );
}
