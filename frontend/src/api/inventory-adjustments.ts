import { apiRequest } from './http';
import type {
  InventoryAdjustmentDto,
} from './types';

/** GET /api/inventory-adjustments — listar ajustes de inventario y mermas. */
export function listInventoryAdjustments(
  supplyId?: number,
  adjustmentType?: string,
  userId?: number,
  fromDate?: string,
  toDate?: string
): Promise<InventoryAdjustmentDto[]> {
  const params = new URLSearchParams();
  if (supplyId !== undefined) params.append('supplyId', String(supplyId));
  if (adjustmentType !== undefined) params.append('adjustmentType', adjustmentType);
  if (userId !== undefined) params.append('userId', String(userId));
  if (fromDate !== undefined) params.append('fromDate', fromDate);
  if (toDate !== undefined) params.append('toDate', toDate);
  const path = `/inventory-adjustments?${params.toString()}`;
  return apiRequest<InventoryAdjustmentDto[]>(path);
}

/** POST /api/inventory-adjustments — registrar ajuste manual de inventario o merma. */
export function createInventoryAdjustment(input: {
  supplyId: number;
  userId: number;
  adjustmentType: string;
  quantity: number;
  reason: string;
}): Promise<InventoryAdjustmentDto> {
  return apiRequest<InventoryAdjustmentDto>('/inventory-adjustments', {
    method: 'POST',
    body: input,
  });
}