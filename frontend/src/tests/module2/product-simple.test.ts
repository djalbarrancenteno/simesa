import { describe, it, expect } from 'vitest'
import { apiRequest } from '../../api/http'
import type { CategoryDto, ProductSimpleDto } from '../../api/types'

describe('Módulo 2 - CH-M02-02: Registro y gestión de productos simples', () => {
  it('CH-M02-02a: Debería listar productos simples', async () => {
    const result = await apiRequest<ProductSimpleDto[]>('/products?isComposite=false', { method: 'GET' })
    expect(Array.isArray(result)).toBe(true)
  })

  it('CH-M02-02b: Debería crear un producto simple', async () => {
    const cat = await apiRequest<CategoryDto>('/categories', {
      method: 'POST',
      body: { name: 'CatProd-' + Date.now(), description: 'Cat test' },
    })
    const created = await apiRequest<ProductSimpleDto>('/products', {
      method: 'POST',
      body: {
        categoryId: cat.id,
        name: 'Coca Cola 600ml ' + Date.now(),
        description: 'Refresco de cola',
        basePrice: 3500,
        isComposite: false,
        stockCurrent: 10,
        destinationArea: 'Barra',
        isActive: true,
      },
    })
    expect(created.id).toBeGreaterThan(0)
    expect(created.stockCurrent).toBe(10)
  })

  it('CH-M02-02c: Debería modificar un producto simple', async () => {
    const cat = await apiRequest<CategoryDto>('/categories', {
      method: 'POST',
      body: { name: 'CatEdit-' + Date.now(), description: 'Cat test' },
    })
    const created = await apiRequest<ProductSimpleDto>('/products', {
      method: 'POST',
      body: {
        categoryId: cat.id,
        name: 'Pizza Margherita ' + Date.now(),
        description: 'Pizza base',
        basePrice: 8500,
        isComposite: false,
        stockCurrent: 5,
        destinationArea: 'Cocina',
        isActive: true,
      },
    })
    const updatedName = 'Pizza Margherita Special ' + Date.now()
    const updated = await apiRequest<ProductSimpleDto>(`/products/${created.id}`, {
      method: 'PUT',
      body: {
        categoryId: cat.id,
        name: updatedName,
        description: 'Pizza especial',
        basePrice: 9500,
        isComposite: false,
        stockCurrent: 5,
        destinationArea: 'Cocina',
        isActive: true,
      },
    })
    expect(updated.name).toBe(updatedName)
  })
})
