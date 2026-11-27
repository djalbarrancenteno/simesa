import { apiRequest } from './http';
import type {
  CashShiftCloseRequest,
  CashShiftDto,
  CashShiftOpenRequest,
  CashShiftStatus,
} from './types';

/** Filtros opcionales de GET /cash-shifts (combinables; el cajero solo ve los propios). */
export interface CashShiftFilters {
  userId?: number;
  status?: CashShiftStatus;
}

/** POST /cash-shifts — apertura de turno (RN-08; 201; 409 si ya tiene uno abierto). */
export function openCashShift(input: CashShiftOpenRequest): Promise<CashShiftDto> {
  return apiRequest<CashShiftDto>('/cash-shifts', { method: 'POST', body: input });
}

/** GET /cash-shifts — listado ordenado por openedAt DESC con filtros opcionales. */
export function listCashShifts(filters: CashShiftFilters = {}): Promise<CashShiftDto[]> {
  const params = new URLSearchParams();
  if (filters.userId !== undefined) params.append('userId', String(filters.userId));
  if (filters.status !== undefined) params.append('status', filters.status);
  const query = params.toString();
  return apiRequest<CashShiftDto[]>(query.length > 0 ? `/cash-shifts?${query}` : '/cash-shifts');
}

/** GET /cash-shifts/active — turno OPEN del usuario autenticado; 404 si no lo tiene. */
export function getActiveCashShift(): Promise<CashShiftDto> {
  return apiRequest<CashShiftDto>('/cash-shifts/active');
}

/** GET /cash-shifts/{id} — detalle con resumen de cobros (403 al cajero ajeno). */
export function getCashShift(id: number): Promise<CashShiftDto> {
  return apiRequest<CashShiftDto>(`/cash-shifts/${id}`);
}

/** POST /cash-shifts/{id}/close — cierre con arqueo; el acta es inmutable (409 si ya cerrado). */
export function closeCashShift(id: number, input: CashShiftCloseRequest): Promise<CashShiftDto> {
  return apiRequest<CashShiftDto>(`/cash-shifts/${id}/close`, { method: 'POST', body: input });
}
