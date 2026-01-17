import { useMemo } from 'react';
import { Marker, Popup } from 'react-leaflet';
import L from 'leaflet';
import type { Stop } from '../api/plans';

// Создаём иконки один раз при загрузке модуля
const createIcon = (color: 'blue' | 'green' | 'red' | 'orange') => {
  const colorMap = {
    blue: 'blue',
    green: 'green',
    red: 'red',
    orange: 'orange'
  };

  try {
    return new L.Icon({
      iconUrl: `https://raw.githubusercontent.com/pointhi/leaflet-color-markers/master/img/marker-icon-2x-${colorMap[color]}.png`,
      shadowUrl: 'https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.7.1/images/marker-shadow.png',
      iconSize: [25, 41],
      iconAnchor: [12, 41],
      popupAnchor: [1, -34],
      shadowSize: [41, 41]
    });
  } catch (e) {
    console.error('Failed to create icon:', e);
    return undefined;
  }
};

// Предсоздаём иконки
const icons = {
  start: createIcon('green'),
  normal: createIcon('blue'),
  visited: createIcon('orange'),
};

// Дефолтная иконка Leaflet как fallback
const getDefaultIcon = () => {
  try {
    return new L.Icon.Default();
  } catch {
    return undefined;
  }
};

interface SafeMarkerProps {
  stop: Stop;
  index: number;
  isStart?: boolean;
}

export function SafeMarker({ stop, index, isStart }: SafeMarkerProps) {
  // Валидация данных
  if (!stop || typeof stop.lat !== 'number' || typeof stop.lng !== 'number') {
    console.warn('SafeMarker: Invalid stop data', stop);
    return null;
  }

  // Проверяем, что координаты в допустимом диапазоне
  if (stop.lat < -90 || stop.lat > 90 || stop.lng < -180 || stop.lng > 180) {
    console.warn('SafeMarker: Coordinates out of range', stop.lat, stop.lng);
    return null;
  }

  // Выбираем иконку безопасно
  const icon = useMemo(() => {
    if (isStart && icons.start) {
      return icons.start;
    }
    if (stop.visited && icons.visited) {
      return icons.visited;
    }
    if (icons.normal) {
      return icons.normal;
    }
    // Fallback на дефолтную иконку
    return getDefaultIcon();
  }, [isStart, stop.visited]);

  // Определяем номер для отображения
  const displayOrder = stop.order !== undefined && stop.order !== null
    ? stop.order + 1
    : index + 1;

  try {
    return (
      <Marker
        position={[stop.lat, stop.lng]}
        icon={icon}
      >
        <Popup>
          <div>
            <strong>
              {isStart && '[СТАРТ] '}
              {displayOrder}.
            </strong> {stop.address || 'Без адреса'}
            {stop.notes && (
              <div style={{ marginTop: '0.5rem', fontSize: '0.85rem', color: '#666' }}>
                Заметка: {stop.notes}
              </div>
            )}
          </div>
        </Popup>
      </Marker>
    );
  } catch (e) {
    console.error('SafeMarker: Error rendering marker', e);
    return null;
  }
}

export default SafeMarker;
