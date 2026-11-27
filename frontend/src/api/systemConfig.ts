import { apiRequest } from './http';
import type { SystemConfigDto, SystemConfigRequest } from './types';

/** GET /system-config — parámetros vigentes para todo rol autenticado (solo lectura). */
export function getSystemConfig(): Promise<SystemConfigDto> {
  return apiRequest<SystemConfigDto>('/system-config');
}

/** PUT /system-config — solo admin; fila única id=1. Las facturas ya emitidas NO se recalculan. */
export function updateSystemConfig(input: SystemConfigRequest): Promise<SystemConfigDto> {
  return apiRequest<SystemConfigDto>('/system-config', { method: 'PUT', body: input });
}
