import { apiRequest } from './http';
import type {
  PurchaseInvoiceDto,
  PurchaseDetailDto,
  PurchaseInvoiceRequest,
} from './types';

/** GET /api/purchase-invoices — listar facturas de compra. */
export function listPurchaseInvoices(
  supplierId?: number
): Promise<PurchaseInvoiceDto[]> {
  const params = new URLSearchParams();
  if (supplierId !== undefined) params.append('supplierId', String(supplierId));
  const path = `/purchase-invoices?${params.toString()}`;
  return apiRequest<PurchaseInvoiceDto[]>(path);
}

/** POST /api/purchase-invoices — registrar nueva factura de compra. */
export function createPurchaseInvoice(input: PurchaseInvoiceRequest): Promise<PurchaseInvoiceDto> {
  return apiRequest<PurchaseInvoiceDto>('/purchase-invoices', {
    method: 'POST',
    body: input,
  });
}

/** GET /api/purchase-details — listar líneas de factura de compra. */
export function listPurchaseDetails(): Promise<PurchaseDetailDto[]> {
  return apiRequest<PurchaseDetailDto[]>('/purchase-details');
}

/** POST /api/purchase-details — agregar línea a factura de compra. */
export function createPurchaseDetail(input: {
  invoice_id: number;
  supply_id: number;
  quantity_purchased: number;
  unit_cost: number;
}): Promise<PurchaseDetailDto> {
  return apiRequest<PurchaseDetailDto>('/purchase-details', {
    method: 'POST',
    body: input,
  });
}

/** PUT /api/purchase-invoices/{id}/actualizar-costo — actualizar costo promedio ponderado. */
export function updatePurchaseInvoiceCost(id: number): Promise<PurchaseInvoiceDto> {
  return apiRequest<PurchaseInvoiceDto>(`/purchase-invoices/${id}/actualizar-costo`, {
    method: 'PUT',
  });
}