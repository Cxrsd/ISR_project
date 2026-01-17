import { useState, useEffect } from 'react';
import { MapContainer, TileLayer, Marker, Popup, Polyline } from 'react-leaflet';
import L from 'leaflet';
import {
  getAssignedOrders,
  getInProgressOrders,
  startOrder,
  completeOrder,
  createRouteFromOrders,
  type Order,
  type PlanDto,
  formatOrderStatus,
  getStatusColor,
} from '../api/orders';

const EXECUTOR_ID = 1; // В реальном приложении - из auth

// Иконки для карты
const blueIcon = new L.Icon({
  iconUrl: 'https://raw.githubusercontent.com/pointhi/leaflet-color-markers/master/img/marker-icon-2x-blue.png',
  shadowUrl: 'https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.7.1/images/marker-shadow.png',
  iconSize: [25, 41],
  iconAnchor: [12, 41],
  popupAnchor: [1, -34],
  shadowSize: [41, 41],
});

const greenIcon = new L.Icon({
  iconUrl: 'https://raw.githubusercontent.com/pointhi/leaflet-color-markers/master/img/marker-icon-2x-green.png',
  shadowUrl: 'https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.7.1/images/marker-shadow.png',
  iconSize: [25, 41],
  iconAnchor: [12, 41],
  popupAnchor: [1, -34],
  shadowSize: [41, 41],
});

export default function ExecutorPage() {
  const [assignedOrders, setAssignedOrders] = useState<Order[]>([]);
  const [inProgressOrders, setInProgressOrders] = useState<Order[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [actionLoading, setActionLoading] = useState<number | null>(null);
  const [lastUpdate, setLastUpdate] = useState<Date>(new Date());

  // Модалка завершения
  const [completingOrderId, setCompletingOrderId] = useState<number | null>(null);
  const [executorNote, setExecutorNote] = useState('');

  // Режим создания маршрута
  const [routeMode, setRouteMode] = useState(false);
  const [selectedOrderIds, setSelectedOrderIds] = useState<Set<number>>(new Set());
  const [creatingRoute, setCreatingRoute] = useState(false);
  const [createdRoute, setCreatedRoute] = useState<PlanDto | null>(null);

  useEffect(() => {
    loadData();
    // Автообновление каждые 5 секунд
    const interval = setInterval(loadData, 5000);
    return () => clearInterval(interval);
  }, []);

  const loadData = async () => {
    try {
      const [assigned, inProgress] = await Promise.all([
        getAssignedOrders(EXECUTOR_ID),
        getInProgressOrders(EXECUTOR_ID),
      ]);
      setAssignedOrders(assigned);
      setInProgressOrders(inProgress);
      setLastUpdate(new Date());
      setError('');
    } catch (err: any) {
      setError('Ошибка загрузки данных');
    } finally {
      setLoading(false);
    }
  };

  const handleStart = async (orderId: number) => {
    setActionLoading(orderId);
    setError('');
    try {
      await startOrder(orderId, EXECUTOR_ID);
      await loadData();
    } catch (err: any) {
      setError(err.response?.data?.message || 'Ошибка взятия в работу');
    } finally {
      setActionLoading(null);
    }
  };

  const handleComplete = async () => {
    if (!completingOrderId) return;

    setActionLoading(completingOrderId);
    setError('');
    try {
      await completeOrder(completingOrderId, EXECUTOR_ID, executorNote.trim() || undefined);
      setCompletingOrderId(null);
      setExecutorNote('');
      await loadData();
    } catch (err: any) {
      setError(err.response?.data?.message || 'Ошибка завершения');
    } finally {
      setActionLoading(null);
    }
  };

  const toggleOrderSelection = (orderId: number) => {
    const newSet = new Set(selectedOrderIds);
    if (newSet.has(orderId)) {
      newSet.delete(orderId);
    } else {
      newSet.add(orderId);
    }
    setSelectedOrderIds(newSet);
  };

  const handleCreateRoute = async () => {
    if (selectedOrderIds.size === 0) {
      setError('Выберите хотя бы одну заявку');
      return;
    }

    setCreatingRoute(true);
    setError('');
    try {
      const plan = await createRouteFromOrders({
        orderIds: Array.from(selectedOrderIds),
        executorId: EXECUTOR_ID,
      });
      setCreatedRoute(plan);
      setSelectedOrderIds(new Set());
      setRouteMode(false);
      await loadData();
    } catch (err: any) {
      setError(err.response?.data?.message || 'Ошибка создания маршрута');
    } finally {
      setCreatingRoute(false);
    }
  };

  const formatTime = (isoString?: string) => {
    if (!isoString) return '-';
    return new Date(isoString).toLocaleString('ru-RU');
  };

  // Собираем все точки для карты
  const allOrders = [...assignedOrders, ...inProgressOrders];
  const mapCenter: [number, number] = allOrders.length > 0 && allOrders[0].lat && allOrders[0].lng
    ? [allOrders[0].lat, allOrders[0].lng]
    : [58.0, 56.25]; // Пермь по умолчанию

  const OrderCard = ({ order, showStart, showComplete, selectable }: {
    order: Order;
    showStart?: boolean;
    showComplete?: boolean;
    selectable?: boolean;
  }) => {
    const isSelected = selectedOrderIds.has(order.id);

    return (
      <div
        onClick={selectable ? () => toggleOrderSelection(order.id) : undefined}
        style={{
          padding: '1rem',
          border: isSelected ? '2px solid #2196f3' : '1px solid #ddd',
          borderRadius: '8px',
          backgroundColor: isSelected ? '#e3f2fd' : '#f9f9f9',
          cursor: selectable ? 'pointer' : 'default',
        }}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.5rem' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
            {selectable && (
              <input
                type="checkbox"
                checked={isSelected}
                onChange={() => toggleOrderSelection(order.id)}
                onClick={(e) => e.stopPropagation()}
              />
            )}
            <strong>Заявка #{order.id}</strong>
          </div>
          <span
            style={{
              padding: '0.25rem 0.75rem',
              borderRadius: '12px',
              backgroundColor: getStatusColor(order.status),
              color: 'white',
              fontSize: '0.85rem',
            }}
          >
            {formatOrderStatus(order.status)}
          </span>
        </div>

        <div style={{ fontSize: '0.95rem', marginBottom: '0.5rem' }}>
          <strong>Адрес:</strong> {order.address}
        </div>

        {order.clientName && (
          <div style={{ fontSize: '0.9rem', color: '#666' }}>
            <strong>Клиент:</strong> {order.clientName} {order.clientPhone && `(${order.clientPhone})`}
          </div>
        )}

        {(order.preferredTimeFrom || order.preferredTimeTo) && (
          <div style={{ fontSize: '0.9rem', color: '#666' }}>
            <strong>Желаемое время:</strong> {order.preferredTimeFrom || '?'} - {order.preferredTimeTo || '?'}
          </div>
        )}

        {order.clientNote && (
          <div style={{ fontSize: '0.9rem', color: '#666', marginTop: '0.25rem' }}>
            <strong>Комментарий клиента:</strong> {order.clientNote}
          </div>
        )}

        {order.dispatcherNote && (
          <div style={{ fontSize: '0.9rem', color: '#2196f3', marginTop: '0.25rem' }}>
            <strong>От диспетчера:</strong> {order.dispatcherNote}
          </div>
        )}

        <div style={{ fontSize: '0.85rem', color: '#999', marginTop: '0.5rem' }}>
          Назначена: {formatTime(order.assignedAt)}
        </div>

        {order.startedAt && (
          <div style={{ fontSize: '0.85rem', color: '#999' }}>
            Взята в работу: {formatTime(order.startedAt)}
          </div>
        )}

        {/* Кнопки */}
        {!selectable && (
          <div style={{ marginTop: '1rem', display: 'flex', gap: '0.5rem' }}>
            {showStart && (
              <button
                className="button button-primary"
                onClick={() => handleStart(order.id)}
                disabled={actionLoading === order.id}
              >
                {actionLoading === order.id ? 'Загрузка...' : 'Взять в работу'}
              </button>
            )}
            {showComplete && (
              <button
                className="button button-primary"
                onClick={() => setCompletingOrderId(order.id)}
                disabled={actionLoading === order.id}
                style={{ backgroundColor: '#4caf50' }}
              >
                Завершить
              </button>
            )}
          </div>
        )}
      </div>
    );
  };

  if (loading) {
    return <div className="page"><p>Загрузка...</p></div>;
  }

  return (
    <div className="page" style={{ maxWidth: '1400px', margin: '0 auto' }}>
      <h1 className="page-title">Исполнитель #{EXECUTOR_ID} - Мои заявки</h1>

      <p style={{ color: '#666', fontSize: '0.9rem', marginBottom: '1rem' }}>
        Обновлено: {lastUpdate.toLocaleTimeString('ru-RU')} (автообновление каждые 5 сек)
      </p>

      {error && (
        <div style={{ marginBottom: '1rem', padding: '0.75rem', backgroundColor: '#fee', borderRadius: '4px', color: '#c00' }}>
          {error}
        </div>
      )}

      {/* Панель управления маршрутом */}
      <div style={{
        marginBottom: '1.5rem',
        padding: '1rem',
        backgroundColor: routeMode ? '#e3f2fd' : '#f5f5f5',
        borderRadius: '8px',
        display: 'flex',
        gap: '1rem',
        alignItems: 'center',
        flexWrap: 'wrap',
      }}>
        {!routeMode ? (
          <>
            <button
              className="button button-primary"
              onClick={() => setRouteMode(true)}
              disabled={assignedOrders.length === 0 && inProgressOrders.length === 0}
            >
              Создать маршрут из заявок
            </button>
            <span style={{ color: '#666', fontSize: '0.9rem' }}>
              Выберите заявки для построения оптимального маршрута
            </span>
          </>
        ) : (
          <>
            <button
              className="button button-primary"
              onClick={handleCreateRoute}
              disabled={creatingRoute || selectedOrderIds.size === 0}
            >
              {creatingRoute ? 'Создание...' : `Построить маршрут (${selectedOrderIds.size})`}
            </button>
            <button
              className="button button-secondary"
              onClick={() => {
                setRouteMode(false);
                setSelectedOrderIds(new Set());
              }}
            >
              Отмена
            </button>
            <span style={{ color: '#2196f3', fontSize: '0.9rem' }}>
              Кликните на заявки для выбора
            </span>
          </>
        )}
      </div>

      {/* Карта с маршрутом */}
      {(createdRoute || allOrders.some(o => o.lat && o.lng)) && (
        <div style={{ marginBottom: '1.5rem' }}>
          <h3 style={{ marginBottom: '0.5rem' }}>
            {createdRoute ? 'Созданный маршрут' : 'Карта заявок'}
          </h3>
          <div style={{ height: '350px', borderRadius: '8px', overflow: 'hidden', border: '1px solid #ddd' }}>
            <MapContainer
              center={mapCenter}
              zoom={12}
              style={{ height: '100%', width: '100%' }}
            >
              <TileLayer
                attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
                url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
              />

              {/* Маркеры для заявок */}
              {allOrders.filter(o => o.lat && o.lng).map((order) => (
                <Marker
                  key={order.id}
                  position={[order.lat!, order.lng!]}
                  icon={order.status === 'IN_PROGRESS' ? greenIcon : blueIcon}
                >
                  <Popup>
                    <strong>Заявка #{order.id}</strong><br />
                    {order.address}<br />
                    <em>{formatOrderStatus(order.status)}</em>
                  </Popup>
                </Marker>
              ))}

              {/* Маршрут если есть */}
              {createdRoute && createdRoute.stops.length > 1 && (
                <Polyline
                  positions={createdRoute.stops
                    .filter(s => s.lat && s.lng)
                    .sort((a, b) => (a.orderIndex ?? 0) - (b.orderIndex ?? 0))
                    .map(s => [s.lat!, s.lng!] as [number, number])}
                  color="#2196f3"
                  weight={3}
                  opacity={0.7}
                />
              )}
            </MapContainer>
          </div>
          {createdRoute && (
            <div style={{ marginTop: '0.5rem' }}>
              <strong>Порядок посещения:</strong>{' '}
              {createdRoute.stops
                .sort((a, b) => (a.orderIndex ?? 0) - (b.orderIndex ?? 0))
                .map((s, i) => `${i + 1}. ${s.inputAddress}`)
                .join(' → ')}
              <button
                className="button button-secondary"
                onClick={() => setCreatedRoute(null)}
                style={{ marginLeft: '1rem' }}
              >
                Скрыть маршрут
              </button>
            </div>
          )}
        </div>
      )}

      <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '2rem' }}>
        {/* Назначенные заявки */}
        <div>
          <h3 style={{ color: '#2196f3' }}>
            Назначенные ({assignedOrders.length})
          </h3>
          {assignedOrders.length === 0 ? (
            <p style={{ color: '#999' }}>Нет назначенных заявок</p>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
              {assignedOrders.map((order) => (
                <OrderCard
                  key={order.id}
                  order={order}
                  showStart={!routeMode}
                  selectable={routeMode}
                />
              ))}
            </div>
          )}
        </div>

        {/* Заявки в работе */}
        <div>
          <h3 style={{ color: '#9c27b0' }}>
            В работе ({inProgressOrders.length})
          </h3>
          {inProgressOrders.length === 0 ? (
            <p style={{ color: '#999' }}>Нет заявок в работе</p>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
              {inProgressOrders.map((order) => (
                <OrderCard
                  key={order.id}
                  order={order}
                  showComplete={!routeMode}
                  selectable={routeMode}
                />
              ))}
            </div>
          )}
        </div>
      </div>

      {/* Модалка завершения */}
      {completingOrderId && (
        <div
          style={{
            position: 'fixed',
            top: 0,
            left: 0,
            right: 0,
            bottom: 0,
            backgroundColor: 'rgba(0,0,0,0.5)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            zIndex: 1000,
          }}
          onClick={() => setCompletingOrderId(null)}
        >
          <div
            style={{
              backgroundColor: 'white',
              padding: '2rem',
              borderRadius: '8px',
              width: '400px',
              maxWidth: '90vw',
            }}
            onClick={(e) => e.stopPropagation()}
          >
            <h3 style={{ marginTop: 0 }}>Завершение заявки #{completingOrderId}</h3>

            <div className="form-group">
              <label className="form-label">Комментарий (необязательно)</label>
              <textarea
                className="form-textarea"
                value={executorNote}
                onChange={(e) => setExecutorNote(e.target.value)}
                placeholder="Заметка о выполнении..."
                rows={3}
              />
            </div>

            <div style={{ display: 'flex', gap: '0.5rem' }}>
              <button
                className="button button-primary"
                onClick={handleComplete}
                disabled={actionLoading !== null}
                style={{ flex: 1, backgroundColor: '#4caf50' }}
              >
                {actionLoading ? 'Завершение...' : 'Завершить'}
              </button>
              <button
                className="button button-secondary"
                onClick={() => {
                  setCompletingOrderId(null);
                  setExecutorNote('');
                }}
              >
                Отмена
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
