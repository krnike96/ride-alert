import { Navigation } from 'lucide-react';
import { isValidCoordinatePair } from '../lib/dateUtils';

interface NavigateButtonProps {
  latitude: number | null;
  longitude: number | null;
  label?: string;
}

export function NavigateButton({ latitude, longitude, label }: NavigateButtonProps) {
  if (!isValidCoordinatePair(latitude, longitude)) {
    return null;
  }
  const href = `https://www.google.com/maps/dir/?api=1&destination=${latitude},${longitude}`;
  return (
    <a
      href={href}
      target="_blank"
      rel="noopener noreferrer"
      title="Open directions in Google Maps"
      aria-label={label ? `${label} (opens Google Maps)` : 'Open directions in Google Maps'}
      className={`ra-btn ra-btn-sm ${label ? '' : 'ra-btn-icon'}`}
    >
      <Navigation size={14} aria-hidden="true" />
      {label && <span>{label}</span>}
    </a>
  );
}
