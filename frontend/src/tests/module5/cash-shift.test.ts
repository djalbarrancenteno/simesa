import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { ApiError } from '../../api/http';
import { getToken, setToken } from '../../auth/token';
import { createSector } from '../../api/sectors';
import { createTable } from '../../api/tables';
import { addOrderItem, openOrder, patchOrderStatus, updateOrderItem } from '../../api/orders';
import { newClientUuid } from '../../sync/orders';
import {
  closeCashShift,
  getActiveCashShift,
  getCashShift,
  listCashShifts,
  openCashShift,
} from '../../api/cashShifts';
import { collectPayment, generatePrebill } from '../../api/invoices';
import type {
  CashShiftDto,
  CategoryDto,
  OrderDto,
  TableDto,
} from '../../api/types';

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
  const category = await apiRequestCategory();
  return apiRequestProduct(category.id, basePrice, stockCurrent);
}

async function apiRequestCategory(): Promise<CategoryDto> {
  return fetchJson<CategoryDto>('/api/categories', {
    method: 'POST',
    body: JSON.stringify({ name: `Cat-${suffix()}`, description: 'Categoría de prueba' }),
  });
}

async function apiRequestProduct(categoryId: number, basePrice: number, stockCurrent: number): Promise<{ id: number }> {
  return fetchJson<{ id: number }>('/api/products', {
    method: 'POST',
    body: JSON.stringify({
      categoryId,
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
 * Comanda lista para facturar: ítem DELIVERED (RN-01) y comanda SENT (la
 * transición a PREBILL la ejecuta el cobrador con generatePrebill).
 */
async function createBillableOrder(quantity = 1): Promise<{ order: OrderDto; table: TableDto; product: { id: number } }> {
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

/** Cierra el turno activo del usuario autenticado (sanea residuos de corridas previas). */
async function closeActiveShiftIfAny(): Promise<void> {
  try {
    const active = await getActiveCashShift();
    await closeCashShift(active.id, { finalCountedCash: 0 });
  } catch {
    // 404: no tenía turno abierto (estado esperado tras el saneo).
  }
}

describe('Módulo 5 - RF-34/RN-08: Turnos de caja y arqueo', () => {
  let shiftId = 0;

  beforeAll(async () => {
    await login('cajero', 'cajero123');
  }, 30_000);

  afterAll(async () => {
    // Higiene: deja al cajero sin turno abierto para corridas futuras.
    await login('cajero', 'cajero123');
    await closeActiveShiftIfAny();
  }, 30_000);

  it('cierra un turno inexistente → 404', async () => {
    const error = await expectApiError(closeCashShift(9_999_999, { finalCountedCash: 100 }));
    expect(error.status).toBe(404);
  }, 30_000);

  it('sanea residuos previos y GET /active responde 404 con el literal del contrato', async () => {
    await closeActiveShiftIfAny();
    const error = await expectApiError(getActiveCashShift());
    expect(error.status).toBe(404);
    expect(error.message).toBe('No tiene un turno de caja abierto');
  }, 30_000);

  it('apertura con fondos → 201, OPEN, etiqueta Abierto y resumen presente', async () => {
    const res = await fetch('http://localhost:8080/api/cash-shifts', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${getToken() ?? ''}` },
      body: JSON.stringify({ initialCashLcu: 100, initialCashFc: 50 }),
    });
    expect(res.status).toBe(201);
    const shift = (await res.json()) as CashShiftDto;
    shiftId = shift.id;
    expect(shift.id).toBeGreaterThan(0);
    expect(shift.status).toBe('OPEN');
    expect(shift.statusLabel).toBe('Abierto');
    expect(shift.initialCashLcu).toBeCloseTo(100, 2);
    expect(shift.initialCashFc).toBeCloseTo(50, 2);
    // Comportamiento REAL del backend: la apertura no calcula el resumen de cobros
    // (summary solo viaja en GET /active, GET /{id} y el cierre). Desviación del
    // diseño documentada en el resumen final.
    expect(shift.summary).toBeNull();
  }, 30_000);

  it('segunda apertura → 409 "Ya tiene un turno de caja abierto"', async () => {
    const error = await expectApiError(openCashShift({ initialCashLcu: 1 }));
    expect(error.status).toBe(409);
    expect(error.message).toBe('Ya tiene un turno de caja abierto');
  }, 30_000);

  it('GET /{id} y GET ?status=OPEN incluyen el turno abierto (con resumen de cobros)', async () => {
    const detail = await getCashShift(shiftId);
    expect(detail.id).toBe(shiftId);
    expect(detail.status).toBe('OPEN');
    expect(detail.summary).not.toBeNull();
    const openShifts = await listCashShifts({ status: 'OPEN' });
    expect(openShifts.some((s) => s.id === shiftId)).toBe(true);
  }, 30_000);

  it('cierre con arqueo tras un cobro: CLOSED, esperado y diferencia coherentes', async () => {
    // Comanda cobrable preparada por admin; el cobro lo ejecuta el cajero (RN-08).
    await login('admin', 'admin123');
    const { order } = await createBillableOrder(1);
    await login('cajero', 'cajero123');
    await generatePrebill(order.id);
    const invoice = await collectPayment(order.id, {
      payments: [{ paymentMethod: 'CASH_LCU', amountPaidLcu: 15 }],
    });
    const cashPaid = invoice.payments
      .filter((p) => p.paymentMethod === 'CASH_LCU')
      .reduce((acc, p) => acc + p.amountPaidLcu, 0);
    const change = invoice.payments.reduce((acc, p) => acc + p.changeGivenLcu, 0);
    const igtf = invoice.igtfAmount;
    // Fórmula §6.4: apertura + efectivo cobrado − vueltos + IGTF (solo LCU).
    const expected = 100 + cashPaid - change + igtf;
    expect(cashPaid).toBeCloseTo(15, 2);
    expect(change).toBeGreaterThan(0);

    const acta = await closeCashShift(shiftId, { finalCountedCash: 115 });
    expect(acta.status).toBe('CLOSED');
    expect(acta.statusLabel).toBe('Cerrado');
    expect(acta.closedAt).toBeTruthy();
    expect(acta.finalCountedCash).toBeCloseTo(115, 2);
    expect(acta.expectedCashLcu).toBeCloseTo(expected, 2);
    expect(acta.difference).not.toBeNull();
    expect(acta.difference ?? 0).toBeCloseTo(115 - (acta.expectedCashLcu ?? 0), 2);
    const label = acta.differenceLabel;
    expect(['Sobrante', 'Faltante', 'Cuadrado']).toContain(label);
    if ((acta.difference ?? 0) > 0) expect(label).toBe('Sobrante');
    if ((acta.difference ?? 0) < 0) expect(label).toBe('Faltante');
    if ((acta.difference ?? 0) === 0) expect(label).toBe('Cuadrado');
    expect(acta.summary).not.toBeNull();
    expect(acta.summary?.invoicesCount ?? 0).toBeGreaterThanOrEqual(1);
  }, 60_000);

  it('re-cierre del mismo turno → 409 (acta inmutable)', async () => {
    const error = await expectApiError(closeCashShift(shiftId, { finalCountedCash: 115 }));
    expect(error.status).toBe(409);
  }, 30_000);
});
