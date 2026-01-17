import { useState, useEffect } from 'react';
import {
  getNewOrders,
  assignOrder,
  getOrderStats,
  type Order,
  type OrderStats,
  formatOrderStatus,
  getStatusColor,
} from '../api/orders';

export default function DispatcherPage() {
  const [orders, setOrders] = useState<Order[]>([]);
  const [stats, setStats] = useState<OrderStats | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [lastUpdate, setLastUpdate] = useState<Date>(new Date());

  // Форма назначения
  const [selectedOrderId, setSelectedOrderId] = useState<number | null>(null);
  const [executorId, setExecutorId] = useState('1'); // По умолчанию исполнитель #1
  const [dispatcherNote, setDispatcherNote] = useState('');
  const [assigning, setAssigning] = useState(false);

  useEffect(() => {
    loadData();
    // Автообновление каждые 5 секунд
    const interval = setInterval(loadData, 5000);
    return () => clearInterval(interval);
  }, []);

  const loadData = async () => {
    try {
      const [ordersData, statsData] = await Promise.all([
        getNewOrders(),
        getOrderStats(),
      ]);
      setOrders(ordersData);
      setStats(statsData);
      setLastUpdate(new Date());
      setError('');
    } catch (err: any) {
      setError('Ошибка загрузки данных');
    } finally {
      setLoading(false);
    }
  };

  const handleAssign = async () => {
    if (!selectedOrderId || !executorId) {
      setError('Выберите заявку и исполнителя');
      return;
    }

    setAssigning(true);
    setError('');

    try {
      await assignOrder(selectedOrderId, {
        executorId: parseInt(executorId),
        dispatcherNote: dispatcherNote.trim() || undefined,
      });

      // Сбрасываем форму
      setSelectedOrderId(null);
      setDispatcherNote('');

      // Обновляем данные
      await loadData();
    } catch (err: any) {
      setError(err.response?.data?.message || 'Ошибка назначения');
    } finally {
      setAssigning(false);
    }
  };

  const formatTime = (isoString?: string) => {
    if (!isoString) return '-';
    return new Date(isoString).toLocaleString('ru-RU');
  };

  if (loading) {
    return <div className="page"><p>Загрузка...</p></div>;
  }

  return (
    <div className="page" style={{ maxWidth: '1400px', margin: '0 auto' }}>
      <h1 className="page-title">Диспетчер - Управление заявками</h1>

      {/* Статистика */}
      {stats && (
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(4, 1fr)', gap: '1rem', marginBottom: '2rem' }}>
          <div style={{ padding: '1rem', backgroundColor: '#fff3e0', borderRadius: '8px', textAlign: 'center' }}>
            <div style={{ fontSize: '2rem', fontWeight: 'bold', color: '#ff9800' }}>{stats.newCount}</div>
            <div style={{ color: '#666' }}>Новых</div>
          </div>
          <div style={{ padding: '1rem', backgroundColor: '#e3f2fd', borderRadius: '8px', textAlign: 'center' }}>
            <div style={{ fontSize: '2rem', fontWeight: 'bold', color: '#2196f3' }}>{stats.assignedCount}</div>
            <div style={{ color: '#666' }}>Назначено</div>
          </div>
          <div style={{ padding: '1rem', backgroundColor: '#f3e5f5', borderRadius: '8px', textAlign: 'center' }}>
            <div style={{ fontSize: '2rem', fontWeight: 'bold', color: '#9c27b0' }}>{stats.inProgressCount}</div>
            <div style={{ color: '#666' }}>В работе</div>
          </div>
          <div style={{ padding: '1rem', backgroundColor: '#e8f5e9', borderRadius: '8px', textAlign: 'center' }}>
            <div style={{ fontSize: '2rem', fontWeight: 'bold', color: '#4caf50' }}>{stats.completedCount}</div>
            <div style={{ color: '#666' }}>Завершено</div>
          </div>
        </div>
      )}

      {error && (
        <div style={{ marginBottom: '1rem', padding: '0.75rem', backgroundColor: '#fee', borderRadius: '4px', color: '#c00' }}>
          {error}
        </div>
      )}

      <div style={{ display: 'grid', gridTemplateColumns: '2fr 1fr', gap: '2rem' }}>
        {/* Список новых заявок */}
        <div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1rem' }}>
            <h3 style={{ margin: 0 }}>Новые заявки ({orders.length})</h3>
            <span style={{ color: '#999', fontSize: '0.85rem' }}>
              Обновлено: {lastUpdate.toLocaleTimeString('ru-RU')}
            </span>
          </div>

          {orders.length === 0 ? (
            <p style={{ color: '#999', textAlign: 'center', padding: '2rem' }}>
              Нет новых заявок
            </p>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '1rem', maxHeight: '500px', overflowY: 'auto' }}>
              {orders.map((order) => (
                <div
                  key={order.id}
                  onClick={() => setSelectedOrderId(order.id)}
                  style={{
                    padding: '1rem',
                    border: selectedOrderId === order.id ? '2px solid #2196f3' : '1px solid #ddd',
                    borderRadius: '8px',
                    backgroundColor: selectedOrderId === order.id ? '#e3f2fd' : '#f9f9f9',
                    cursor: 'pointer',
                    transition: 'all 0.2s',
                  }}
                >
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.5rem' }}>
                    <strong>Заявка #{order.id}</strong>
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

                  <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '0.5rem', fontSize: '0.9rem' }}>
                    <div>
                      <strong>Адрес:</strong><br />
                      {order.address}
                    </div>
                    <div>
                      <strong>Клиент:</strong><br />
                      {order.clientName || '-'}<br />
                      {order.clientPhone || ''}
                    </div>
                  </div>

                  {(order.preferredTimeFrom || order.preferredTimeTo) && (
                    <div style={{ marginTop: '0.5rem', fontSize: '0.9rem', color: '#666' }}>
                      <strong>Желаемое время:</strong> {order.preferredTimeFrom || '?'} - {order.preferredTimeTo || '?'}
                    </div>
                  )}

                  {order.clientNote && (
                    <div style={{ marginTop: '0.5rem', fontSize: '0.9rem', color: '#666' }}>
                      <strong>Комментарий:</strong> {order.clientNote}
                    </div>
                  )}

                  <div style={{ marginTop: '0.5rem', fontSize: '0.85rem', color: '#999' }}>
                    Создана: {formatTime(order.createdAt)}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Панель назначения */}
        <div>
          <h3>Назначить исполнителя</h3>

          {selectedOrderId ? (
            <div style={{ padding: '1rem', backgroundColor: '#f5f5f5', borderRadius: '8px' }}>
              <p style={{ marginBottom: '1rem' }}>
                <strong>Выбрана заявка #{selectedOrderId}</strong>
              </p>

              <div className="form-group">
                <label className="form-label">Исполнитель</label>
                <select
                  className="form-input"
                  value={executorId}
                  onChange={(e) => setExecutorId(e.target.value)}
                >
                  <option value="1">Исполнитель #1</option>
                  <option value="2">Исполнитель #2</option>
                  <option value="3">Исполнитель #3</option>
                </select>
              </div>

              <div className="form-group">
                <label className="form-label">Заметка диспетчера</label>
                <textarea
                  className="form-textarea"
                  value={dispatcherNote}
                  onChange={(e) => setDispatcherNote(e.target.value)}
                  placeholder="Комментарий для исполнителя..."
                  rows={3}
                />
              </div>

              <div style={{ display: 'flex', gap: '0.5rem' }}>
                <button
                  className="button button-primary"
                  onClick={handleAssign}
                  disabled={assigning}
                  style={{ flex: 1 }}
                >
                  {assigning ? 'Назначение...' : 'Назначить'}
                </button>
                <button
                  className="button button-secondary"
                  onClick={() => {
                    setSelectedOrderId(null);
                    setDispatcherNote('');
                  }}
                >
                  Отмена
                </button>
              </div>
            </div>
          ) : (
            <p style={{ color: '#999', textAlign: 'center', padding: '2rem' }}>
              Выберите заявку из списка
            </p>
          )}

          {/* Инструкция */}
          <div style={{ marginTop: '2rem', padding: '1rem', backgroundColor: '#fff8e1', borderRadius: '8px', fontSize: '0.9rem' }}>
            <strong>Как это работает:</strong>
            <ol style={{ margin: '0.5rem 0 0 1.25rem', padding: 0 }}>
              <li>Клиент создаёт заявку → попадает в RabbitMQ (orders.new)</li>
              <li>Диспетчер назначает → сообщение в RabbitMQ (orders.assigned)</li>
              <li>Исполнитель видит в своём списке</li>
              <li>Все изменения статусов → в RabbitMQ (orders.status)</li>
            </ol>
          </div>
        </div>
      </div>
    </div>
  );
}
