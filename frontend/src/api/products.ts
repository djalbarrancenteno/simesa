import { apiRequest } from './http';
import type {
  ProductSimpleDto,
  ProductCompositeDto,
  CreateProductSimpleRequest,
  CreateRecipeRequest,
  RecipeLineDto,
} from './types';

/** GET /api/products/simple — listar productos simples de venta directa. */
export function listProductsSimple(
  categoryId?: number,
  isComposite?: boolean,
  destinationArea?: string,
  isActive?: boolean,
  available?: boolean
): Promise<ProductSimpleDto[]> {
  const params: URLSearchParams = new URLSearchParams();
  if (categoryId !== undefined) params.append('categoryId', String(categoryId));
  if (isComposite !== undefined) params.append('isComposite', String(isComposite));
  if (destinationArea !== undefined) params.append('destinationArea', destinationArea);
  if (isActive !== undefined) params.append('isActive', String(isActive));
  if (available !== undefined) params.append('available', String(available));
  const path = `/products/simple?${params.toString()}`;
  return apiRequest<ProductSimpleDto[]>(path);
}

/** GET /api/products/compuesto — listar productos compuestos (con recetas). */
export function listProductsComposite(
  categoryId?: number,
  isComposite?: boolean,
  destinationArea?: string,
  isActive?: boolean
): Promise<ProductCompositeDto[]> {
  const params = new URLSearchParams();
  if (categoryId !== undefined) params.append('categoryId', String(categoryId));
  if (isComposite !== undefined) params.append('isComposite', String(isComposite));
  if (destinationArea !== undefined) params.append('destinationArea', destinationArea);
  if (isActive !== undefined) params.append('isActive', String(isActive));
  const path = `/products/compuesto?${params.toString()}`;
  return apiRequest<ProductCompositeDto[]>(path);
}

/** POST /api/products/simple — registrar producto simple de venta directa. */
export function createProductSimple(input: CreateProductSimpleRequest): Promise<ProductSimpleDto> {
  return apiRequest<ProductSimpleDto>('/products/simple', { method: 'POST', body: input });
}

/** PUT /api/products/{id} — modificar producto (simple o compuesto). */
export function updateProduct(id: number, isComposite: boolean, input: CreateProductSimpleRequest): Promise<ProductSimpleDto | ProductCompositeDto> {
  const path = isComposite ? `/products/composite/${id}` : `/products/simple/${id}`;
  return apiRequest<ProductSimpleDto | ProductCompositeDto>(path, { method: 'PUT', body: input });
}

/** GET /api/recipes — listar todas las líneas de receta. */
export function listRecipes(): Promise<RecipeLineDto[]> {
  return apiRequest<RecipeLineDto[]>('/recipes');
}

/** POST /api/recipes — agregar nueva línea de receta. */
export function createRecipe(input: CreateRecipeRequest): Promise<RecipeLineDto> {
  return apiRequest<RecipeLineDto>('/recipes', { method: 'POST', body: input });
}

/** DELETE /api/recipes/{id} — eliminar línea de receta. */
export function deleteRecipe(id: number): Promise<void> {
  return apiRequest<void>(`/recipes/${id}`, { method: 'DELETE' });
}