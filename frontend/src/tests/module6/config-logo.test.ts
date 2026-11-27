import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { ApiError } from '../../api/http';
import { setToken } from '../../auth/token';
import { createUser } from '../../api/users';
import { getLogoBlob, getSystemConfig, updateSystemConfig, uploadLogo } from '../../api/systemConfig';
import type { SystemConfigDto } from '../../api/types';

const suffix = (): string => `${Date.now()}-${Math.floor(Math.random() * 1_000_000)}`;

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

/** PNG mínimo (firma + inicio de IHDR); al backend solo le importan extensión y tamaño. */
function tinyImageBytes(): Uint8Array<ArrayBuffer> {
  return new Uint8Array([
    0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00, 0x00, 0x00, 0x0d, 0x49, 0x48, 0x44, 0x52,
  ]);
}

let original: SystemConfigDto | null = null;

beforeAll(async () => {
  await login('admin', 'admin123');
  original = await getSystemConfig();
}, 30_000);

afterAll(async () => {
  // Restaura la fila única (incluido logoPath) para no contaminar otras suites.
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

describe('Módulo 6 - RF-30/RF-31: Parametrización y logotipo (system-config)', () => {
  it('admin: PUT actualiza tasa/alícuotas y GET lo confirma', async () => {
    await login('admin', 'admin123');
    const base = await getSystemConfig();
    const newIva = Number(((Date.now() % 100) / 10).toFixed(2));
    const updated = await updateSystemConfig({
      companyName: base.companyName,
      companyTaxId: base.companyTaxId,
      address: base.address,
      phone: base.phone,
      logoPath: base.logoPath,
      exchangeRate: base.exchangeRate,
      ivaPercentage: newIva,
      igtfPercentage: base.igtfPercentage,
    });
    expect(updated.ivaPercentage).toBeCloseTo(newIva, 2);
    const confirmed = await getSystemConfig();
    expect(confirmed.ivaPercentage).toBeCloseTo(newIva, 2);
  }, 30_000);

  it('admin: subida PNG devuelve logoPath canónico y GET descarga image/png', async () => {
    await login('admin', 'admin123');
    const updated = await uploadLogo(
      new Blob([tinyImageBytes()], { type: 'image/png' }),
      `logo-${suffix()}.png`,
    );
    expect(updated.logoPath).toBe('/api/system-config/logo');
    const logo = await getLogoBlob();
    expect(logo.contentType).toBe('image/png');
    expect(logo.blob.size).toBe(tinyImageBytes().length);
  }, 30_000);

  it('admin: subida JPG actualiza el logo y el Content-Type pasa a image/jpeg', async () => {
    await login('admin', 'admin123');
    await uploadLogo(new Blob([tinyImageBytes()], { type: 'image/jpeg' }), `logo-${suffix()}.jpg`);
    const logo = await getLogoBlob();
    expect(logo.contentType).toBe('image/jpeg');
  }, 30_000);

  it('extensión inválida: 400 "El logotipo debe ser un archivo PNG o JPG"', async () => {
    await login('admin', 'admin123');
    const error = await expectApiError(
      uploadLogo(new Blob([tinyImageBytes()], { type: 'image/svg+xml' }), `logo-${suffix()}.svg`),
    );
    expect(error.status).toBe(400);
    expect(error.message).toBe('El logotipo debe ser un archivo PNG o JPG');
  }, 30_000);

  it('cajero: POST /logo se rechaza con 403 (solo admin)', async () => {
    const username = `cajerom6${Date.now()}`;
    await login('admin', 'admin123');
    await createUser({
      username,
      password: 'cajero123',
      fullName: 'Cajero M6 Logo',
      role: 'cashier',
    });
    await login(username, 'cajero123');
    const error = await expectApiError(
      uploadLogo(new Blob([tinyImageBytes()], { type: 'image/png' }), `logo-${suffix()}.png`),
    );
    expect(error.status).toBe(403);
  }, 30_000);

  it('cajero: GET /system-config/logo es accesible para todo rol autenticado', async () => {
    await login('admin', 'admin123');
    await uploadLogo(new Blob([tinyImageBytes()], { type: 'image/png' }), `logo-${suffix()}.png`);
    const username = `cajerom6${Date.now()}`;
    await login('admin', 'admin123');
    await createUser({
      username,
      password: 'cajero123',
      fullName: 'Cajero M6 Logo Get',
      role: 'cashier',
    });
    await login(username, 'cajero123');
    const logo = await getLogoBlob();
    expect(logo.blob.size).toBeGreaterThan(0);
  }, 30_000);
});
