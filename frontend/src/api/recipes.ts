import { apiRequest } from './http';
import type { CreateRecipeRequest, RecipeLineDto } from './types';

/** GET /api/recipes — todas las líneas de receta. */
export function listRecipes(filters: { productId?: number; supplyId?: number } = {}): Promise<RecipeLineDto[]> {
  const params = new URLSearchParams();
  if (filters.productId !== undefined) params.append('productId', String(filters.productId));
  if (filters.supplyId !== undefined) params.append('supplyId', String(filters.supplyId));
  const query = params.toString();
  return apiRequest<RecipeLineDto[]>(query.length > 0 ? `/recipes?${query}` : '/recipes');
}

/** GET /api/recipes/product/{productId} — receta de un producto compuesto. */
export function listRecipesByProduct(productId: number): Promise<RecipeLineDto[]> {
  return apiRequest<RecipeLineDto[]>(`/recipes/product/${productId}`);
}

/** GET /api/recipes/{id} — línea de receta por id. */
export function getRecipe(id: number): Promise<RecipeLineDto> {
  return apiRequest<RecipeLineDto>(`/recipes/${id}`);
}

/** POST /api/recipes — agrega un insumo a la receta de un producto compuesto. */
export function createRecipe(input: CreateRecipeRequest): Promise<RecipeLineDto> {
  return apiRequest<RecipeLineDto>('/recipes', { method: 'POST', body: input });
}

/** PUT /api/recipes/{id} — modifica la cantidad de una línea de receta. */
export function updateRecipe(id: number, input: CreateRecipeRequest): Promise<RecipeLineDto> {
  return apiRequest<RecipeLineDto>(`/recipes/${id}`, { method: 'PUT', body: input });
}

/** DELETE /api/recipes/{id} — elimina una línea de receta. */
export function deleteRecipe(id: number): Promise<void> {
  return apiRequest<void>(`/recipes/${id}`, { method: 'DELETE' });
}
