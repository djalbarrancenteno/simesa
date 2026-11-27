import { describe, it, expect } from 'vitest'
import { apiRequest } from '../../api/http'
import type { CategoryDto } from '../../api/types'

describe('Módulo 2 - CH-M02-01: CRUD de categorías', () => {
  it('CH-M02-01a: Debería listar categorías al iniciar', async () => {
    const result = await apiRequest<CategoryDto[]>('/categories', { method: 'GET' })
    expect(Array.isArray(result)).toBe(true)
  })

  it('CH-M02-01b: Debería crear una nueva categoría', async () => {
    const name = 'Bebidas-' + Date.now()
    const created = await apiRequest<CategoryDto>('/categories', {
      method: 'POST',
      body: { name, description: 'Bebidas frías y calientes' },
    })
    expect(created.id).toBeGreaterThan(0)
    expect(created.name).toBe(name)
    expect(created.isActive).toBe(true)
  })

  it('CH-M02-01c: Debería modificar una categoría existente', async () => {
    const created = await apiRequest<CategoryDto>('/categories', {
      method: 'POST',
      body: { name: 'Entradas-' + Date.now(), description: 'Platos iniciales' },
    })
    const newName = 'Entradas Gourmet-' + Date.now()
    const updated = await apiRequest<CategoryDto>(`/categories/${created.id}`, {
      method: 'PUT',
      body: { name: newName, description: 'Platos iniciales refinados', isActive: true },
    })
    expect(updated.name).toBe(newName)
  })

  it('CH-M02-01d: Debería desactivar (soft delete) una categoría', async () => {
    const created = await apiRequest<CategoryDto>('/categories', {
      method: 'POST',
      body: { name: 'Postres-' + Date.now(), description: 'Dulces y postres' },
    })
    await apiRequest(`/categories/${created.id}`, { method: 'DELETE' })
    const activos = await apiRequest<CategoryDto[]>('/categories', { method: 'GET' })
    expect(activos.some((c) => c.id === created.id)).toBe(false)
  })

  it('CH-M02-01e: Debería activar una categoría desactivada', async () => {
    const name = 'PromosCat-' + Date.now()
    const created = await apiRequest<CategoryDto>('/categories', {
      method: 'POST',
      body: { name, description: 'Ofertas temporales' },
    })
    await apiRequest(`/categories/${created.id}`, { method: 'DELETE' })
    const activated = await apiRequest<CategoryDto>(`/categories/${created.id}`, {
      method: 'PUT',
      body: { name, description: 'Ofertas temporales', isActive: true },
    })
    expect(activated.isActive).toBe(true)
  })
})
