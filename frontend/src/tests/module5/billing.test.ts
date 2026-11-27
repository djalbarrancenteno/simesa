import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { ApiError } from '../../api/http';
import { getToken, setToken } from '../../auth/token';
import { createSector } from '../../api/sectors';
import { createTable, getTable } from '../../api/tables';
import { addOrderItem, openOrder, patchOrderStatus, updateOrderItem } from '../../api/orders';
import { newClientUuid } from '../../sync/orders';
import { collectPayment, generatePrebill, getInvoice, listInvoices } from '../../api/invoices';
import { closeCashShift, getActiveCashShift } from '../../api/cashShifts';
import { getSystemConfig } from '../../api/systemConfig';
import type {
  CashShiftDto,
  CategoryDto,
  OrderDto,
  PrebillDto,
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
 * Comanda lista para facturar: ítem DELIVERED (RN-01) y comanda SENT (la
 * transición a PREBILL la ejecuta el cobrador con generatePrebill).
 */
async function createBillableOrder(
  dinersCount = 2,
  quantity = 3,
): Promise<{ order: OrderDto; table: TableDto; product: { id: number } }> {
  const table = await newTable();
  const product = await newProduct();
  const order = await openOrder({ clientUuid: newClientUuid(), tableId: table.id, dinersCount });
  const item = await addOrderItem(order.id, { clientUuid: newClientUuid(), productId: product.id, quantity });
  await patchOrderStatus(order.id, { status: 'SENT' });
  await updateOrderItem(order.id, item.id, { status: 'PREPARING' });
  await updateOrderItem(order.id, item.id, { status: 'READY' });
  await updateOrderItem(order.id, item.id, { status: 'DELIVERED' });
  return { order, table, product };
}

/** Comanda en SENT con ítem PENDING (para el 409 de estado en el cobro). */
async function createSentOrder(): Promise<{ order: OrderDto; table: TableDto }> {
  const table = await newTable();
  const product = await newProduct();
  const order = await openOrder({ clientUuid: newClientUuid(), tableId: table.id, dinersCount: 2 });
  await addOrderItem(order.id, { clientUuid: newClientUuid(), productId: product.id, quantity: 1 });
  await patchOrderStatus(order.id, { status: 'SENT' });
  return { order, table };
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

describe('Módulo 5 - RF-21/RF-23/RF-24/RN-02: Precuenta, cobro mixto e IGTF', () => {
  let config: { exchangeRate: number; igtfPercentage: number; ivaPercentage: number };
  let orderA: { order: OrderDto; table: TableDto; product: { id: number } };
  let orderB: { order: OrderDto; table: TableDto };
  let adminShiftId = 0;
  let invoiceAId = 0;

  beforeAll(async () => {
    await login('admin', 'admin123');
    await closeActiveShiftIfAny();
    const cfg = await getSystemConfig();
    config = {
      exchangeRate: cfg.exchangeRate,
      igtfPercentage: cfg.igtfPercentage,
      ivaPercentage: cfg.ivaPercentage,
    };
    orderA = await createBillableOrder(2, 3);
    orderB = await createSentOrder();
  }, 60_000);

  afterAll(async () => {
    await login('admin', 'admin123');
    await closeActiveShiftIfAny();
  }, 30_000);

  it('generatePrebill → 201 con forma exacta (igtfAmount 0, totales server-side, FC informativos)', async () => {
    const res = await fetch(`http://localhost:8080/api/orders/${orderA.order.id}/prebill`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${getToken() ?? ''}` },
    });
    expect(res.status).toBe(201);
    const prebill = (await res.json()) as PrebillDto;
    expect(prebill.orderId).toBe(orderA.order.id);
    expect(prebill.status).toBe('PREBILL');
    expect(prebill.igtfAmount).toBeCloseTo(0, 2);
    expect(prebill.igtfRate).toBeCloseTo(config.igtfPercentage, 2);
    expect(prebill.subtotal).toBeCloseTo(30, 2);
    expect(prebill.taxAmount).toBeCloseTo((prebill.subtotal * prebill.taxRate) / 100, 2);
    expect(prebill.totalAmount).toBeCloseTo(prebill.subtotal + prebill.taxAmount, 2);
    expect(prebill.exchangeRate).toBeCloseTo(config.exchangeRate, 2);
    expect(prebill.subtotalFc).toBeCloseTo(prebill.subtotal / prebill.exchangeRate, 1);
    expect(prebill.taxAmountFc).toBeCloseTo(prebill.taxAmount / prebill.exchangeRate, 1);
    expect(prebill.totalAmountFc).toBeCloseTo(prebill.totalAmount / prebill.exchangeRate, 1);
    expect(prebill.items).toHaveLength(1);
    expect(prebill.items[0]?.quantity).toBe(3);
    expect(prebill.items[0]?.lineTotal).toBeCloseTo(30, 2);
    expect(prebill.company.companyName.length).toBeGreaterThan(0);
    // La mesa pasa a TO_BILL (custodia de la transición delegada).
    const table = await getTable(orderA.table.id);
    expect(table.status).toBe('TO_BILL');
  }, 30_000);

  it('generatePrebill repetido → 200 (idempotente)', async () => {
    const res = await fetch(`http://localhost:8080/api/orders/${orderA.order.id}/prebill`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${getToken() ?? ''}` },
    });
    expect(res.status).toBe(200);
    const prebill = (await res.json()) as PrebillDto;
    expect(prebill.orderId).toBe(orderA.order.id);
  }, 30_000);

  it('cobro SIN turno abierto → 409 "No tiene un turno de caja abierto"', async () => {
    await login('admin', 'admin123'); // sin turno (cerrado en beforeAll)
    const error = await expectApiError(
      collectPayment(orderA.order.id, {
        payments: [{ paymentMethod: 'CASH_LCU', amountPaidLcu: 100 }],
      }),
    );
    expect(error.status).toBe(409);
    expect(error.message).toBe('No tiene un turno de caja abierto');
  }, 30_000);

  it('cobro mixto CASH_FC + Pago Móvil con vuelto LCU → 201 con factura sellada por el servidor', async () => {
    const res = await fetch('http://localhost:8080/api/cash-shifts', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${getToken() ?? ''}` },
      body: JSON.stringify({}),
    });
    expect(res.status).toBe(201);
    const shift = (await res.json()) as CashShiftDto;
    adminShiftId = shift.id;

    const prebill = await generatePrebill(orderA.order.id);
    const rate = (await getSystemConfig()).exchangeRate;
    const prebillTotal = Number((prebill.subtotal + prebill.taxAmount).toFixed(2));
    // Parte del total en divisas (30 %) convertida a FC; el resto en Pago Móvil.
    const cashFc = Math.max(0.01, Math.round(((prebillTotal * 0.3) / rate) * 100) / 100);
    // IGTF esperado con redondeo HALF_UP a 2 decimales, igual que el servidor (§6.2):
    // un piso truncaría el tercer decimal ≥ 5 y haría fallar la aserción sin bug real.
    const igtfRaw = cashFc * rate * (config.igtfPercentage / 100);
    const igtfExpected = Math.round((igtfRaw + Number.EPSILON) * 100) / 100;
    // Cobertura exacta del total de la precuenta + IGTF ⇒ vuelto LCU = IGTF.
    const mobileAmount = Number((prebillTotal - cashFc * rate + igtfExpected).toFixed(2));
    expect(mobileAmount).toBeGreaterThan(0);

    const invoice = await collectPayment(orderA.order.id, {
      payments: [
        { paymentMethod: 'CASH_FC', amountPaidFc: cashFc },
        {
          paymentMethod: 'MOBILE_PAYMENT',
          amountPaidLcu: mobileAmount,
          referenceNumber: `REF-${Date.now()}`,
        },
      ],
      changeCurrency: 'LCU',
    });
    invoiceAId = invoice.id;
    expect(invoice.sequentialNumber).toMatch(/^FAC-\d{6}$/);
    expect(invoice.cashShiftId).toBe(adminShiftId);
    expect(invoice.orderId).toBe(orderA.order.id);
    expect(invoice.details).toHaveLength(1);
    expect(invoice.payments).toHaveLength(2);
    expect(invoice.payments.every((p) => p.paymentMethodLabel.length > 0)).toBe(true);
    const electronic = invoice.payments.find((p) => p.paymentMethod === 'MOBILE_PAYMENT');
    expect(electronic?.referenceNumber).toBeTruthy();
    expect(electronic?.changeGivenLcu ?? 0).toBeCloseTo(0, 2);
    expect(electronic?.changeGivenFc ?? 0).toBeCloseTo(0, 2);
    const cashFcPayment = invoice.payments.find((p) => p.paymentMethod === 'CASH_FC');
    expect(cashFcPayment?.amountPaidFc ?? 0).toBeCloseTo(cashFc, 2);
    // Vuelto en LCU sobre el último efectivo (CASH_FC) = IGTF cobrado aparte.
    expect(cashFcPayment?.changeGivenLcu ?? 0).toBeCloseTo(igtfExpected, 2);
    expect(cashFcPayment?.changeGivenFc ?? 0).toBeCloseTo(0, 2);
    // El IGTF va aparte del total de la precuenta pero SÍ dentro del total de la factura.
    expect(invoice.totalAmount).toBeCloseTo(invoice.subtotal + invoice.taxAmount + invoice.igtfAmount, 2);
    expect(invoice.igtfAmount).toBeCloseTo(igtfExpected, 1);
    expect(invoice.exchangeRate).toBeCloseTo(rate, 2);
    expect(invoice.voided).toBe(false);
  }, 60_000);

  it('la mesa queda liberada automáticamente tras el cobro (PAID → AVAILABLE)', async () => {
    const table = await getTable(orderA.table.id);
    expect(table.status).toBe('AVAILABLE');
    expect(table.activeOrderId).toBeNull();
  }, 30_000);

  it('listInvoices por orderId y por cashShiftId incluyen la factura; getInvoice devuelve el detalle', async () => {
    const byOrder = await listInvoices({ orderId: orderA.order.id });
    expect(byOrder.some((i) => i.id === invoiceAId)).toBe(true);
    const byShift = await listInvoices({ cashShiftId: adminShiftId });
    expect(byShift.some((i) => i.id === invoiceAId)).toBe(true);
    const detail = await getInvoice(invoiceAId);
    expect(detail.id).toBe(invoiceAId);
    expect(detail.details).toHaveLength(1);
    expect(detail.payments).toHaveLength(2);
    expect(detail.sequentialNumber).toMatch(/^FAC-\d{6}$/);
  }, 30_000);

  it('cobro de comanda no PREBILL → 409 con el literal del contrato', async () => {
    const error = await expectApiError(
      collectPayment(orderB.order.id, {
        payments: [{ paymentMethod: 'CASH_LCU', amountPaidLcu: 100 }],
      }),
    );
    expect(error.status).toBe(409);
    expect(error.message).toBe('La comanda debe estar en estado PREBILL antes del cobro');
  }, 30_000);

  it('vuelto imposible: efectivo insuficiente → 409 "El monto pagado no cubre el total adeudado"', async () => {
    const orderC = await createBillableOrder(2, 1);
    await generatePrebill(orderC.order.id);
    const error = await expectApiError(
      collectPayment(orderC.order.id, {
        payments: [{ paymentMethod: 'CASH_LCU', amountPaidLcu: 5 }],
      }),
    );
    expect(error.status).toBe(409);
    expect(error.message).toBe('El monto pagado no cubre el total adeudado');
  }, 60_000);
});
