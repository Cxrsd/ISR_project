import { useState, useEffect } from 'react';
import { listBuckets, listFiles, type Bucket, type FileMetadata } from '../api/files';
import { startOcr, getOcrResult, checkOcrExists, type OcrResult } from '../api/ocr';

export default function OcrPage() {
  const [buckets, setBuckets] = useState<Bucket[]>([]);
  const [selectedBucket, setSelectedBucket] = useState<string>('');
  const [files, setFiles] = useState<FileMetadata[]>([]);
  const [selectedFile, setSelectedFile] = useState<string>('');
  const [ocrResult, setOcrResult] = useState<OcrResult | null>(null);
  const [loading, setLoading] = useState(false);
  const [polling, setPolling] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    loadBuckets();
  }, []);

  useEffect(() => {
    if (selectedBucket) {
      loadFiles(selectedBucket);
    }
  }, [selectedBucket]);

  const loadBuckets = async () => {
    try {
      const data = await listBuckets();
      setBuckets(data);
      if (data.length > 0 && !selectedBucket) {
        setSelectedBucket(data[0].name);
      }
    } catch (err: any) {
      setError('Ошибка загрузки бакетов');
    }
  };

  const loadFiles = async (bucketName: string) => {
    try {
      const data = await listFiles(bucketName);
      // Фильтруем только изображения
      const imageFiles = data.filter(f => f.contentType?.startsWith('image/'));
      setFiles(imageFiles);
      setError('');
    } catch (err: any) {
      setError('Ошибка загрузки файлов');
      setFiles([]);
    }
  };

  const handleStartOcr = async () => {
    if (!selectedBucket || !selectedFile) {
      setError('Выберите бакет и файл');
      return;
    }

    setLoading(true);
    setError('');

    try {
      const result = await startOcr(selectedBucket, selectedFile);
      setOcrResult(result);

      // Если статус PENDING или PROCESSING, начинаем опрос
      if (result.status === 'PENDING' || result.status === 'PROCESSING') {
        startPolling(selectedBucket, selectedFile);
      }
    } catch (err: any) {
      setError(err.response?.data?.message || 'Ошибка запуска OCR');
      setOcrResult(null);
    } finally {
      setLoading(false);
    }
  };

  const startPolling = (bucketName: string, fileKey: string) => {
    setPolling(true);

    const pollInterval = setInterval(async () => {
      try {
        const result = await getOcrResult(bucketName, fileKey);
        setOcrResult(result);

        // Останавливаем опрос когда статус изменился на COMPLETED или FAILED
        if (result.status === 'COMPLETED' || result.status === 'FAILED') {
          clearInterval(pollInterval);
          setPolling(false);
        }
      } catch (err) {
        // Если результата еще нет, продолжаем опрос
        console.error('Ошибка опроса OCR:', err);
      }
    }, 2000); // Опрос каждые 2 секунды

    // Останавливаем опрос через 60 секунд
    setTimeout(() => {
      clearInterval(pollInterval);
      setPolling(false);
    }, 60000);
  };

  const handleCheckOcr = async () => {
    if (!selectedBucket || !selectedFile) return;

    try {
      const check = await checkOcrExists(selectedBucket, selectedFile);
      if (check.exists) {
        const result = await getOcrResult(selectedBucket, selectedFile);
        setOcrResult(result);
      } else {
        setOcrResult(null);
        setError('OCR результат не найден');
      }
    } catch (err: any) {
      setError('Ошибка проверки OCR');
    }
  };

  const getStatusBadge = (status: string) => {
    const colors = {
      PENDING: '#ff9800',
      PROCESSING: '#2196f3',
      COMPLETED: '#4caf50',
      FAILED: '#f44336',
    };

    return (
      <span
        style={{
          padding: '0.25rem 0.75rem',
          borderRadius: '12px',
          backgroundColor: colors[status as keyof typeof colors] || '#666',
          color: 'white',
          fontSize: '0.9rem',
          fontWeight: 500,
        }}
      >
        {status}
      </span>
    );
  };

  const selectedFileMetadata = files.find(f => f.key === selectedFile);

  return (
    <div className="page">
      <h1 className="page-title">OCR Распознавание текста</h1>

      {error && (
        <div style={{ marginBottom: '1rem', padding: '0.75rem', backgroundColor: '#fee', borderRadius: '4px', color: '#c00' }}>
          {error}
        </div>
      )}

      <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '2rem' }}>
        <div>
          <h3>Выбор файла</h3>

          <div className="form-group">
            <label className="form-label">Бакет:</label>
            <select
              className="form-input"
              value={selectedBucket}
              onChange={(e) => {
                setSelectedBucket(e.target.value);
                setSelectedFile('');
                setOcrResult(null);
              }}
            >
              <option value="">Выберите бакет</option>
              {buckets.map((bucket) => (
                <option key={bucket.name} value={bucket.name}>
                  {bucket.name}
                </option>
              ))}
            </select>
          </div>

          <div className="form-group">
            <label className="form-label">Файл изображения:</label>
            <select
              className="form-input"
              value={selectedFile}
              onChange={(e) => {
                setSelectedFile(e.target.value);
                setOcrResult(null);
              }}
              disabled={!selectedBucket}
            >
              <option value="">Выберите файл</option>
              {files.map((file) => (
                <option key={file.key} value={file.key}>
                  {file.key.split('/').pop()} ({(file.size / 1024).toFixed(1)} KB)
                </option>
              ))}
            </select>
          </div>

          {selectedFileMetadata?.url && (
            <div style={{ marginTop: '1rem', border: '1px solid #ddd', borderRadius: '4px', overflow: 'hidden' }}>
              <img
                src={selectedFileMetadata.url}
                alt={selectedFile}
                style={{ width: '100%', display: 'block' }}
              />
            </div>
          )}

          <div style={{ marginTop: '1rem', display: 'flex', gap: '0.5rem' }}>
            <button
              className="button button-primary"
              onClick={handleStartOcr}
              disabled={loading || polling || !selectedFile}
              style={{ flex: 1 }}
            >
              {loading ? 'Запуск...' : polling ? 'Обработка...' : 'Распознать текст'}
            </button>
            <button
              className="button button-secondary"
              onClick={handleCheckOcr}
              disabled={!selectedFile}
            >
              Проверить статус
            </button>
          </div>
        </div>

        <div>
          <h3>Результат OCR</h3>

          {ocrResult ? (
            <div>
              <div style={{ marginBottom: '1rem' }}>
                <strong>Статус:</strong> {getStatusBadge(ocrResult.status)}
              </div>

              {ocrResult.status === 'COMPLETED' && ocrResult.displayText && (
                <div>
                  <label className="form-label">Распознанный текст:</label>
                  <textarea
                    className="form-textarea"
                    value={ocrResult.displayText}
                    readOnly
                    rows={15}
                    style={{ backgroundColor: '#f9f9f9' }}
                  />
                </div>
              )}

              {ocrResult.status === 'FAILED' && ocrResult.errorMessage && (
                <div
                  style={{
                    padding: '1rem',
                    backgroundColor: '#fee',
                    borderRadius: '4px',
                    color: '#c00',
                  }}
                >
                  <strong>Ошибка:</strong> {ocrResult.errorMessage}
                </div>
              )}

              {(ocrResult.status === 'PENDING' || ocrResult.status === 'PROCESSING') && (
                <div
                  style={{
                    padding: '1rem',
                    backgroundColor: '#e3f2fd',
                    borderRadius: '4px',
                    textAlign: 'center',
                  }}
                >
                  <p>Задача обрабатывается в фоновом режиме через RabbitMQ...</p>
                  {polling && <p style={{ marginTop: '0.5rem', fontSize: '0.9rem', color: '#666' }}>
                    Автоматическое обновление...
                  </p>}
                </div>
              )}
            </div>
          ) : (
            <p style={{ color: '#666' }}>Выберите файл и нажмите "Распознать текст"</p>
          )}
        </div>
      </div>
    </div>
  );
}
