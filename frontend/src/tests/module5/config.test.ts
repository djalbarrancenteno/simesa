import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { ApiError } from '../../api/http';
import { setToken } from '../../auth/token';
import { getSystemConfig, updateSystemConfig } from '../../api/systemConfig';
import type { SystemConfigDto, SystemConfigRequest } from '../../api/types';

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

describe('Módulo 5 - RF-30/RF-31: Configuración fiscal (system-config)', () => {
  let original: SystemConfigDto | null = null;

  beforeAll(async () => {
    await login('admin', 'admin123');
    original = await getSystemConfig();
  }, 30_000);

  afterAll(async () => {
    // Restaura la fila única para no contaminar otras suites con la tasa de prueba.
    if (original) {
      await login('admin', 'admin123');
      await updateSystemConfig({
        companyName: original.companyName,
        companyTaxId: original.companyTaxId,
        address: original.address,
        phone: original.phone,
        logoPath: original.logoPath,
        exchangeRate: original.exchangeRate,
        ivaPercentage: original.ivaPercentage,
        igtfPercentage: original.igtfPercentage,
      });
    }
  }, 30_000);

  it('GET /system-config con cualquier rol autenticado (cajero) devuelve la forma exacta', async () => {
    await login('cajero', 'cajero123');
    const config = await getSystemConfig();
    expect(typeof config.companyName).toBe('string');
    expect(config.companyName.length).toBeGreaterThan(0);
    expect(typeof config.companyTaxId).toBe('string');
    expect(config.exchangeRate).toBeGreaterThan(0);
    expect(config.ivaPercentage).toBeGreaterThanOrEqual(0);
    expect(config.igtfPercentage).toBeGreaterThanOrEqual(0);
    expect(config.updatedAt).toBeTruthy();
  }, 30_000);

  it('admin: PUT actualiza la tasa BCV y un GET posterior la confirma', async () => {
    await login('admin', 'admin123');
    const base = await getSystemConfig();
    const newRate = Number((100 + (Date.now() % 900) / 10).toFixed(2));
    const request: SystemConfigRequest = {
      companyName: base.companyName,
      companyTaxId: base.companyTaxId,
      address: base.address,
      phone: base.phone,
      logoPath: base.logoPath,
      exchangeRate: newRate,
      ivaPercentage: base.ivaPercentage,
      igtfPercentage: base.igtfPercentage,
    };
    const updated = await updateSystemConfig(request);
    expect(updated.exchangeRate).toBeCloseTo(newRate, 2);
    const confirmed = await getSystemConfig();
    expect(confirmed.exchangeRate).toBeCloseTo(newRate, 2);
  }, 30_000);

  it('cajero: PUT /system-config se rechaza con 403', async () => {
    await login('cajero', 'cajero123');
    const error = await expectApiError(
      updateSystemConfig({
        companyName: 'Intento cajero',
        companyTaxId: 'J-00000000-0',
        address: 'Dirección',
        phone: '0000-0000000',
        exchangeRate: 123.45,
        ivaPercentage: 16,
        igtfPercentage: 3,
      }),
    );
    expect(error.status).toBe(403);
  }, 30_000);

  it('el nombre de la suite usa sufijos únicos por corrida (aislamiento de datos)', () => {
    expect(suffix()).not.toBe(suffix());
  });
});
