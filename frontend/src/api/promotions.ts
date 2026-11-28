import { apiRequest } from './http';
import type {
  CreatePromotionRequest,
  PromotionDto,
  UpdatePromotionRequest,
} from './types';

export interface PromotionFilters {
  isActive?: boolean;
  targetType?: string;
  targetId?: number;
}

/** GET /api/promotions — tarifas promocionales programadas. */
export function listPromotions(filters: PromotionFilters = {}): Promise<PromotionDto[]> {
  const params = new URLSearchParams();
  if (filters.isActive !== undefined) params.append('isActive', String(filters.isActive));
  if (filters.targetType !== undefined) params.append('targetType', filters.targetType);
  if (filters.targetId !== undefined) params.append('targetId', String(filters.targetId));
  const query = params.toString();
  return apiRequest<PromotionDto[]>(query.length > 0 ? `/promotions?${query}` : '/promotions');
}

/** POST /api/promotions — crea una promoción programada. */
export function createPromotion(input: CreatePromotionRequest): Promise<PromotionDto> {
  return apiRequest<PromotionDto>('/promotions', { method: 'POST', body: input });
}

/** PUT /api/promotions/{id} — actualiza (y activa/desactiva) una promoción. */
export function updatePromotion(id: number, input: UpdatePromotionRequest): Promise<PromotionDto> {
  return apiRequest<PromotionDto>(`/promotions/${id}`, { method: 'PUT', body: input });
}

/** DELETE /api/promotions/{id} — elimina una promoción. */
export function deletePromotion(id: number): Promise<void> {
  return apiRequest<void>(`/promotions/${id}`, { method: 'DELETE' });
}
