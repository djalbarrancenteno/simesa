import { apiRequest } from './http';
import type {
  PromotionDto,
  CreatePromotionRequest,
  UpdatePromotionRequest,
} from './types';

/** GET /api/promotions — listar promociones programadas. */
export function listPromotions(
  isActive?: boolean,
  targetType?: string,
  targetId?: number
): Promise<PromotionDto[]> {
  const params = new URLSearchParams();
  if (isActive !== undefined) params.append('isActive', String(isActive));
  if (targetType !== undefined) params.append('targetType', targetType);
  if (targetId !== undefined) params.append('targetId', String(targetId));
  const path = `/promotions?${params.toString()}`;
  return apiRequest<PromotionDto[]>(path);
}

/** POST /api/promotions — crear nueva promoción programada. */
export function createPromotion(input: CreatePromotionRequest): Promise<PromotionDto> {
  return apiRequest<PromotionDto>('/promotions', { method: 'POST', body: input });
}

/** PUT /api/promotions/{id} — actualizar promoción. */
export function updatePromotion(id: number, input: UpdatePromotionRequest): Promise<PromotionDto> {
  return apiRequest<PromotionDto>(`/promotions/${id}`, { method: 'PUT', body: input });
}

/** PUT /api/promotions/{id}/activar — activar promoción. */
export function activatePromotion(id: number): Promise<PromotionDto> {
  return apiRequest<PromotionDto>(`/promotions/${id}/activar`, { method: 'PUT' });
}

/** PUT /api/promotions/{id}/desactivar — desactivar promoción. */
export function deactivatePromotion(id: number): Promise<PromotionDto> {
  return apiRequest<PromotionDto>(`/promotions/${id}/desactivar`, { method: 'PUT' });
}