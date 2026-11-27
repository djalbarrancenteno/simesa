import { describe, it, expect } from 'vitest'
import { apiRequest } from '../../api/http'
import type { CategoryDto, ProductSimpleDto } from '../../api/types'

describe('Módulo 2 - CH-M02-04: Indicador visual dinámico cuando producto está agotado o le faltan insumos', () => {
  it('CH-M02-04a: Debería listar productos simples con su stock actual', async () => {
    const result = await apiRequest<ProductSimpleDto[]>('/products?isComposite=false', { method: 'GET' })
    expect(Array.isArray(result)).toBe(true)
    result.forEach((prod) => {
      expect(typeof prod.stockCurrent).toBe('number')
    })
  })

  it('CH-M02-04b: Debería listar productos disponibles (param available=true)', async () => {
    const result = await apiRequest<ProductSimpleDto[]>('/products?available=true', { method: 'GET' })
    expect(Array.isArray(result)).toBe(true)
    result.forEach((prod) => {
      expect(prod.available).toBe(true)
    })
  })

  it('CH-M02-04c: Debería listar productos no disponibles (param available=false)', async () => {
    const cat = await apiRequest<CategoryDto>('/categories', {
      method: 'POST',
      body: { name: 'CatAgotado-' + Date.now(), description: 'Cat agotado' },
    })
    const agotado = await apiRequest<ProductSimpleDto>('/products', {
      method: 'POST',
      body: {
        categoryId: cat.id,
        name: 'Producto Agotado ' + Date.now(),
        description: 'Sin stock',
        basePrice: 2000,
        isComposite: false,
        stockCurrent: 0,
        destinationArea: 'Barra',
        isActive: true,
      },
    })
    const result = await apiRequest<ProductSimpleDto[]>('/products?available=false', { method: 'GET' })
    expect(Array.isArray(result)).toBe(true)
    const found = result.find((p) => p.id === agotado.id)
    expect(found).toBeDefined()
    expect(found?.available).toBe(false)
  })
})
