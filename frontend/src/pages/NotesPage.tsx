import { useState, useEffect } from 'react';
import { getAllStops, updateStopNotesOnly, deleteStop, type Stop } from '../api/plans';

export default function NotesPage() {
  const [stops, setStops] = useState<Stop[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [editingId, setEditingId] = useState<number | null>(null);
  const [editNotes, setEditNotes] = useState('');

  useEffect(() => {
    loadStops();
  }, []);

  const loadStops = async () => {
    try {
      setLoading(true);
      const data = await getAllStops();
      setStops(data);
      setError('');
    } catch (err: any) {
      setError('Ошибка загрузки остановок');
    } finally {
      setLoading(false);
    }
  };

  const handleEdit = (stop: Stop) => {
    setEditingId(stop.id ?? null);
    setEditNotes(stop.notes || '');
  };

  const handleSave = async (stopId: number) => {
    try {
      await updateStopNotesOnly(stopId, editNotes);
      setStops(stops.map(s =>
        s.id === stopId ? { ...s, notes: editNotes } : s
      ));
      setEditingId(null);
      setEditNotes('');
    } catch (err: any) {
      setError('Ошибка сохранения заметки');
    }
  };

  const handleCancel = () => {
    setEditingId(null);
    setEditNotes('');
  };

  const handleDelete = async (stopId: number) => {
    if (!confirm('Удалить эту остановку?')) return;

    try {
      await deleteStop(stopId);
      setStops(stops.filter(s => s.id !== stopId));
    } catch (err: any) {
      setError('Ошибка удаления остановки');
    }
  };

  if (loading) {
    return <div className="page"><p>Загрузка...</p></div>;
  }

  return (
    <div className="page">
      <h1 className="page-title">Заметки по адресам</h1>

      {error && (
        <div style={{ marginBottom: '1rem', padding: '0.75rem', backgroundColor: '#fee', borderRadius: '4px', color: '#c00' }}>
          {error}
        </div>
      )}

      {stops.length === 0 ? (
        <p>Нет сохранённых адресов</p>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
          {stops.map((stop) => (
            <div
              key={stop.id}
              style={{
                padding: '1rem',
                border: '1px solid #ddd',
                borderRadius: '8px',
                backgroundColor: '#f9f9f9',
              }}
            >
              <div style={{ fontWeight: 500, marginBottom: '0.5rem' }}>
                {stop.address}
              </div>

              {editingId === stop.id ? (
                <div>
                  <textarea
                    className="form-textarea"
                    value={editNotes}
                    onChange={(e) => setEditNotes(e.target.value)}
                    placeholder="Введите заметку..."
                    rows={3}
                  />
                  <div style={{ marginTop: '0.5rem', display: 'flex', gap: '0.5rem' }}>
                    <button
                      className="button button-primary"
                      onClick={() => stop.id && handleSave(stop.id)}
                    >
                      Сохранить
                    </button>
                    <button
                      className="button button-secondary"
                      onClick={handleCancel}
                    >
                      Отмена
                    </button>
                  </div>
                </div>
              ) : (
                <div>
                  {stop.notes ? (
                    <p style={{ margin: '0 0 0.5rem 0', color: '#666' }}>{stop.notes}</p>
                  ) : (
                    <p style={{ margin: '0 0 0.5rem 0', color: '#999', fontStyle: 'italic' }}>
                      Нет заметки
                    </p>
                  )}
                  <div style={{ display: 'flex', gap: '0.5rem' }}>
                    <button
                      className="button button-secondary"
                      onClick={() => handleEdit(stop)}
                    >
                      Редактировать
                    </button>
                    <button
                      className="button button-danger"
                      onClick={() => stop.id && handleDelete(stop.id)}
                    >
                      Удалить
                    </button>
                  </div>
                </div>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
