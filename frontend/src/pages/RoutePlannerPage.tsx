import { useState, useEffect } from 'react';
import { MapContainer, TileLayer, Polyline } from 'react-leaflet';
import { createPlan, toggleStopVisited, recalculateRoute, getExportUrl, updateStopNotes, type RoutePlan, type Stop } from '../api/plans';
import 'leaflet/dist/leaflet.css';
import L from 'leaflet';
import MapErrorBoundary from '../components/MapErrorBoundary';
import SafeMarker from '../components/SafeMarker';

delete (L.Icon.Default.prototype as any)._getIconUrl;
L.Icon.Default.mergeOptions({
  iconRetinaUrl: 'https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.7.1/images/marker-icon-2x.png',
  iconUrl: 'https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.7.1/images/marker-icon.png',
  shadowUrl: 'https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.7.1/images/marker-shadow.png',
});

export default function RoutePlannerPage() {
  const [addresses, setAddresses] = useState('');
  const [startPoint, setStartPoint] = useState('');
  const [plan, setPlan] = useState<RoutePlan | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [expandedStop, setExpandedStop] = useState<number | null>(null);
  const [editingNotes, setEditingNotes] = useState<{ [key: number]: string }>({});

  // Валидация структуры stop
  const isValidStop = (stop: any): stop is Stop => {
    return stop &&
      typeof stop === 'object' &&
      typeof stop.address === 'string' &&
      (stop.lat === undefined || stop.lat === null || typeof stop.lat === 'number') &&
      (stop.lng === undefined || stop.lng === null || typeof stop.lng === 'number') &&
      (stop.order === undefined || stop.order === null || typeof stop.order === 'number');
  };

  // Валидация структуры плана
  const isValidPlan = (plan: any): plan is RoutePlan => {
    return plan &&
      typeof plan === 'object' &&
      Array.isArray(plan.stops) &&
      plan.stops.every(isValidStop);
  };

  // Загрузка сохраненной сессии при монтировании компонента
  useEffect(() => {
    try {
      const savedAddresses = localStorage.getItem('routePlanner_addresses');
      const savedStartPoint = localStorage.getItem('routePlanner_startPoint');
      const savedPlan = localStorage.getItem('routePlanner_plan');

      if (savedAddresses) setAddresses(savedAddresses);
      if (savedStartPoint) setStartPoint(savedStartPoint);
      if (savedPlan) {
        try {
          const parsed = JSON.parse(savedPlan);
          // Проверяем, что план имеет правильную структуру
          if (isValidPlan(parsed)) {
            // Нормализуем данные: убираем NaN, null становится undefined
            const normalizedPlan = {
              ...parsed,
              stops: parsed.stops.map(stop => ({
                ...stop,
                lat: typeof stop.lat === 'number' && !isNaN(stop.lat) ? stop.lat : undefined,
                lng: typeof stop.lng === 'number' && !isNaN(stop.lng) ? stop.lng : undefined,
                order: typeof stop.order === 'number' && !isNaN(stop.order) ? stop.order : undefined,
              }))
            };
            setPlan(normalizedPlan);
          } else {
            console.warn('Invalid plan structure in localStorage, clearing');
            localStorage.removeItem('routePlanner_plan');
          }
        } catch (e) {
          console.error('Failed to parse saved plan:', e);
          localStorage.removeItem('routePlanner_plan');
        }
      }
    } catch (e) {
      console.error('Error loading session from localStorage:', e);
      // Очищаем localStorage если есть проблемы
      localStorage.removeItem('routePlanner_addresses');
      localStorage.removeItem('routePlanner_startPoint');
      localStorage.removeItem('routePlanner_plan');
    }
  }, []);

  // Сохранение сессии при изменении адресов, стартовой точки или плана
  useEffect(() => {
    try {
      if (addresses) localStorage.setItem('routePlanner_addresses', addresses);
      if (startPoint) localStorage.setItem('routePlanner_startPoint', startPoint);
      if (plan) {
        // Валидируем план перед сохранением
        if (plan.stops && Array.isArray(plan.stops)) {
          localStorage.setItem('routePlanner_plan', JSON.stringify(plan));
        }
      }
    } catch (e) {
      console.error('Error saving session to localStorage:', e);
    }
  }, [addresses, startPoint, plan]);

  const handleCreatePlan = async () => {
    if (!addresses.trim()) {
      setError('Введите адреса');
      return;
    }

    // Функция для удаления emoji и других проблемных символов
    const removeEmoji = (text: string) => {
      return text.replace(/[\u{1F300}-\u{1F9FF}]|[\u{2600}-\u{26FF}]|[\u{2700}-\u{27BF}]/gu, '');
    };

    // Поддержка запятых, точек с запятой и новых строк
    // Адреса нормализуются на бэкенде (AddressNormalizer автоматически добавит "ул." и "Пермь,")
    const addressList = addresses
      .split(/[\n,;]+/)
      .map(a => removeEmoji(a.trim()))
      .filter(a => a.length > 0);

    if (addressList.length < 2) {
      setError('Введите минимум 2 адреса');
      return;
    }

    setLoading(true);
    setError('');

    try {
      // Если указана стартовая точка, геокодируем её отдельно
      const requestData: any = { addresses: addressList };

      if (startPoint.trim()) {
        // Если стартовая точка - это координаты в формате "lat,lng"
        if (/^[0-9.+-]+\s*,\s*[0-9.+-]+$/.test(startPoint.trim())) {
          const [lat, lng] = startPoint.split(',').map(s => parseFloat(s.trim()));
          requestData.startLat = lat;
          requestData.startLng = lng;
        } else {
          // Иначе это адрес
          requestData.startAddress = startPoint.trim();
        }
      }

      const newPlan = await createPlan(requestData);
      setPlan(newPlan);
      setExpandedStop(null);
      setEditingNotes({});
    } catch (err: any) {
      setError(err.response?.data?.message || 'Ошибка создания маршрута');
    } finally {
      setLoading(false);
    }
  };

  const handleToggleVisited = async (stopId: number, visited: boolean) => {
    if (!plan?.id) return;
    try {
      const updatedPlan = await toggleStopVisited(plan.id, stopId, visited);
      setPlan(updatedPlan);
    } catch (err: any) {
      setError('Ошибка обновления статуса: ' + (err.response?.data?.message || err.message));
    }
  };

  const handleRecalculate = async () => {
    if (!plan?.id) return;

    // Используем стартовую точку плана или первую непосещённую остановку
    const firstUnvisited = plan.stops.find(s => !s.visited);
    if (!firstUnvisited?.lat || !firstUnvisited?.lng) {
      setError('Нет координат для пересчёта');
      return;
    }

    setLoading(true);
    try {
      const updatedPlan = await recalculateRoute(plan.id, firstUnvisited.lat, firstUnvisited.lng);
      setPlan(updatedPlan);
      setError('');
    } catch (err: any) {
      setError('Ошибка пересчёта: ' + (err.response?.data?.message || err.message));
    } finally {
      setLoading(false);
    }
  };

  const handleExport = async (nav: 'google' | 'yandex') => {
    if (!plan?.id) return;
    try {
      const url = await getExportUrl(plan.id, nav);
      window.open(url, '_blank');
    } catch (err: any) {
      setError('Ошибка экспорта: ' + (err.response?.data?.message || err.message));
    }
  };

  const handleSaveNotes = async (stopId: number, notes: string) => {
    if (!plan?.id) return;
    try {
      const updatedPlan = await updateStopNotes(plan.id, stopId, notes);
      setPlan(updatedPlan);
      setEditingNotes(prev => ({ ...prev, [stopId]: '' }));
    } catch (err: any) {
      setError('Ошибка сохранения заметок: ' + (err.response?.data?.message || err.message));
    }
  };

  const getMapCenter = (): [number, number] => {
    if (plan && plan.stops && plan.stops.length > 0) {
      const stop = plan.stops[0];
      if (stop.lat && stop.lng) {
        return [stop.lat, stop.lng];
      }
    }
    return [58.0105, 56.2502]; // Пермь по умолчанию
  };

  const getPolylinePoints = (): [number, number][] => {
    if (!plan || !plan.stops) return [];
    return plan.stops
      .filter(stop => !stop.visited && stop.lat && stop.lng)
      .map(stop => [stop.lat!, stop.lng!]);
  };

  const getVisitedCount = () => {
    if (!plan?.stops) return { visited: 0, total: 0 };
    const visited = plan.stops.filter(s => s.visited).length;
    return { visited, total: plan.stops.length };
  };

  const progress = getVisitedCount();

  return (
    <div style={{ height: '100vh', display: 'flex', flexDirection: 'column' }}>
      <h1 style={{ margin: '1rem 2rem', fontSize: '1.5rem' }}>Планирование маршрута</h1>

      <div style={{ display: 'grid', gridTemplateColumns: '35% 65%', gap: '1rem', flex: 1, padding: '0 1rem 1rem', overflow: 'hidden' }}>
        <div style={{ overflowY: 'auto', paddingRight: '1rem' }}>
          <div className="form-group">
            <label className="form-label">Стартовая точка (опционально):</label>
            <input
              className="form-input"
              type="text"
              value={startPoint}
              onChange={(e) => setStartPoint(e.target.value)}
              placeholder="Адрес или координаты (56.25,58.01)"
            />
          </div>

          <div className="form-group">
            <label className="form-label">Адреса (через запятую, точку с запятой или по строке):</label>
            <textarea
              className="form-textarea"
              value={addresses}
              onChange={(e) => setAddresses(e.target.value)}
              placeholder="дружбы 28, лебедева 47; техническая 8&#10;или по одному на строке:&#10;дружбы 28&#10;лебедева 47&#10;техническая 8&#10;&#10;(город Пермь и тип улицы добавятся автоматически)"
              rows={8}
            />
          </div>

          <div style={{ display: 'flex', gap: '0.5rem', marginBottom: '0.5rem' }}>
            <button
              className="button button-primary"
              onClick={handleCreatePlan}
              disabled={loading}
              style={{ flex: 1 }}
            >
              {loading ? 'Создание...' : 'Создать маршрут'}
            </button>
            <button
              className="button button-secondary"
              onClick={() => {
                localStorage.clear();
                setAddresses('');
                setStartPoint('');
                setPlan(null);
                setError('');
              }}
              style={{ fontSize: '0.85rem', padding: '0.5rem 1rem' }}
              title="Очистить все данные и кэш"
            >
              Очистить
            </button>
          </div>

          {plan && plan.stops && plan.stops.length > 0 && (
            <div style={{ display: 'flex', gap: '0.5rem', marginBottom: '0.5rem' }}>
              <button
                className="button button-secondary"
                onClick={handleRecalculate}
                disabled={loading}
                style={{ flex: 1 }}
              >
                Пересчитать
              </button>
              <button
                className="button button-primary"
                onClick={() => handleExport('yandex')}
                style={{ flex: 1, fontSize: '0.85rem', padding: '0.5rem' }}
              >
                Яндекс Карты
              </button>
              <button
                className="button button-primary"
                onClick={() => handleExport('google')}
                style={{ flex: 1, fontSize: '0.85rem', padding: '0.5rem' }}
              >
                Google Maps
              </button>
            </div>
          )}

          {error && (
            <div style={{ marginTop: '1rem', padding: '0.75rem', backgroundColor: '#fee', borderRadius: '4px', color: '#c00' }}>
              {error}
            </div>
          )}

          {plan?.warnings && plan.warnings.length > 0 && (
            <div style={{ marginTop: '1rem', padding: '0.75rem', backgroundColor: '#fff3cd', borderRadius: '4px', color: '#856404', border: '1px solid #ffc107' }}>
              <strong>⚠️ Предупреждения:</strong>
              <ul style={{ margin: '0.5rem 0 0 1rem', padding: 0 }}>
                {plan.warnings.map((warning, index) => (
                  <li key={index}>{warning}</li>
                ))}
              </ul>
            </div>
          )}

          {plan && (
            <div style={{ marginTop: '1.5rem' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.5rem' }}>
                <h3 style={{ margin: 0 }}>Оптимизированный маршрут</h3>
                {progress.total > 0 && (
                  <span style={{ fontSize: '0.9rem', color: '#666' }}>
                    {progress.visited} / {progress.total} посещено
                  </span>
                )}
              </div>

              {plan.stops && plan.stops.length > 0 ? (
                <ul style={{ listStyle: 'none', padding: 0 }}>
                  {plan.stops.map((stop: Stop, index: number) => (
                    <li
                      key={stop.id || index}
                      style={{
                        marginBottom: '0.5rem',
                        backgroundColor: stop.visited ? '#e8f5e9' : '#fff',
                        border: '1px solid #ddd',
                        borderRadius: '4px',
                        overflow: 'hidden',
                      }}
                    >
                      <div
                        style={{
                          padding: '0.75rem',
                          display: 'flex',
                          justifyContent: 'space-between',
                          alignItems: 'center',
                          cursor: 'pointer',
                        }}
                        onClick={() => setExpandedStop(expandedStop === stop.id ? null : stop.id || null)}
                      >
                        <div style={{ flex: 1 }}>
                          <div>
                            <strong>{index + 1}.</strong> {stop.address}
                            {stop.visited && <span style={{ marginLeft: '0.5rem', color: '#4caf50' }}>✓</span>}
                          </div>
                          {stop.lat && stop.lng && (
                            <span style={{ fontSize: '0.75rem', color: '#999' }}>
                              {stop.lat.toFixed(5)}, {stop.lng.toFixed(5)}
                            </span>
                          )}
                        </div>
                        <button
                          className={`button ${stop.visited ? 'button-secondary' : 'button-primary'}`}
                          onClick={(e) => {
                            e.stopPropagation();
                            handleToggleVisited(stop.id!, !stop.visited);
                          }}
                          style={{ fontSize: '0.8rem', padding: '0.4rem 0.8rem' }}
                        >
                          {stop.visited ? 'Не посещено' : 'Посещено'}
                        </button>
                      </div>

                      {expandedStop === stop.id && (
                        <div style={{ padding: '0.75rem', borderTop: '1px solid #ddd', backgroundColor: '#f9f9f9' }}>
                          <strong style={{ display: 'block', marginBottom: '0.5rem' }}>Заметки:</strong>
                          {stop.notes && (
                            <div style={{ marginBottom: '0.5rem', padding: '0.5rem', backgroundColor: '#fff', borderRadius: '4px', fontSize: '0.9rem' }}>
                              {stop.notes}
                            </div>
                          )}
                          <textarea
                            className="form-textarea"
                            value={editingNotes[stop.id!] !== undefined ? editingNotes[stop.id!] : (stop.notes || '')}
                            onChange={(e) => setEditingNotes(prev => ({ ...prev, [stop.id!]: e.target.value }))}
                            placeholder="Добавьте заметки: клиент, особенности адреса, подъезд..."
                            rows={3}
                            style={{ fontSize: '0.9rem' }}
                          />
                          <button
                            className="button button-primary"
                            onClick={() => handleSaveNotes(stop.id!, editingNotes[stop.id!] !== undefined ? editingNotes[stop.id!] : (stop.notes || ''))}
                            style={{ marginTop: '0.5rem', fontSize: '0.85rem' }}
                          >
                            Сохранить заметки
                          </button>
                        </div>
                      )}
                    </li>
                  ))}
                </ul>
              ) : (
                <p style={{ color: '#999', fontStyle: 'italic' }}>
                  Нет остановок для отображения. Возможно, все адреса не были распознаны.
                </p>
              )}
            </div>
          )}
        </div>

        <div style={{ height: '100%', borderRadius: '8px', overflow: 'hidden' }}>
          <MapErrorBoundary>
            <MapContainer
              center={getMapCenter()}
              zoom={13}
              style={{ height: '100%', width: '100%' }}
            >
              <TileLayer
                url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
                attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
              />

              {plan?.stops?.filter(s => !s.visited).map((stop: Stop, index: number) => (
                <SafeMarker
                  key={stop.id || index}
                  stop={stop}
                  index={index}
                  isStart={stop.order === 0}
                />
              ))}

              {getPolylinePoints().length > 1 && (
                <Polyline positions={getPolylinePoints()} color="blue" />
              )}
            </MapContainer>
          </MapErrorBoundary>
        </div>
      </div>
    </div>
  );
}
