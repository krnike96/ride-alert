import { useEffect } from 'react';
import { MapContainer, TileLayer, Marker, Popup, useMap } from 'react-leaflet';
import 'leaflet/dist/leaflet.css';
import L from 'leaflet';
import { NavigateButton } from '../../components/NavigateButton';
import type { Incident } from '../../lib/types';

const createCustomIcon = (color: string) =>
  new L.Icon({
    iconUrl: `https://raw.githubusercontent.com/pointhi/leaflet-color-markers/master/img/marker-icon-2x-${color}.png`,
    shadowUrl: 'https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.7.1/images/marker-shadow.png',
    iconSize: [25, 41],
    iconAnchor: [12, 41],
    popupAnchor: [1, -34],
    shadowSize: [41, 41],
  });

const icons = {
  CRITICAL: createCustomIcon('red'),
  WARNING: createCustomIcon('orange'),
  NORMAL: createCustomIcon('blue'),
};

function MapUpdater({ events }: { events: Incident[] }) {
  const map = useMap();
  useEffect(() => {
    const coords = events
      .filter((e): e is Incident & { latitude: number; longitude: number } => e.latitude !== null && e.longitude !== null)
      .map((e) => [e.latitude, e.longitude] as [number, number]);

    if (coords.length === 1) {
      map.setView(coords[0], 13);
    } else if (coords.length > 1) {
      map.fitBounds(coords, { padding: [32, 32], maxZoom: 14 });
    }
  }, [events, map]);
  return null;
}

// Default center: India overview (configurable per tenant in future settings)
const DEFAULT_CENTER: [number, number] = [20.5937, 78.9629];

export default function IncidentMap({ events }: { events: Incident[] }) {
  const validEvents = events.filter(
    (e): e is Incident & { latitude: number; longitude: number } => e.latitude !== null && e.longitude !== null
  );

  return (
    <div style={{ height: '100%', width: '100%', borderRadius: '12px', overflow: 'hidden' }}>
      <MapContainer center={validEvents.length > 0 ? [validEvents[0].latitude, validEvents[0].longitude] : DEFAULT_CENTER} zoom={5} style={{ height: '100%', width: '100%' }}>
        <TileLayer
          attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
          url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
        />
        {validEvents.map((event) => (
          <Marker key={event.id} position={[event.latitude, event.longitude]} icon={icons[event.fatigueLevel]}>
            <Popup>
              <div style={{ padding: '4px' }}>
                <h4 style={{ margin: '0 0 8px 0' }}>{event.fatigueLevel} ALERT</h4>
                <p style={{ margin: '4px 0' }}><strong>Driver:</strong> {event.driverName} {event.employeeCode ? `(${event.employeeCode})` : ''}</p>
                <p style={{ margin: '4px 0' }}><strong>Time:</strong> {new Date(event.eventTimestamp).toLocaleTimeString()}</p>
                <p style={{ margin: '4px 0' }}><strong>Signal:</strong> {event.primarySignal} / {event.lightCondition}</p>
                <div style={{ marginTop: '10px' }}>
                  <NavigateButton latitude={event.latitude} longitude={event.longitude} label="Navigate" />
                </div>
              </div>
            </Popup>
          </Marker>
        ))}
        <MapUpdater events={validEvents} />
      </MapContainer>
    </div>
  );
}
