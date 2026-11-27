import { apiRequest } from './http';
import type {
  CollectPaymentRequest,
  InvoiceDto,
  PrebillDto,
  VoidInvoiceRequest,
} from './types';

/** Filtros opcionales de GET /invoices (combinables; el cajero solo ve sus turnos). */
export interface InvoiceFilters {
  cashShiftId?: number;
  orderId?: number;
}

/**
 * POST /orders/{id}/prebill — precuenta idempotente: 201 (OPEN/SENT → PREBILL,
 * mesa → TO_BILL) o 200 (ya PREBILL, recalculada). `igtfAmount` SIEMPRE 0.00.
 */
export function generatePrebill(orderId: number): Promise<PrebillDto> {
  return apiRequest<PrebillDto>(`/orders/${orderId}/prebill`, { method: 'POST' });
}

/** POST /orders/{id}/payments — cobro mixto (RN-08: exige turno OPEN propio); 201 con la factura emitida. */
export function collectPayment(orderId: number, input: CollectPaymentRequest): Promise<InvoiceDto> {
  return apiRequest<InvoiceDto>(`/orders/${orderId}/payments`, { method: 'POST', body: input });
}

/** GET /invoices — listado por emissionDate DESC con filtros opcionales. */
export function listInvoices(filters: InvoiceFilters = {}): Promise<InvoiceDto[]> {
  const params = new URLSearchParams();
  if (filters.cashShiftId !== undefined) params.append('cashShiftId', String(filters.cashShiftId));
  if (filters.orderId !== undefined) params.append('orderId', String(filters.orderId));
  const query = params.toString();
  return apiRequest<InvoiceDto[]>(query.length > 0 ? `/invoices?${query}` : '/invoices');
}

/** GET /invoices/{id} — detalle completo con líneas, pagos, tasa sellada y anulación. */
export function getInvoice(id: number): Promise<InvoiceDto> {
  return apiRequest<InvoiceDto>(`/invoices/${id}`);
}

/** POST /invoices/{id}/void — anulación exclusiva del admin; correlativo ANU-NNNNNN server-side. */
export function voidInvoice(id: number, input: VoidInvoiceRequest): Promise<InvoiceDto> {
  return apiRequest<InvoiceDto>(`/invoices/${id}/void`, { method: 'POST', body: input });
}
