import { beforeAll, describe, expect, it } from 'vitest';
import { ApiError } from '../../api/http';
import { setToken } from '../../auth/token';
import { createUser } from '../../api/users';
import { getCashBalanceReport, getOperationsReport } from '../../api/reports';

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

let cashierUsername = '';

beforeAll(async () => {
  await login('admin', 'admin123');
  // Usuario cajero propio de esta suite (aislamiento por Date.now(), §3 del contrato).
  cashierUsername = `cajerom6${Date.now()}`;
  await createUser({
    username: cashierUsername,
    password: 'cajero123',
    fullName: 'Cajero M6 Reportes',
    role: 'cashier',
  });
}, 30_000);

describe('Módulo 6 - RF-32: Balance de caja consolidado (GET /reports/cash-balance)', () => {
  it('admin sin filtros: forma exacta camelCase con totals y shifts', async () => {
    await login('admin', 'admin123');
    const report = await getCashBalanceReport();
    expect(typeof report.shiftsCount).toBe('number');
    expect(Array.isArray(report.shifts)).toBe(true);
    expect(report.shifts.length).toBe(report.shiftsCount);
    expect(typeof report.totals.invoicesCount).toBe('number');
    expect(
      report.totals.finalCountedCashLcu === null || typeof report.totals.finalCountedCashLcu === 'number',
    ).toBe(true);
    expect(
      report.totals.differenceLcu === null || typeof report.totals.differenceLcu === 'number',
    ).toBe(true);
    for (const shift of report.shifts) {
      expect(shift.status === 'OPEN' || shift.status === 'CLOSED').toBe(true);
      expect(typeof shift.statusLabel).toBe('string');
      expect(typeof shift.cashierName).toBe('string');
      expect(shift.summary.totalInvoicedLcu).toBeGreaterThanOrEqual(0);
      expect(typeof shift.summary.expectedCashLcu).toBe('number');
    }
  }, 30_000);

  it('admin con rango válido: from/to inclusivos se devuelven tal cual', async () => {
    await login('admin', 'admin123');
    const to = new Date().toISOString().slice(0, 10);
    const report = await getCashBalanceReport({ from: '2026-01-01', to });
    expect(report.from).toBe('2026-01-01');
    expect(typeof report.to).toBe('string');
    expect(Array.isArray(report.shifts)).toBe(true);
  }, 30_000);

  it('admin con from > to: 400 "El rango de fechas no es válido"', async () => {
    await login('admin', 'admin123');
    const error = await expectApiError(getCashBalanceReport({ from: '2026-02-01', to: '2026-01-01' }));
    expect(error.status).toBe(400);
    expect(error.message).toBe('El rango de fechas no es válido');
  }, 30_000);

  it('admin con cashShiftId inexistente: 404 "Turno de caja no encontrado"', async () => {
    await login('admin', 'admin123');
    const error = await expectApiError(getCashBalanceReport({ cashShiftId: 2_000_000_000 }));
    expect(error.status).toBe(404);
    expect(error.message).toBe('Turno de caja no encontrado');
  }, 30_000);
});

describe('Módulo 6 - RF-32: Reporte operativo (GET /reports/operations)', () => {
  it('admin sin filtros: forma exacta sales/voids/paymentsByMethod/purchases', async () => {
    await login('admin', 'admin123');
    const report = await getOperationsReport();
    expect(typeof report.sales.invoicesCount).toBe('number');
    expect(typeof report.sales.totalLcu).toBe('number');
    expect(typeof report.voids.voidedInvoicesCount).toBe('number');
    expect(typeof report.voids.reintegratedCount).toBe('number');
    expect(typeof report.voids.wasteCount).toBe('number');
    expect(Array.isArray(report.paymentsByMethod)).toBe(true);
    for (const row of report.paymentsByMethod) {
      expect(typeof row.paymentMethodLabel).toBe('string');
      expect(row.transactionsCount).toBeGreaterThan(0);
    }
    expect(typeof report.purchases.invoicesCount).toBe('number');
    expect(typeof report.purchases.totalLcu).toBe('number');
  }, 30_000);

  it('admin con from > to: 400 "El rango de fechas no es válido"', async () => {
    await login('admin', 'admin123');
    const error = await expectApiError(getOperationsReport({ from: '2026-02-01', to: '2026-01-01' }));
    expect(error.status).toBe(400);
    expect(error.message).toBe('El rango de fechas no es válido');
  }, 30_000);

  it('cajero creado con Date.now(): 403 en ambos reportes', async () => {
    await login(cashierUsername, 'cajero123');
    const e1 = await expectApiError(getCashBalanceReport());
    expect(e1.status).toBe(403);
    const e2 = await expectApiError(getOperationsReport());
    expect(e2.status).toBe(403);
  }, 30_000);
});
