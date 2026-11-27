import { beforeAll, describe, expect, it } from 'vitest';
import { ApiError, apiFetchRaw } from '../../api/http';
import { setToken } from '../../auth/token';
import { createUser } from '../../api/users';
import { exportDataset } from '../../api/exports';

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

async function expectApiError<T>(promise: Promise<T>): Promise<ApiError> {
  try {
    await promise;
  } catch (error) {
    if (error instanceof ApiError) return error;
    throw error;
  }
  throw new Error('Se esperaba un rechazo de la API');
}

beforeAll(async () => {
  await login('admin', 'admin123');
}, 30_000);

describe('Módulo 6 - RF-33: Exportación CSV', () => {
  it('ventas CSV: BOM UTF-8, cabeceras en español, CRLF y filename ventas_*.csv', async () => {
    await login('admin', 'admin123');
    const file = await exportDataset('sales', 'csv');
    expect(file.contentType).toContain('text/csv');
    expect(file.filename).toMatch(/^ventas_\d{8}_\d{6}\.csv$/);
    const bytes = new Uint8Array(await file.blob.arrayBuffer());
    expect(bytes.length).toBeGreaterThan(3);
    expect([bytes[0], bytes[1], bytes[2]]).toEqual([0xef, 0xbb, 0xbf]);
    const text = new TextDecoder('utf-8').decode(bytes).replace(/^\uFEFF/, '');
    const firstLine = text.split('\r\n')[0] ?? '';
    expect(firstLine).toContain('Correlativo');
    expect(firstLine).toContain('FechaEmision');
    expect(text.includes('\r\n')).toBe(true);
  }, 30_000);

  it('ventas XLSX: ZIP válido (magic PK) y filename ventas_*.xlsx', async () => {
    await login('admin', 'admin123');
    const file = await exportDataset('sales', 'xlsx');
    expect(file.contentType).toContain('spreadsheetml');
    expect(file.filename).toMatch(/^ventas_\d{8}_\d{6}\.xlsx$/);
    const bytes = new Uint8Array(await file.blob.arrayBuffer());
    expect(bytes[0]).toBe(0x50);
    expect(bytes[1]).toBe(0x4b);
  }, 30_000);

  it('compras y anulaciones: filenames en español con rango válido', async () => {
    await login('admin', 'admin123');
    const purchases = await exportDataset('purchases', 'csv', { from: '2026-01-01' });
    expect(purchases.filename).toMatch(/^compras_\d{8}_\d{6}\.csv$/);
    const voids = await exportDataset('voids', 'csv');
    expect(voids.filename).toMatch(/^anulaciones_\d{8}_\d{6}\.csv$/);
  }, 30_000);

  it('dataset inválido: 400 "El tipo de exportación debe ser sales, purchases o voids"', async () => {
    await login('admin', 'admin123');
    const error = await expectApiError(apiFetchRaw('/exports/noexiste?format=csv'));
    expect(error.status).toBe(400);
    expect(error.message).toBe('El tipo de exportación debe ser sales, purchases o voids');
  }, 30_000);

  it('formato inválido: 400 "El formato de exportación debe ser csv o xlsx"', async () => {
    await login('admin', 'admin123');
    const error = await expectApiError(apiFetchRaw('/exports/sales?format=pdf'));
    expect(error.status).toBe(400);
    expect(error.message).toBe('El formato de exportación debe ser csv o xlsx');
  }, 30_000);

  it('from > to: 400 "El rango de fechas no es válido"', async () => {
    await login('admin', 'admin123');
    const error = await expectApiError(
      exportDataset('sales', 'csv', { from: '2026-02-01', to: '2026-01-01' }),
    );
    expect(error.status).toBe(400);
    expect(error.message).toBe('El rango de fechas no es válido');
  }, 30_000);

  it('cajero: 403 en exportaciones', async () => {
    const username = `cajerom6${Date.now()}`;
    await login('admin', 'admin123');
    await createUser({
      username,
      password: 'cajero123',
      fullName: 'Cajero M6 Exports',
      role: 'cashier',
    });
    await login(username, 'cajero123');
    const error = await expectApiError(exportDataset('sales', 'csv'));
    expect(error.status).toBe(403);
  }, 30_000);
});
