import { describe, it, expect } from 'vitest'
import { apiRequest } from '../../api/http'
import type { SupplierDto } from '../../api/types'

describe('Módulo 2 - CH-M02-07: Administración de proveedores', () => {
  it('CH-M02-07a: Debería listar proveedores', async () => {
    const result = await apiRequest<SupplierDto[]>('/suppliers', { method: 'GET' })
    expect(Array.isArray(result)).toBe(true)
  })

  it('CH-M02-07b: Debería crear un nuevo proveedor', async () => {
    const taxId = 'J-' + Date.now()
    const created = await apiRequest<SupplierDto>('/suppliers', {
      method: 'POST',
      body: {
        taxId,
        name: 'Distribuidor Alimenticios',
        phone: '0414-2345678',
        email: 'ventas@distribuidor.com',
        address: 'Av. Principal 123',
        isActive: true,
      },
    })
    expect(created.name).toBe('Distribuidor Alimenticios')
    expect(created.taxId).toBe(taxId)
  })

  it('CH-M02-07c: Debería actualizar un proveedor', async () => {
    const taxId = 'J-UPD-' + Date.now()
    const created = await apiRequest<SupplierDto>('/suppliers', {
      method: 'POST',
      body: {
        taxId,
        name: 'Otros Suministros',
        phone: null,
        email: null,
        address: null,
        isActive: true,
      },
    })
    const updated = await apiRequest<SupplierDto>(`/suppliers/${created.id}`, {
      method: 'PUT',
      body: {
        taxId,
        name: 'Otros Suministros C.A. Actualizado',
        phone: '0424-9876543',
        email: 'contacto@otros.com',
        address: 'Zona Industrial',
        isActive: true,
      },
    })
    expect(updated.name).toBe('Otros Suministros C.A. Actualizado')
  })
})
