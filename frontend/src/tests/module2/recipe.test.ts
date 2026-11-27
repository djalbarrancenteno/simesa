import { describe, it, expect } from 'vitest'
import { apiRequest } from '../../api/http'
import type { CategoryDto, ProductCompositeDto, RecipeLineDto, SupplyDto } from '../../api/types'

describe('Módulo 2 - CH-M02-03: Administración de productos compuestos (recetas)', () => {
  it('CH-M02-03a: Debería listar todas las líneas de receta', async () => {
    const result = await apiRequest<RecipeLineDto[]>('/recipes', { method: 'GET' })
    expect(Array.isArray(result)).toBe(true)
  })

  it('CH-M02-03b: Debería crear una nueva línea de receta', async () => {
    const cat = await apiRequest<CategoryDto>('/categories', {
      method: 'POST',
      body: { name: 'CatComp-' + Date.now(), description: 'Compuestos' },
    })
    const prod = await apiRequest<ProductCompositeDto>('/products', {
      method: 'POST',
      body: {
        categoryId: cat.id,
        name: 'Hamburguesa Doble ' + Date.now(),
        description: 'Compuesto',
        basePrice: 12000,
        isComposite: true,
        destinationArea: 'Cocina',
        isActive: true,
      },
    })
    const supply = await apiRequest<SupplyDto>('/supplies', {
      method: 'POST',
      body: {
        code: 'SUP-REC-' + Date.now(),
        name: 'Carne Molida ' + Date.now(),
        unitBase: 'gr',
        unitPurchase: 'kg',
        conversionFactor: 1000,
        unitCost: 8000,
        stockCurrent: 5000,
        minStock: 500,
        isActive: true,
      },
    })
    const created = await apiRequest<RecipeLineDto>('/recipes', {
      method: 'POST',
      body: {
        productId: prod.id,
        supplyId: supply.id,
        quantity: 200,
      },
    })
    expect(created.productId).toBe(prod.id)
    expect(created.quantity).toBe(200)
  })

  it('CH-M02-03c: Debería listar recetas por producto', async () => {
    const cat = await apiRequest<CategoryDto>('/categories', {
      method: 'POST',
      body: { name: 'CatRecList-' + Date.now(), description: 'Compuestos' },
    })
    const prod = await apiRequest<ProductCompositeDto>('/products', {
      method: 'POST',
      body: {
        categoryId: cat.id,
        name: 'Combo ' + Date.now(),
        description: 'Compuesto',
        basePrice: 15000,
        isComposite: true,
        destinationArea: 'Cocina',
        isActive: true,
      },
    })
    const result = await apiRequest<RecipeLineDto[]>(`/recipes/product/${prod.id}`, { method: 'GET' })
    expect(Array.isArray(result)).toBe(true)
  })
})
