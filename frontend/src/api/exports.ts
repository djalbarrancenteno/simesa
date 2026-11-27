import { apiFetchRaw } from './http';
import { buildFilterParams } from './reports';
import type { ExportDataset, ExportFileDto, ExportFormat, ReportFilters } from './types';

/** Prefijos de filename por dataset (el backend los fija en Content-Disposition). */
const DATASET_FILE_PREFIX: Record<ExportDataset, string> = {
  sales: 'ventas',
  purchases: 'compras',
  voids: 'anulaciones',
};

/** Extrae `filename="..."` de la cabecera Content-Disposition. */
function parseContentDispositionFilename(header: string | null): string | null {
  if (header === null) return null;
  const match = /filename="([^"]+)"/i.exec(header);
  return match !== null ? match[1] : null;
}

/**
 * Respaldo SOLO si la cabecera no es legible (p. ej. CORS cross-origin sin
 * expose): mismo patrón `<dataset-es>_<UTCyyyyMMdd_HHmmss>.<ext>` del backend.
 */
function fallbackFilename(dataset: ExportDataset, format: ExportFormat): string {
  const now = new Date();
  const pad = (value: number): string => String(value).padStart(2, '0');
  const stamp =
    `${now.getUTCFullYear()}${pad(now.getUTCMonth() + 1)}${pad(now.getUTCDate())}` +
    `_${pad(now.getUTCHours())}${pad(now.getUTCMinutes())}${pad(now.getUTCSeconds())}`;
  return `${DATASET_FILE_PREFIX[dataset]}_${stamp}.${format}`;
}

/**
 * GET /exports/{dataset} — admin (RF-33): descarga el archivo como Blob usando
 * el nombre exacto de la cabecera Content-Disposition (§9.2.5: no se
 * reconstruye el nombre cuando la cabecera está disponible).
 */
export async function exportDataset(
  dataset: ExportDataset,
  format: ExportFormat,
  filters: ReportFilters = {},
): Promise<ExportFileDto> {
  const params = buildFilterParams(filters);
  params.set('format', format);
  const query = params.toString();
  const response = await apiFetchRaw(`/exports/${dataset}${query.length > 0 ? `?${query}` : ''}`);
  const blob = await response.blob();
  return {
    blob,
    filename:
      parseContentDispositionFilename(response.headers.get('Content-Disposition')) ??
      fallbackFilename(dataset, format),
    contentType: response.headers.get('Content-Type') ?? '',
  };
}

/** Descarga nativa del navegador con el filename del servidor (sin librerías). */
export function downloadExportFile(file: ExportFileDto): void {
  const url = URL.createObjectURL(file.blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = file.filename;
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}
