import { describe, it, expect, vi } from 'vitest'
import { apiRequest } from '../../api/http'
import type { SupplierDto, CreateSupplierRequest } from '../../api/types'

describe('Módulo 2 - CH-M02-07: Administración de proveedores', () => {
  it('CH-M02-07a: Debería listar proveedores', async () => {
    const result = await apiRequest<SupplierDto[]>('/suppliers', { method: 'GET' })
    expect(Array.isArray(result)).toBe(true)
  })

  it('CH-M02-07b: Debería crear un nuevo proveedor', async () => {
    const input: CreateSupplierRequest = {
      tax_id: 'J-12345678-9',
      name: 'Distribuidor Alimenticios C.A.',
      phone: '0414-2345678',
      email: 'ventas@distribuidor.com',
      address: 'Av. Principal 123',
    }
    const created = await apiRequest<SupplierDto>('/suppliers', {
      method: 'POST',
      body: input,
    })
    expect(created).not.toBeNull()
    expect(created.name).toBe('Distribuidor Alimenticios C.A.')
    expect(created.tax_id).toBe('J-12345678-9')
    // Cleanup: desactivar proveedor
    await apiRequest<SupplierDto>(`/suppliers/${created.id}/desactivar`, {
      method: 'PUT',
    })
  })

  it('CH-M02-07c: Debería actualizar un proveedor', async () => {
    // First create
    const created = await apiRequest<SupplierDto>('/suppliers', {
      method: 'POST',
      body: {
        tax_id: 'J-87654321-0',
        name: 'Otros Suministros C.A.',
        phone: null,
        email: null,
        address: null,
      },
    })
    // Update
    const updated = await apiRequest<SupplierDto>(`/suppliers/${created.id}`, {
      method: 'PUT',
      body: {
        name: 'Otros Suministros C.A. Actualizado',
        phone: '0424-9876543',
      },
    })
    expect(updated.name).toBe('Otros Suministros C.A. Actualizado')
    // Cleanup
    await apiRequest<SupplierDto>(`/suppliers/${updated.id}/desactivar`, {
      method: 'PUT',
    })
  })
})