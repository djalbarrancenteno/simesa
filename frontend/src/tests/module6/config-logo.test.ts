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

/**
 * PNG mínimo (firma + inicio de IHDR). Tras el hardening H-03 (Fase 7.1 §5.2)
 * el backend valida el formato por MAGIC BYTES del contenido: el nombre del
 * archivo y el Content-Type del multipart son irrelevantes.
 */
function tinyImageBytes(): Uint8Array<ArrayBuffer> {
  return new Uint8Array([
    0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00, 0x00, 0x00, 0x0d, 0x49, 0x48, 0x44, 0x52,
  ]);
}

/** JPEG mínimo (firma FF D8 FF); el Content-Type servido deriva de estos magic bytes (H-03). */
function jpegImageBytes(): Uint8Array<ArrayBuffer> {
  return new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0x4a, 0x46, 0x49, 0x46]);
}

/** Contenido que NO corresponde a PNG/JPG/WEBP: el backend H-03 lo rechaza por magic bytes. */
function invalidImageBytes(): Uint8Array<ArrayBuffer> {
  return new Uint8Array(Array.from('<svg xmlns="http://www.w3.org/2000/svg"></svg>', (c) => c.charCodeAt(0)));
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

  it('admin: subida JPG (magic bytes FF D8 FF) actualiza el logo y el Content-Type pasa a image/jpeg', async () => {
    await login('admin', 'admin123');
    // H-03: el formato lo decide el contenido; los magic bytes JPEG determinan image/jpeg.
    await uploadLogo(new Blob([jpegImageBytes()], { type: 'image/jpeg' }), `logo-${suffix()}.jpg`);
    const logo = await getLogoBlob();
    expect(logo.contentType).toBe('image/jpeg');
  }, 30_000);

  it('contenido inválido por magic bytes: 400 "El archivo debe ser una imagen PNG, JPG o WEBP válida"', async () => {
    await login('admin', 'admin123');
    // H-03: el contenido manda sobre el nombre; un SVG rechazado aunque la
    // extensión sea .svg es solo un caso particular: lo decisivo son los bytes.
    const error = await expectApiError(
      uploadLogo(new Blob([invalidImageBytes()], { type: 'image/svg+xml' }), `logo-${suffix()}.svg`),
    );
    expect(error.status).toBe(400);
    expect(error.message).toBe('El archivo debe ser una imagen PNG, JPG o WEBP válida');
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
