import { describe, it, expect, vi } from 'vitest'
import { apiRequest } from '../../api/http'
import type { SupplyDto, CreateSupplyRequest } from '../../api/types'

describe('Módulo 2 - CH-M02-06: Administración de insumos', () => {
  it('CH-M02-06a: Debería listar insumos', async () => {
    const result = await apiRequest<SupplyDto[]>('/supplies', { method: 'GET' })
    expect(Array.isArray(result)).toBe(true)
  })

  it('CH-M02-06b: Debería crear un nuevo insumo', async () => {
    const input: CreateSupplyRequest = {
      code: 'IN-001',
      name: 'Harina de trigo',
      unit_base: 'kg',
      unit_purchase: 'saco',
      conversion_factor: 25,
    }
    const created = await apiRequest<SupplyDto>('/supplies', {
      method: 'POST',
      body: input,
    })
    expect(created).not.toBeNull()
    expect(created.name).toBe('Harina de trigo')
    expect(created.conversion_factor).toBe(25)
    // Cleanup: desactivar suministro
    await apiRequest<SupplyDto>(`/supplies/${created.id}/desactivar`, {
      method: 'PUT',
    })
  })

  it('CH-M02-06c: Debería actualizar un insumo', async () => {
    // First create
    const created = await apiRequest<SupplyDto>('/supplies', {
      method: 'POST',
      body: {
        code: 'IN-002',
        name: 'Azúcar',
        unit_base: 'kg',
        unit_purchase: 'saco',
        conversion_factor: 50,
      },
    })
    // Update
    const updated = await apiRequest<SupplyDto>(`/supplies/${created.id}`, {
      method: 'PUT',
      body: {
        name: 'Azúcar refinada',
      },
    })
    expect(updated.name).toBe('Azúcar refinada')
    // Cleanup
    await apiRequest<SupplyDto>(`/supplies/${updated.id}/desactivar`, {
      method: 'PUT',
    })
  })
})