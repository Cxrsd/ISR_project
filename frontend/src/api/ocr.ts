import apiClient from './client';

export interface OcrResult {
  id: number;
  fileKey: string;
  bucketName: string;
  extractedText?: string;
  editedText?: string;
  displayText?: string;
  boundingBoxData?: string;
  status: 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED';
  errorMessage?: string;
  createdAt: string;
  updatedAt?: string;
}

export interface OcrCheckResult {
  exists: boolean;
  status?: string;
  hasText?: boolean;
}

/**
 * Запускает асинхронное OCR-распознавание файла
 */
export const startOcr = async (
  bucketName: string,
  fileKey: string
): Promise<OcrResult> => {
  const response = await apiClient.post(`/ocr/buckets/${bucketName}/ocr-files`, null, {
    params: { fileKey },
  });
  return response.data;
};

/**
 * Получает результат OCR для файла
 */
export const getOcrResult = async (
  bucketName: string,
  fileKey: string
): Promise<OcrResult> => {
  const response = await apiClient.get(`/ocr/buckets/${bucketName}/ocr-files`, {
    params: { fileKey },
  });
  return response.data;
};

/**
 * Обновляет отредактированный текст OCR
 */
export const updateOcrText = async (
  bucketName: string,
  fileKey: string,
  text: string
): Promise<OcrResult> => {
  const response = await apiClient.put(
    `/ocr/buckets/${bucketName}/ocr-files`,
    { text },
    { params: { fileKey } }
  );
  return response.data;
};

/**
 * Проверяет наличие результата OCR для файла
 */
export const checkOcrExists = async (
  bucketName: string,
  fileKey: string
): Promise<OcrCheckResult> => {
  const response = await apiClient.get(`/ocr/buckets/${bucketName}/check-exists`, {
    params: { fileKey },
  });
  return response.data;
};

/**
 * Удаляет результат OCR
 */
export const deleteOcrResult = async (
  bucketName: string,
  fileKey: string
): Promise<void> => {
  await apiClient.delete(`/ocr/buckets/${bucketName}/ocr-files`, {
    params: { fileKey },
  });
};
