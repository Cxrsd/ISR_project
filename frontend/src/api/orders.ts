import apiClient from './client';

export interface Order {
  id: number;
  address: string;
  lat?: number;
  lng?: number;
  clientNote?: string;
  clientName?: string;
  clientPhone?: string;
  preferredTimeFrom?: string;
  preferredTimeTo?: string;
  status: OrderStatus;
  executorId?: number;
  dispatcherNote?: string;
  executorNote?: string;
  createdAt: string;
  assignedAt?: string;
  startedAt?: string;
  completedAt?: string;
}

export type OrderStatus = 'NEW' | 'PENDING_DISPATCH' | 'ASSIGNED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED';

export interface CreateOrderRequest {
  address: string;
  clientNote?: string;
  clientName?: string;
  clientPhone?: string;
  preferredTimeFrom?: string;
  preferredTimeTo?: string;
}

export interface AssignOrderRequest {
  executorId: number;
  dispatcherNote?: string;
}

export interface OrderStats {
  newCount: number;
  assignedCount: number;
  inProgressCount: number;
  completedCount: number;
}

export interface CreateRouteRequest {
  orderIds: number[];
  executorId: number;
  startLat?: number;
  startLng?: number;
}

export interface AddOrderToRouteRequest {
  planId: number;
  executorId: number;
}

export interface StopDto {
  id: number;
  inputAddress: string;
  lat?: number;
  lng?: number;
  visited: boolean;
  orderIndex?: number;
  notes?: string;
}

export interface PlanDto {
  planId: number;
  stops: StopDto[];
  route: number[][];
  status: string;
  errorMessage?: string;
}

// ==================== Клиент ====================

/** Создаёт новую заявку */
export const createOrder = async (req: CreateOrderRequest): Promise<Order> => {
  const response = await apiClient.post('/orders', req);
  return response.data;
};

/** Получает заявку по ID */
export const getOrder = async (id: number): Promise<Order> => {
  const response = await apiClient.get(`/orders/${id}`);
  return response.data;
};

// ==================== Диспетчер ====================

/** Получает новые заявки для диспетчера */
export const getNewOrders = async (): Promise<Order[]> => {
  const response = await apiClient.get('/orders/dispatcher/new');
  return response.data;
};

/** Назначает заявку исполнителю */
export const assignOrder = async (id: number, req: AssignOrderRequest): Promise<Order> => {
  const response = await apiClient.post(`/orders/${id}/assign`, req);
  return response.data;
};

// ==================== Исполнитель ====================

/** Получает назначенные заявки для исполнителя */
export const getAssignedOrders = async (executorId: number): Promise<Order[]> => {
  const response = await apiClient.get(`/orders/executor/${executorId}/assigned`);
  return response.data;
};

/** Получает заявки в работе у исполнителя */
export const getInProgressOrders = async (executorId: number): Promise<Order[]> => {
  const response = await apiClient.get(`/orders/executor/${executorId}/in-progress`);
  return response.data;
};

/** Получает все заявки исполнителя (история) */
export const getExecutorOrders = async (executorId: number): Promise<Order[]> => {
  const response = await apiClient.get(`/orders/executor/${executorId}/all`);
  return response.data;
};

/** Исполнитель берёт заявку в работу */
export const startOrder = async (id: number, executorId: number): Promise<Order> => {
  const response = await apiClient.post(`/orders/${id}/start?executorId=${executorId}`);
  return response.data;
};

/** Исполнитель завершает заявку */
export const completeOrder = async (id: number, executorId: number, note?: string): Promise<Order> => {
  const params = new URLSearchParams({ executorId: executorId.toString() });
  if (note) params.append('note', note);
  const response = await apiClient.post(`/orders/${id}/complete?${params}`);
  return response.data;
};

// ==================== Общее ====================

/** Получает все заявки */
export const getAllOrders = async (): Promise<Order[]> => {
  const response = await apiClient.get('/orders');
  return response.data;
};

/** Получает статистику */
export const getOrderStats = async (): Promise<OrderStats> => {
  const response = await apiClient.get('/orders/stats');
  return response.data;
};

// ==================== Маршруты ====================

/** Создаёт оптимизированный маршрут из заявок */
export const createRouteFromOrders = async (req: CreateRouteRequest): Promise<PlanDto> => {
  const response = await apiClient.post('/orders/route', req);
  return response.data;
};

/** Добавляет заявку к существующему маршруту */
export const addOrderToRoute = async (orderId: number, req: AddOrderToRouteRequest): Promise<PlanDto> => {
  const response = await apiClient.post(`/orders/${orderId}/add-to-route`, req);
  return response.data;
};

// ==================== Helpers ====================

export const formatOrderStatus = (status: OrderStatus): string => {
  const statusMap: Record<OrderStatus, string> = {
    NEW: 'Новая',
    PENDING_DISPATCH: 'Ожидает диспетчера',
    ASSIGNED: 'Назначена',
    IN_PROGRESS: 'В работе',
    COMPLETED: 'Завершена',
    CANCELLED: 'Отменена',
  };
  return statusMap[status] || status;
};

export const getStatusColor = (status: OrderStatus): string => {
  const colorMap: Record<OrderStatus, string> = {
    NEW: '#ff9800',
    PENDING_DISPATCH: '#ff9800',
    ASSIGNED: '#2196f3',
    IN_PROGRESS: '#9c27b0',
    COMPLETED: '#4caf50',
    CANCELLED: '#f44336',
  };
  return colorMap[status] || '#666';
};
