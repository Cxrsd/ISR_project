import { useState, useEffect, useRef } from 'react';
import { listBuckets, listFiles, uploadFile, deleteFile, type Bucket, type FileMetadata } from '../api/files';

export default function FileManagerPage() {
  const [buckets, setBuckets] = useState<Bucket[]>([]);
  const [selectedBucket, setSelectedBucket] = useState<string>('');
  const [files, setFiles] = useState<FileMetadata[]>([]);
  const [loading, setLoading] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState('');
  const fileInputRef = useRef<HTMLInputElement>(null);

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
      setLoading(true);
      const data = await listBuckets();
      setBuckets(data);
      if (data.length > 0 && !selectedBucket) {
        setSelectedBucket(data[0].name);
      }
    } catch (err: any) {
      setError('Ошибка загрузки бакетов: ' + (err.response?.data?.message || err.message));
    } finally {
      setLoading(false);
    }
  };

  const loadFiles = async (bucketName: string) => {
    try {
      setLoading(true);
      const data = await listFiles(bucketName);
      setFiles(data);
      setError('');
    } catch (err: any) {
      setError('Ошибка загрузки файлов');
      setFiles([]);
    } finally {
      setLoading(false);
    }
  };

  const handleUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file || !selectedBucket) return;

    try {
      setUploading(true);
      setError('');
      await uploadFile(selectedBucket, file);
      await loadFiles(selectedBucket);
    } catch (err: any) {
      setError('Ошибка загрузки файла: ' + (err.response?.data?.message || err.message));
    } finally {
      setUploading(false);
      if (fileInputRef.current) {
        fileInputRef.current.value = '';
      }
    }
  };

  const handleDelete = async (fileKey: string) => {
    if (!confirm(`Удалить файл ${fileKey}?`)) return;

    try {
      await deleteFile(selectedBucket, fileKey);
      setFiles(files.filter(f => f.key !== fileKey));
    } catch (err: any) {
      setError('Ошибка удаления файла');
    }
  };

  const formatSize = (bytes: number): string => {
    if (bytes < 1024) return bytes + ' B';
    if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB';
    return (bytes / (1024 * 1024)).toFixed(1) + ' MB';
  };

  return (
    <div className="page">
      <h1 className="page-title">Файловый менеджер</h1>

      {error && (
        <div style={{ marginBottom: '1rem', padding: '0.75rem', backgroundColor: '#fee', borderRadius: '4px', color: '#c00' }}>
          {error}
        </div>
      )}

      <div style={{ marginBottom: '1rem', display: 'flex', gap: '1rem', alignItems: 'center' }}>
        <div className="form-group" style={{ margin: 0, flex: 1 }}>
          <label className="form-label">Бакет:</label>
          <select
            className="form-input"
            value={selectedBucket}
            onChange={(e) => setSelectedBucket(e.target.value)}
          >
            <option value="">Выберите бакет</option>
            {buckets.map((bucket) => (
              <option key={bucket.name} value={bucket.name}>
                {bucket.name}
              </option>
            ))}
          </select>
        </div>

        <div>
          <input
            type="file"
            ref={fileInputRef}
            onChange={handleUpload}
            style={{ display: 'none' }}
          />
          <button
            className="button button-primary"
            onClick={() => fileInputRef.current?.click()}
            disabled={!selectedBucket || uploading}
          >
            {uploading ? 'Загрузка...' : 'Загрузить файл'}
          </button>
        </div>
      </div>

      {loading ? (
        <p>Загрузка...</p>
      ) : files.length === 0 ? (
        <p>Нет файлов в бакете</p>
      ) : (
        <table style={{ width: '100%', borderCollapse: 'collapse' }}>
          <thead>
            <tr style={{ borderBottom: '2px solid #ddd' }}>
              <th style={{ textAlign: 'left', padding: '0.75rem' }}>Имя файла</th>
              <th style={{ textAlign: 'left', padding: '0.75rem' }}>Размер</th>
              <th style={{ textAlign: 'left', padding: '0.75rem' }}>Тип</th>
              <th style={{ textAlign: 'right', padding: '0.75rem' }}>Действия</th>
            </tr>
          </thead>
          <tbody>
            {files.map((file) => (
              <tr key={file.key} style={{ borderBottom: '1px solid #eee' }}>
                <td style={{ padding: '0.75rem' }}>
                  {file.url ? (
                    <a href={file.url} target="_blank" rel="noopener noreferrer">
                      {file.key.split('/').pop()}
                    </a>
                  ) : (
                    file.key.split('/').pop()
                  )}
                </td>
                <td style={{ padding: '0.75rem' }}>{formatSize(file.size)}</td>
                <td style={{ padding: '0.75rem' }}>{file.contentType || '-'}</td>
                <td style={{ padding: '0.75rem', textAlign: 'right' }}>
                  <button
                    className="button button-danger"
                    onClick={() => handleDelete(file.key)}
                    style={{ padding: '0.25rem 0.75rem', fontSize: '0.875rem' }}
                  >
                    Удалить
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </div>
  );
}
