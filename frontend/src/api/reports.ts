import { apiRequest } from './http';
import type { CashBalanceReportDto, OperationsReportDto, ReportFilters } from './types';

/** Construye los query params de filtros omitiendo valores ausentes o vacíos. */
export function buildFilterParams(filters: ReportFilters = {}): URLSearchParams {
  const params = new URLSearchParams();
  if (filters.from !== undefined && filters.from !== '') params.set('from', filters.from);
  if (filters.to !== undefined && filters.to !== '') params.set('to', filters.to);
  if (filters.userId !== undefined) params.set('userId', String(filters.userId));
  if (filters.cashShiftId !== undefined) params.set('cashShiftId', String(filters.cashShiftId));
  return params;
}

/** Query string con `?` inicial o cadena vacía si no hay filtros. */
export function buildReportQuery(filters: ReportFilters = {}): string {
  const query = buildFilterParams(filters).toString();
  return query.length > 0 ? `?${query}` : '';
}

/** GET /reports/cash-balance — admin (RF-32): balance por turno + totales consolidados. */
export function getCashBalanceReport(filters: ReportFilters = {}): Promise<CashBalanceReportDto> {
  return apiRequest<CashBalanceReportDto>(`/reports/cash-balance${buildReportQuery(filters)}`);
}

/** GET /reports/operations — admin (RF-32): ventas, anulaciones, pagos por método y compras. */
export function getOperationsReport(filters: ReportFilters = {}): Promise<OperationsReportDto> {
  return apiRequest<OperationsReportDto>(`/reports/operations${buildReportQuery(filters)}`);
}
