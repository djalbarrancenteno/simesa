import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { ApiError } from '../../api/http';
import { getToken, setToken } from '../../auth/token';
import { createSector } from '../../api/sectors';
import { createTable, getTable } from '../../api/tables';
import { addOrderItem, openOrder, patchOrderStatus, updateOrderItem } from '../../api/orders';
import { newClientUuid } from '../../sync/orders';
import { collectPayment, generatePrebill, voidInvoice } from '../../api/invoices';
import { closeCashShift, getActiveCashShift, openCashShift } from '../../api/cashShifts';
import type { CategoryDto, InvoiceDto, OrderDto, PrebillDto, TableDto } from '../../api/types';

const suffix = (): string => `${Date.now()}-${Math.floor(Math.random() * 1_000_000)}`;

/** Sesión alternada por usuario (el setup global solo siembra admin). */
async function login(username: string, password: string): Promise<void> {
  const res = await fetch('http://localhost:8080/api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  });
  if (!res.ok) throw new Error(`Login ${username} fallido: HTTP ${res.status}`);
  const data = (await res.json()) as { token: string };
  setToken(data.token);
}

/** Extrae el ApiError de una promesa que DEBE rechazar. */
async function expectApiError<T>(promise: Promise<T>): Promise<ApiError> {
  try {
    await promise;
  } catch (error) {
    if (error instanceof ApiError) return error;
    throw error;
  }
  throw new Error('Se esperaba un rechazo de la API');
}

async function newTable(): Promise<TableDto> {
  const sector = await createSector({ name: `Sector-${suffix()}` });
  return createTable({ sectorId: sector.id, numberIdentifier: `M-${suffix()}` });
}

async function newProduct(basePrice = 10, stockCurrent = 100): Promise<{ id: number }> {
  const category = await fetchJson<CategoryDto>('/api/categories', {
    method: 'POST',
    body: JSON.stringify({ name: `Cat-${suffix()}`, description: 'Categoría de prueba' }),
  });
  return fetchJson<{ id: number }>('/api/products', {
    method: 'POST',
    body: JSON.stringify({
      categoryId: category.id,
      name: `Producto-${suffix()}`,
      description: 'Producto de prueba',
      basePrice,
      isComposite: false,
      stockCurrent,
      destinationArea: 'Cocina',
      isActive: true,
    }),
  });
}

/** fetch con token vivo + parseo JSON. */
async function fetchJson<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    Authorization: `Bearer ${getToken() ?? ''}`,
  };
  const res = await fetch(`http://localhost:8080${path}`, { ...init, headers });
  if (!res.ok) throw new Error(`HTTP ${res.status} en ${path}`);
  return (await res.json()) as T;
}

/**
 * Comanda lista para facturar: ítem DELIVERED (RN-01), comanda SENT (la
 * transición a PREBILL la ejecuta el cobrador con generatePrebill).
 */
async function createBillableOrder(
  quantity = 1,
): Promise<{ order: OrderDto; table: TableDto; product: { id: number } }> {
  const table = await newTable();
  const product = await newProduct();
  const order = await openOrder({ clientUuid: newClientUuid(), tableId: table.id, dinersCount: 2 });
  const item = await addOrderItem(order.id, { clientUuid: newClientUuid(), productId: product.id, quantity });
  await patchOrderStatus(order.id, { status: 'SENT' });
  await updateOrderItem(order.id, item.id, { status: 'PREPARING' });
  await updateOrderItem(order.id, item.id, { status: 'READY' });
  await updateOrderItem(order.id, item.id, { status: 'DELIVERED' });
  return { order, table, product };
}

/** Factura de prueba con cobro exacto en efectivo Bs (sin vuelto ni IGTF). */
async function createPaidInvoice(
  quantity = 1,
): Promise<{ invoice: InvoiceDto; tableId: number; orderId: number }> {
  const billable = await createBillableOrder(quantity);
  await generatePrebill(billable.order.id);
  const prebill = (await fetchJson<PrebillDto>(
    `/api/orders/${billable.order.id}/prebill`,
    { method: 'POST' },
  )) as PrebillDto;
  const invoice = await collectPayment(billable.order.id, {
    payments: [{ paymentMethod: 'CASH_LCU', amountPaidLcu: Number(prebill.totalAmount.toFixed(2)) }],
  });
  return { invoice, tableId: billable.table.id, orderId: billable.order.id };
}

/** Cierra el turno activo del usuario autenticado (sanea residuos de corridas previas). */
async function closeActiveShiftIfAny(): Promise<void> {
  try {
    const active = await getActiveCashShift();
    await closeCashShift(active.id, { finalCountedCash: 0 });
  } catch {
    // 404: no tenía turno abierto (estado esperado tras el saneo).
  }
}

describe('Módulo 5 - RF-35/RN-07: Anulación de facturas (solo admin)', () => {
  let invoiceAId = 0;

  beforeAll(async () => {
    await login('admin', 'admin123');
    await closeActiveShiftIfAny();
    await openCashShift({});
    const paid = await createPaidInvoice(1);
    invoiceAId = paid.invoice.id;
    expect(invoiceAId).toBeGreaterThan(0);
  }, 60_000);

  afterAll(async () => {
    await login('admin', 'admin123');
    await closeActiveShiftIfAny();
  }, 30_000);

  it('cajero: POST /invoices/{id}/void → 403 (anulación exclusiva del admin)', async () => {
    await login('cajero', 'cajero123');
    const error = await expectApiError(
      voidInvoice(invoiceAId, { reason: 'Prueba cajero', inventoryAction: 'REINTEGRATE' }),
    );
    expect(error.status).toBe(403);
  }, 30_000);

  it('admin: anulación con REINTEGRATE → nota ANU-NNNNNN y campos de auditoría completos', async () => {
    await login('admin', 'admin123');
    const reason = `Cobro duplicado ${Date.now()}`;
    const voided = await voidInvoice(invoiceAId, { reason, inventoryAction: 'REINTEGRATE' });
    expect(voided.voided).toBe(true);
    expect(voided.noteSequentialNumber).toMatch(/^ANU-\d{6}$/);
    expect(voided.voidReason ?? '').toContain('Cobro duplicado');
    expect(voided.voidInventoryAction).toBe('REINTEGRATE');
    expect(voided.voidedAt).toBeTruthy();
    expect(voided.voidedByUserId).not.toBeNull();
  }, 30_000);

  it('segunda anulación de la misma factura → 409 "La factura ya está anulada"', async () => {
    await login('admin', 'admin123');
    const error = await expectApiError(
      voidInvoice(invoiceAId, { reason: 'Reintento', inventoryAction: 'REINTEGRATE' }),
    );
    expect(error.status).toBe(409);
    expect(error.message).toBe('La factura ya está anulada');
  }, 30_000);

  it('anulación con WASTE: acción registrada y la mesa NO se reocupa', async () => {
    await login('admin', 'admin123');
    const paid = await createPaidInvoice(1);
    const voided = await voidInvoice(paid.invoice.id, {
      reason: `Merma de prueba ${Date.now()}`,
      inventoryAction: 'WASTE',
    });
    expect(voided.voided).toBe(true);
    expect(voided.voidInventoryAction).toBe('WASTE');
    const table = await getTable(paid.tableId);
    expect(table.status).toBe('AVAILABLE');
    expect(table.activeOrderId).toBeNull();
  }, 60_000);

  it('motivo de anulación vacío → 400 (validación del contrato)', async () => {
    await login('admin', 'admin123');
    const error = await expectApiError(
      voidInvoice(invoiceAId, { reason: '', inventoryAction: 'WASTE' }),
    );
    expect(error.status).toBe(400);
  }, 30_000);
});
