import { describe, it, expect, beforeEach, vi } from 'vitest'
import { apiRequest } from '../../api/http'
import type { CategoryDto, CreateCategoryRequest, UpdateCategoryRequest } from '../api/types'

describe('Módulo 2 - CH-M02-01: CRUD de categorías', () => {
  beforeEach(() => {
    // Ensure clean state: delete any created categories after each test
    // (In real test environment, database transactions or mocks would handle this)
  })

  it('CH-M02-01a: Debería listar categorías vacías al iniciar', async () => {
    const result = await apiRequest<CategoryDto[]>('/categories', { method: 'GET' })
    expect(Array.isArray(result)).toBe(true)
  })

  it('CH-M02-01b: Debería crear una nueva categoría', async () => {
    const input: CreateCategoryRequest = { name: 'Bebidas', description: 'Refrescos y licores' }
    const created = await apiRequest<CategoryDto>('/categories', { method: 'POST', body: input })
    expect(created).not.toBeNull()
    expect(created.name).toBe('Bebidas')
    expect(created.isActive).toBe(true)
    // Cleanup: deactivate
    await apiRequest<CategoryDto>(`/categories/${created.id}/desactivar`, { method: 'PUT' })
  })

  it('CH-M02-01c: Debería modificar una categoría existente', async () => {
    // First create a category
    const created = await apiRequest<CategoryDto>('/categories', { method: 'POST', body: { name: 'Entradas', description: 'Platos iniciales' } })
    // Update it
    const updated = await apiRequest<CategoryDto>(`/categories/${created.id}`, {
      method: 'PUT',
      body: { name: 'Entradas Gourmet', description: 'Platos iniciales refinados' },
    })
    expect(updated.name).toBe('Entradas Gourmet')
    // Cleanup
    await apiRequest<CategoryDto>(`/categories/${updated.id}/desactivar`, { method: 'PUT' })
  })

  it('CH-M02-01d: Debería desactivar (soft delete) una categoría', async () => {
    const created = await apiRequest<CategoryDto>('/categories', { method: 'POST', body: { name: 'Postres', description: 'Dulces y postres' } })
    const deactivated = await apiRequest<CategoryDto>(`/categories/${created.id}/desactivar`, { method: 'PUT' })
    expect(deactivated.isActive).toBe(false)
    // Reactivate for cleanup
    await apiRequest<CategoryDto>(`/categories/${deactivated.id}/activar`, { method: 'PUT' })
  })

  it('CH-M02-01e: Debería activar una categoría desactivada', async () => {
    const created = await apiRequest<CategoryDto>('/categories', { method: 'POST', body: { name: 'Promociones', description: 'Ofertas temporales' } })
    // Desactivate
    await apiRequest<CategoryDto>(`/categories/${created.id}/desactivar`, { method: 'PUT' })
    // Activate
    const activated = await apiRequest<CategoryDto>(`/categories/${created.id}/activar`, { method: 'PUT' })
    expect(activated.isActive).toBe(true)
    // Cleanup
    await apiRequest<CategoryDto>(`/categories/${activated.id}/desactivar`, { method: 'PUT' })
  })
})