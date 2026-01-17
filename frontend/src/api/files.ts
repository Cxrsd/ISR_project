import apiClient from './client';

export interface Bucket {
  name: string;
  creationDate?: string;
}

export interface FileMetadata {
  key: string;
  size: number;
  lastModified?: string;
  contentType?: string;
  url?: string;
}

/**
 * Получает список бакетов
 */
export const listBuckets = async (): Promise<Bucket[]> => {
  const response = await apiClient.get('/files/buckets');
  return response.data;
};

/**
 * Получает список файлов в бакете
 */
export const listFiles = async (bucketName: string): Promise<FileMetadata[]> => {
  const response = await apiClient.get(`/files/buckets/${bucketName}/files`);
  return response.data;
};

/**
 * Загружает файл в бакет
 */
export const uploadFile = async (
  bucketName: string,
  file: File,
  path?: string
): Promise<FileMetadata> => {
  const formData = new FormData();
  formData.append('file', file);
  if (path) {
    formData.append('path', path);
  }

  const response = await apiClient.post(`/files/buckets/${bucketName}/files`, formData, {
    headers: {
      'Content-Type': 'multipart/form-data',
    },
  });
  return response.data;
};

/**
 * Удаляет файл из бакета
 */
export const deleteFile = async (bucketName: string, fileKey: string): Promise<void> => {
  await apiClient.delete(`/files/buckets/${bucketName}/files`, {
    params: { key: fileKey },
  });
};

/**
 * Получает URL для скачивания файла
 */
export const getFileUrl = async (bucketName: string, fileKey: string): Promise<string> => {
  const response = await apiClient.get(`/files/buckets/${bucketName}/files/url`, {
    params: { key: fileKey },
  });
  return response.data.url;
};
