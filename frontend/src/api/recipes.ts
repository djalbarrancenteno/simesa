import { apiRequest } from './http';
import type {
  RecipeLineDto,
  CreateRecipeRequest,
} from './types';

/** GET /api/recipes — listar todas las líneas de receta. */
export function listRecipes(): Promise<RecipeLineDto[]> {
  return apiRequest<RecipeLineDto[]>('/recipes');
}

/** POST /api/recipes — agregar nueva línea de receta. */
export function createRecipe(input: CreateRecipeRequest): Promise<RecipeLineDto> {
  return apiRequest<RecipeLineDto>('/recipes', { method: 'POST', body: input });
}

/** GET /api/recipes/{id} — obtener línea de receta por ID. */
export function getRecipe(id: number): Promise<RecipeLineDto> {
  return apiRequest<RecipeLineDto>(`/recipes/${id}`);
}

/** DELETE /api/recipes/{id} — eliminar línea de receta. */
export function deleteRecipe(id: number): Promise<void> {
  return apiRequest<void>(`/recipes/${id}`, { method: 'DELETE' });
}