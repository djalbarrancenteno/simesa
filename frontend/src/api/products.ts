import { apiRequest } from './http';
import type {
  CreateProductSimpleRequest,
  ProductCompositeDto,
  ProductSimpleDto,
} from './types';

export interface ProductFilters {
  categoryId?: number;
  isComposite?: boolean;
  destinationArea?: string;
  isActive?: boolean;
  available?: boolean;
}

function buildQuery(filters: ProductFilters): string {
  const params = new URLSearchParams();
  if (filters.categoryId !== undefined) params.append('categoryId', String(filters.categoryId));
  if (filters.isComposite !== undefined) params.append('isComposite', String(filters.isComposite));
  if (filters.destinationArea !== undefined) params.append('destinationArea', filters.destinationArea);
  if (filters.isActive !== undefined) params.append('isActive', String(filters.isActive));
  if (filters.available !== undefined) params.append('available', String(filters.available));
  const query = params.toString();
  return query.length > 0 ? `?${query}` : '';
}

/** GET /api/products — catálogo completo con disponibilidad dinámica. */
export function listProducts(filters: ProductFilters = {}): Promise<(ProductSimpleDto | ProductCompositeDto)[]> {
  return apiRequest<(ProductSimpleDto | ProductCompositeDto)[]>(`/products${buildQuery(filters)}`);
}

/** GET /api/products?isComposite=false — productos de venta directa. */
export function listProductsSimple(filters: ProductFilters = {}): Promise<ProductSimpleDto[]> {
  return listProducts({ ...filters, isComposite: false }) as Promise<ProductSimpleDto[]>;
}

/** GET /api/products?isComposite=true — productos compuestos (recetas). */
export function listProductsComposite(filters: ProductFilters = {}): Promise<ProductCompositeDto[]> {
  return listProducts({ ...filters, isComposite: true }) as Promise<ProductCompositeDto[]>;
}

/** POST /api/products — registra un producto (simple o compuesto). */
export function createProduct(input: CreateProductSimpleRequest): Promise<ProductSimpleDto | ProductCompositeDto> {
  return apiRequest<ProductSimpleDto | ProductCompositeDto>('/products', { method: 'POST', body: input });
}

/** PUT /api/products/{id} — modifica un producto (simple o compuesto). */
export function updateProduct(
  id: number,
  input: CreateProductSimpleRequest,
): Promise<ProductSimpleDto | ProductCompositeDto> {
  return apiRequest<ProductSimpleDto | ProductCompositeDto>(`/products/${id}`, { method: 'PUT', body: input });
}

/** DELETE /api/products/{id} — desactiva un producto (baja lógica). */
export function deactivateProduct(id: number): Promise<void> {
  return apiRequest<void>(`/products/${id}`, { method: 'DELETE' });
}
