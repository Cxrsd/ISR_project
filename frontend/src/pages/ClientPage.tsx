import { useState, useEffect } from 'react';
import {
  createOrder,
  getAllOrders,
  type Order,
  type CreateOrderRequest,
  formatOrderStatus,
  getStatusColor,
} from '../api/orders';

export default function ClientPage() {
  const [orders, setOrders] = useState<Order[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Форма создания заявки
  const [address, setAddress] = useState('');
  const [clientNote, setClientNote] = useState('');
  const [clientName, setClientName] = useState('');
  const [clientPhone, setClientPhone] = useState('');
  const [timeFrom, setTimeFrom] = useState('');
  const [timeTo, setTimeTo] = useState('');

  useEffect(() => {
    loadOrders();
    // Автообновление каждые 10 секунд
    const interval = setInterval(loadOrders, 10000);
    return () => clearInterval(interval);
  }, []);

  const loadOrders = async () => {
    try {
      const data = await getAllOrders();
      // Фильтруем только заявки текущего "клиента" (в реальном приложении - по auth)
      // Пока показываем все для демонстрации
      setOrders(data.sort((a, b) =>
        new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime()
      ));
    } catch (err) {
      console.error('Ошибка загрузки заявок:', err);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!address.trim()) {
      setError('Укажите адрес');
      return;
    }

    setLoading(true);
    setError('');
    setSuccess('');

    try {
      const req: CreateOrderRequest = {
        address: address.trim(),
        clientNote: clientNote.trim() || undefined,
        clientName: clientName.trim() || undefined,
        clientPhone: clientPhone.trim() || undefined,
        preferredTimeFrom: timeFrom || undefined,
        preferredTimeTo: timeTo || undefined,
      };

      await createOrder(req);
      setSuccess('Заявка успешно создана!');

      // Очищаем форму
      setAddress('');
      setClientNote('');
      setClientName('');
      setClientPhone('');
      setTimeFrom('');
      setTimeTo('');

      // Обновляем список
      await loadOrders();
    } catch (err: any) {
      setError(err.response?.data?.message || 'Ошибка создания заявки');
    } finally {
      setLoading(false);
    }
  };

  const formatTime = (isoString?: string) => {
    if (!isoString) return '-';
    return new Date(isoString).toLocaleString('ru-RU');
  };

  return (
    <div className="page" style={{ maxWidth: '1200px', margin: '0 auto' }}>
      <h1 className="page-title">Клиент - Создание заявки</h1>

      <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '2rem' }}>
        {/* Форма создания */}
        <div>
          <h3>Новая заявка</h3>

          {error && (
            <div style={{ marginBottom: '1rem', padding: '0.75rem', backgroundColor: '#fee', borderRadius: '4px', color: '#c00' }}>
              {error}
            </div>
          )}

          {success && (
            <div style={{ marginBottom: '1rem', padding: '0.75rem', backgroundColor: '#efe', borderRadius: '4px', color: '#080' }}>
              {success}
            </div>
          )}

          <form onSubmit={handleSubmit}>
            <div className="form-group">
              <label className="form-label">Адрес доставки *</label>
              <input
                type="text"
                className="form-input"
                value={address}
                onChange={(e) => setAddress(e.target.value)}
                placeholder="ул. Ленина, 10"
                required
              />
            </div>

            <div className="form-group">
              <label className="form-label">Ваше имя</label>
              <input
                type="text"
                className="form-input"
                value={clientName}
                onChange={(e) => setClientName(e.target.value)}
                placeholder="Иван Иванов"
              />
            </div>

            <div className="form-group">
              <label className="form-label">Телефон</label>
              <input
                type="tel"
                className="form-input"
                value={clientPhone}
                onChange={(e) => setClientPhone(e.target.value)}
                placeholder="+7 (999) 123-45-67"
              />
            </div>

            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '1rem' }}>
              <div className="form-group">
                <label className="form-label">Время с</label>
                <input
                  type="time"
                  className="form-input"
                  value={timeFrom}
                  onChange={(e) => setTimeFrom(e.target.value)}
                />
              </div>
              <div className="form-group">
                <label className="form-label">Время до</label>
                <input
                  type="time"
                  className="form-input"
                  value={timeTo}
                  onChange={(e) => setTimeTo(e.target.value)}
                />
              </div>
            </div>

            <div className="form-group">
              <label className="form-label">Комментарий к заявке</label>
              <textarea
                className="form-textarea"
                value={clientNote}
                onChange={(e) => setClientNote(e.target.value)}
                placeholder="Дополнительная информация..."
                rows={3}
              />
            </div>

            <button
              type="submit"
              className="button button-primary"
              disabled={loading}
              style={{ width: '100%' }}
            >
              {loading ? 'Создание...' : 'Создать заявку'}
            </button>
          </form>
        </div>

        {/* Список заявок */}
        <div>
          <h3>Мои заявки</h3>
          <p style={{ color: '#666', fontSize: '0.9rem', marginBottom: '1rem' }}>
            Автообновление каждые 10 секунд
          </p>

          {orders.length === 0 ? (
            <p style={{ color: '#999' }}>Нет заявок</p>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '1rem', maxHeight: '600px', overflowY: 'auto' }}>
              {orders.map((order) => (
                <div
                  key={order.id}
                  style={{
                    padding: '1rem',
                    border: '1px solid #ddd',
                    borderRadius: '8px',
                    backgroundColor: '#f9f9f9',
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

                  <div style={{ fontSize: '0.95rem', color: '#333' }}>
                    <strong>Адрес:</strong> {order.address}
                  </div>

                  {order.clientNote && (
                    <div style={{ fontSize: '0.9rem', color: '#666', marginTop: '0.25rem' }}>
                      <strong>Комментарий:</strong> {order.clientNote}
                    </div>
                  )}

                  {(order.preferredTimeFrom || order.preferredTimeTo) && (
                    <div style={{ fontSize: '0.9rem', color: '#666', marginTop: '0.25rem' }}>
                      <strong>Желаемое время:</strong> {order.preferredTimeFrom || '?'} - {order.preferredTimeTo || '?'}
                    </div>
                  )}

                  <div style={{ fontSize: '0.85rem', color: '#999', marginTop: '0.5rem' }}>
                    Создана: {formatTime(order.createdAt)}
                  </div>

                  {order.assignedAt && (
                    <div style={{ fontSize: '0.85rem', color: '#999' }}>
                      Назначена: {formatTime(order.assignedAt)}
                    </div>
                  )}

                  {order.completedAt && (
                    <div style={{ fontSize: '0.85rem', color: '#4caf50' }}>
                      Завершена: {formatTime(order.completedAt)}
                    </div>
                  )}
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
