import apiClient from './client';

export interface Stop {
  id?: number;
  address: string;  // Backend sends 'address', not 'inputAddress'
  lat?: number;
  lng?: number;
  visited?: boolean;
  order?: number;   // Backend sends 'order', not 'orderIndex'
  notes?: string;
}

export type RouteStatus = 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED';

export interface RoutePlan {
  id?: number;
  profile?: string;
  startLat?: number;
  startLng?: number;
  endLat?: number;
  endLng?: number;
  stops: Stop[];
  warnings?: string[];
  status?: RouteStatus;
  errorMessage?: string;
}

export interface CreatePlanRequest {
  addresses: string[];
  startLat?: number;
  startLng?: number;
  endLat?: number;
  endLng?: number;
  profile?: string;
}

export interface ExportUrl {
  google?: string;
  yandex?: string;
}

/**
 * Создаёт новый план маршрута
 */
export const createPlan = async (request: CreatePlanRequest): Promise<RoutePlan> => {
  const response = await apiClient.post('/plans', request);
  return response.data;
};

/**
 * Отмечает остановку как посещённую/непосещённую
 */
export const toggleStopVisited = async (
  planId: number,
  stopId: number,
  visited: boolean
): Promise<RoutePlan> => {
  const response = await apiClient.patch(`/plans/${planId}/stops/${stopId}/visit`, { visited });
  return response.data;
};

/**
 * Пересчитывает маршрут от текущей позиции
 */
export const recalculateRoute = async (
  planId: number,
  lat: number,
  lng: number
): Promise<RoutePlan> => {
  const response = await apiClient.patch(`/plans/${planId}/recalc?lat=${lat}&lng=${lng}`);
  return response.data;
};

/**
 * Получает ссылку для экспорта в навигационное приложение
 */
export const getExportUrl = async (
  planId: number,
  nav: 'google' | 'yandex'
): Promise<string> => {
  const response = await apiClient.get(`/plans/${planId}/export`, { params: { nav } });
  return response.data.url;  // Backend returns ExportUrlDto with 'url' field
};

/**
 * Обновляет заметки для остановки
 */
export const updateStopNotes = async (
  planId: number,
  stopId: number,
  notes: string
): Promise<RoutePlan> => {
  const response = await apiClient.patch(`/plans/${planId}/stops/${stopId}/notes`, { notes });
  return response.data;
};

/**
 * Получает все остановки (для страницы Notes)
 */
export const getAllStops = async (): Promise<Stop[]> => {
  const response = await apiClient.get('/plans/stops');
  return response.data;
};

/**
 * Обновляет заметки остановки напрямую (без возврата плана)
 */
export const updateStopNotesOnly = async (
  stopId: number,
  notes: string
): Promise<void> => {
  // Используем прямой endpoint для обновления заметок остановки
  await apiClient.patch(`/plans/stops/${stopId}/notes`, { notes });
};

/**
 * Удаляет остановку
 */
export const deleteStop = async (stopId: number): Promise<void> => {
  await apiClient.delete(`/plans/stops/${stopId}`);
};

/**
 * Создаёт план маршрута асинхронно (через RabbitMQ)
 * Возвращает план со статусом PENDING, расчёт выполняется в фоне
 */
export const createPlanAsync = async (request: CreatePlanRequest): Promise<RoutePlan> => {
  const response = await apiClient.post('/plans/async', request);
  return response.data;
};

/**
 * Получает текущий статус плана маршрута
 */
export const getPlanStatus = async (planId: number): Promise<RoutePlan> => {
  const response = await apiClient.get(`/plans/${planId}/status`);
  return response.data;
};

/**
 * Создаёт план маршрута асинхронно и polling'ом ожидает завершения расчёта.
 * Используется для больших маршрутов.
 *
 * @param request параметры создания плана
 * @param onStatusChange callback для уведомления о смене статуса
 * @param pollIntervalMs интервал проверки статуса (по умолчанию 1 секунда)
 * @param timeoutMs таймаут ожидания (по умолчанию 5 минут)
 */
export const createPlanWithPolling = async (
  request: CreatePlanRequest,
  onStatusChange?: (status: RouteStatus, plan: RoutePlan) => void,
  pollIntervalMs: number = 1000,
  timeoutMs: number = 300000
): Promise<RoutePlan> => {
  // Создаём план асинхронно
  const initialPlan = await createPlanAsync(request);

  if (!initialPlan.id) {
    throw new Error('План не был создан: отсутствует ID');
  }

  onStatusChange?.('PENDING', initialPlan);

  const startTime = Date.now();
  let currentPlan = initialPlan;

  // Polling до завершения или таймаута
  while (
    currentPlan.status !== 'COMPLETED' &&
    currentPlan.status !== 'FAILED' &&
    Date.now() - startTime < timeoutMs
  ) {
    await new Promise(resolve => setTimeout(resolve, pollIntervalMs));

    currentPlan = await getPlanStatus(initialPlan.id);

    if (currentPlan.status && currentPlan.status !== initialPlan.status) {
      onStatusChange?.(currentPlan.status, currentPlan);
    }
  }

  // Проверяем таймаут
  if (Date.now() - startTime >= timeoutMs && currentPlan.status !== 'COMPLETED') {
    throw new Error('Таймаут ожидания расчёта маршрута');
  }

  // Проверяем ошибку
  if (currentPlan.status === 'FAILED') {
    throw new Error(currentPlan.errorMessage || 'Ошибка при расчёте маршрута');
  }

  return currentPlan;
};
