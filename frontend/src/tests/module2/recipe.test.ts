import { describe, it, expect, vi } from 'vitest'
import { apiRequest } from '../../api/http'
import type { RecipeLineDto, CreateRecipeRequest } from '../../api/types'

describe('Módulo 2 - CH-M02-03: Administración de productos compuestos (recetas)', () => {
  it('CH-M02-03a: Debería listar todas las líneas de receta', async () => {
    const result = await apiRequest<RecipeLineDto[]>('/recipes', { method: 'GET' })
    expect(Array.isArray(result)).toBe(true)
  })

  it('CH-M02-03b: Debería crear una nueva línea de receta', async () => {
    const input: CreateRecipeRequest = {
      productId: 1,
      supplyId: 1,
      quantity: 100,
    }
    const created = await apiRequest<RecipeLineDto>('/recipes', {
      method: 'POST',
      body: input,
    })
    expect(created).not.toBeNull()
    expect(created.product_id).toBe(1)
    expect(created.quantity).toBe(100)
    // Cleanup: eliminar línea de receta
    await apiRequest<void>(`/recipes/${created.id}`, { method: 'DELETE' })
  })

  it('CH-M02-03c: Debería listar recetas por producto', async () => {
    const result = await apiRequest<RecipeLineDto[]>('/recipes/product/1', {
      method: 'GET',
    })
    expect(Array.isArray(result)).toBe(true)
  })
})