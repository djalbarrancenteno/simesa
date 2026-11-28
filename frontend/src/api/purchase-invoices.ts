import { apiRequest } from './http';
import type { PurchaseInvoiceDto, PurchaseInvoiceRequest } from './types';

export interface PurchaseInvoiceFilters {
  supplierId?: number;
  userId?: number;
  /** ISO AAAA-MM-DD inclusivas. */
  fromDate?: string;
  toDate?: string;
}

/** GET /api/purchase-invoices — facturas de compra con sus líneas. */
export function listPurchaseInvoices(filters: PurchaseInvoiceFilters = {}): Promise<PurchaseInvoiceDto[]> {
  const params = new URLSearchParams();
  if (filters.supplierId !== undefined) params.append('supplierId', String(filters.supplierId));
  if (filters.userId !== undefined) params.append('userId', String(filters.userId));
  if (filters.fromDate !== undefined) params.append('fromDate', filters.fromDate);
  if (filters.toDate !== undefined) params.append('toDate', filters.toDate);
  const query = params.toString();
  return apiRequest<PurchaseInvoiceDto[]>(query.length > 0 ? `/purchase-invoices?${query}` : '/purchase-invoices');
}

/** GET /api/purchase-invoices/{id} — factura con detalle de líneas. */
export function getPurchaseInvoice(id: number): Promise<PurchaseInvoiceDto> {
  return apiRequest<PurchaseInvoiceDto>(`/purchase-invoices/${id}`);
}

/** POST /api/purchase-invoices — registra una compra y entra el inventario. */
export function createPurchaseInvoice(input: PurchaseInvoiceRequest): Promise<PurchaseInvoiceDto> {
  return apiRequest<PurchaseInvoiceDto>('/purchase-invoices', { method: 'POST', body: input });
}
