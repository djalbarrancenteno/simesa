import { apiFetchRaw, apiRequest } from './http';
import type { SystemConfigDto, SystemConfigRequest } from './types';

/** GET /system-config — parámetros vigentes para todo rol autenticado (solo lectura). */
export function getSystemConfig(): Promise<SystemConfigDto> {
  return apiRequest<SystemConfigDto>('/system-config');
}

/** PUT /system-config — solo admin; fila única id=1. Las facturas ya emitidas NO se recalculan. */
export function updateSystemConfig(input: SystemConfigRequest): Promise<SystemConfigDto> {
  return apiRequest<SystemConfigDto>('/system-config', { method: 'PUT', body: input });
}

/** Logotipo descargado por GET /system-config/logo (bytes crudos con su Content-Type). */
export interface LogoBlob {
  blob: Blob;
  contentType: string;
}

/**
 * POST /system-config/logo — solo admin (RF-30): multipart/form-data con la
 * part `file` (PNG/JPG ≤ 2 MB). Fija el logoPath canónico y devuelve la
 * configuración. El Content-Type lo establece el navegador (boundary del
 * multipart): NUNCA se envía JSON ni el logo en base64 (§9.3 del contrato).
 */
export async function uploadLogo(file: Blob, filename: string): Promise<SystemConfigDto> {
  const formData = new FormData();
  formData.append('file', file, filename);
  const response = await apiFetchRaw('/system-config/logo', { method: 'POST', body: formData });
  return (await response.json()) as SystemConfigDto;
}

/**
 * GET /system-config/logo — todo rol autenticado: bytes de la imagen con su
 * Content-Type (`image/png` | `image/jpeg`). Responde 404 "El logotipo no está
 * configurado" como `ApiError` cuando no existe.
 */
export async function getLogoBlob(): Promise<LogoBlob> {
  const response = await apiFetchRaw('/system-config/logo');
  return {
    blob: await response.blob(),
    contentType: response.headers.get('Content-Type') ?? '',
  };
}
