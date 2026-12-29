import { useEffect, useMemo, useRef, useState } from 'react';
import { MapContainer, Marker, Popup, TileLayer, useMap } from 'react-leaflet';
import 'leaflet/dist/leaflet.css';
import L from 'leaflet';
import { NavigateButton } from '../../components/NavigateButton';
import { isValidCoordinatePair } from '../../lib/dateUtils';
import type { FatigueLevel, Incident } from '../../lib/types';

function createBrandMarkerIcon(level: FatigueLevel, selected: boolean): L.DivIcon {
  const color = level === 'CRITICAL' ? '#E11D48' : level === 'WARNING' ? '#F59E0B' : '#2563EB';
  const ring = level === 'CRITICAL' ? 'rgba(225, 29, 72, 0.25)' : level === 'WARNING' ? 'rgba(245, 158, 11, 0.28)' : 'rgba(37, 99, 235, 0.22)';
  const size = selected ? 28 : 20;
  const shadow = selected
    ? `0 0 0 5px ${ring}, 0 4px 12px rgba(15,23,42,0.28)`
    : `0 0 0 3px ${ring}, 0 2px 6px rgba(15,23,42,0.22)`;

  return L.divIcon({
    className: 'ra-map-marker',
    html: `<div style="width:${size}px;height:${size}px;border-radius:50%;background:${color};border:2.5px solid #FFFFFF;box-shadow:${shadow};"></div>`,
    iconSize: [size, size],
    iconAnchor: [size / 2, size / 2],
    popupAnchor: [0, -(size / 2)],
  });
}

function MapViewportSync({
  events,
  selectedEventId,
}: {
  events: Array<Incident & { latitude: number; longitude: number }>;
  selectedEventId?: string | null;
}) {
  const map = useMap();
  const lastSignatureRef = useRef<string>('');

  useEffect(() => {
    if (selectedEventId) {
      const target = events.find((e) => e.id === selectedEventId);
      if (target) {
        map.setView([target.latitude, target.longitude], Math.max(map.getZoom(), 13), { animate: true });
        return;
      }
    }
    const signature = events.map((e) => e.id).sort().join('|');
    if (!signature || signature === lastSignatureRef.current) {
      return;
    }
    lastSignatureRef.current = signature;
    if (events.length === 1) {
      map.setView([events[0].latitude, events[0].longitude], 13);
    } else if (events.length > 1) {
      const coords = events.map((e) => [e.latitude, e.longitude] as [number, number]);
      map.fitBounds(coords, { padding: [36, 36], maxZoom: 14 });
    }
  }, [events, selectedEventId, map]);

  return null;
}

const DEFAULT_CENTER: [number, number] = [20.5937, 78.9629];

function useIsDarkTheme(): boolean {
  const [isDark, setIsDark] = useState(
    () => typeof document !== 'undefined' && document.documentElement.getAttribute('data-theme') === 'dark'
  );

  useEffect(() => {
    const root = document.documentElement;
    const observer = new MutationObserver(() => {
      setIsDark(root.getAttribute('data-theme') === 'dark');
    });
    observer.observe(root, { attributes: true, attributeFilter: ['data-theme'] });
    return () => observer.disconnect();
  }, []);

  return isDark;
}

export default function IncidentMap({
  events,
  selectedEventId,
  onSelectEvent,
}: {
  events: Incident[];
  selectedEventId?: string | null;
  onSelectEvent?: (eventId: string) => void;
}) {
  const isDark = useIsDarkTheme();
  const validEvents = useMemo(
    () =>
      events.filter(
        (e): e is Incident & { latitude: number; longitude: number } =>
          isValidCoordinatePair(e.latitude, e.longitude)
      ),
    [events]
  );

  const tileUrl = isDark
    ? 'https://{s}.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}{r}.png'
    : 'https://{s}.basemaps.cartocdn.com/light_all/{z}/{x}/{y}{r}.png';

  return (
    <div style={{ position: 'relative', height: '100%', width: '100%', borderRadius: 'var(--radius-card)', overflow: 'hidden', border: '1px solid var(--border-default)' }}>
      <MapContainer
        center={validEvents.length > 0 ? [validEvents[0].latitude, validEvents[0].longitude] : DEFAULT_CENTER}
        zoom={5}
        style={{ height: '100%', width: '100%' }}
      >
        <TileLayer
          key={isDark ? 'dark-tiles' : 'light-tiles'}
          attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors &copy; <a href="https://carto.com/attributions">CARTO</a>'
          url={tileUrl}
        />
        {validEvents.map((event) => (
          <Marker
            key={event.id}
            position={[event.latitude, event.longitude]}
            icon={createBrandMarkerIcon(event.fatigueLevel, event.id === selectedEventId)}
            eventHandlers={{
              click: () => onSelectEvent?.(event.id),
            }}
          >
            <Popup>
              <div className="ra-map-popup">
                <div style={{ fontWeight: 700, fontSize: '12px', letterSpacing: '0.03em', marginBottom: '6px', color: event.fatigueLevel === 'CRITICAL' ? '#BE123C' : '#B45309' }}>
                  {event.fatigueLevel} EVENT
                </div>
                <div style={{ fontSize: '13.5px', fontWeight: 600, marginBottom: '4px' }}>
                  {event.driverName} {event.employeeCode ? `(${event.employeeCode})` : ''}
                </div>
                <div style={{ fontSize: '12px', color: '#475569', marginBottom: '2px' }}>
                  {new Date(event.eventTimestamp).toLocaleString()}
                </div>
                <div style={{ fontSize: '12px', color: '#475569', marginBottom: '10px' }}>
                  Signal: {event.primarySignal} | Light: {event.lightCondition}
                </div>
                <NavigateButton latitude={event.latitude} longitude={event.longitude} label="Directions" />
              </div>
            </Popup>
          </Marker>
        ))}
        <MapViewportSync events={validEvents} selectedEventId={selectedEventId} />
      </MapContainer>

      <div
        aria-label="Map marker legend"
        style={{
          position: 'absolute',
          bottom: '12px',
          left: '12px',
          zIndex: 500,
          background: 'var(--bg-surface-overlay)',
          border: '1px solid var(--border-default)',
          borderRadius: 'var(--radius-control)',
          padding: '6px 11px',
          display: 'flex',
          alignItems: 'center',
          gap: '12px',
          fontSize: '12px',
          color: 'var(--text-primary)',
          boxShadow: 'var(--shadow-floating)',
        }}
      >
        <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
          <span style={{ width: '9px', height: '9px', borderRadius: '50%', background: '#E11D48' }} />
          Critical
        </span>
        <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
          <span style={{ width: '9px', height: '9px', borderRadius: '50%', background: '#F59E0B' }} />
          Warning
        </span>
        <span className="mono" style={{ color: 'var(--text-muted)' }}>
          {validEvents.length} mapped
        </span>
      </div>
    </div>
  );
}
