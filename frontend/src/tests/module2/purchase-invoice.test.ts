import { describe, it, expect } from 'vitest'
import { apiRequest } from '../../api/http'
import type { PurchaseInvoiceDto, SupplierDto, SupplyDto } from '../../api/types'

describe('Módulo 2 - CH-M02-08: Registro de facturas de compra y entrada de inventario', () => {
  it('CH-M02-08a: Debería listar facturas de compra', async () => {
    const result = await apiRequest<PurchaseInvoiceDto[]>('/purchase-invoices', { method: 'GET' })
    expect(Array.isArray(result)).toBe(true)
  })

  it('CH-M02-08b: Debería crear una factura de compra', async () => {
    const supplier = await apiRequest<SupplierDto>('/suppliers', {
      method: 'POST',
      body: {
        taxId: 'J-FAC-' + Date.now(),
        name: 'Proveedor Factura',
        isActive: true,
      },
    })
    const supply = await apiRequest<SupplyDto>('/supplies', {
      method: 'POST',
      body: {
        code: 'IN-FAC-' + Date.now(),
        name: 'Insumo Factura',
        unitBase: 'kg',
        unitPurchase: 'saco',
        conversionFactor: 10,
        unitCost: 500,
        stockCurrent: 0,
        minStock: 5,
        isActive: true,
      },
    })
    const invoiceNumber = 'FAC-' + Date.now()
    const created = await apiRequest<PurchaseInvoiceDto>('/purchase-invoices', {
      method: 'POST',
      body: {
        supplierId: supplier.id,
        invoiceNumber,
        emissionDate: '2026-11-26',
        totalAmount: 50000,
        details: [
          {
            supplyId: supply.id,
            quantityPurchased: 10,
            unitCost: 5000,
          },
        ],
      },
    })
    expect(created.invoiceNumber).toBe(invoiceNumber)
    expect(created.totalAmount).toBe(50000)
  })

  it('CH-M02-08c: Debería consultar líneas de una factura de compra', async () => {
    const supplier = await apiRequest<SupplierDto>('/suppliers', {
      method: 'POST',
      body: {
        taxId: 'J-DET-' + Date.now(),
        name: 'Proveedor Detalle',
        isActive: true,
      },
    })
    const supply = await apiRequest<SupplyDto>('/supplies', {
      method: 'POST',
      body: {
        code: 'IN-DET-' + Date.now(),
        name: 'Insumo Detalle',
        unitBase: 'und',
        unitPurchase: 'caja',
        conversionFactor: 12,
        unitCost: 100,
        stockCurrent: 0,
        minStock: 2,
        isActive: true,
      },
    })
    const created = await apiRequest<PurchaseInvoiceDto>('/purchase-invoices', {
      method: 'POST',
      body: {
        supplierId: supplier.id,
        invoiceNumber: 'FAC-DET-' + Date.now(),
        emissionDate: '2026-11-26',
        totalAmount: 2400,
        details: [
          {
            supplyId: supply.id,
            quantityPurchased: 2,
            unitCost: 1200,
          },
        ],
      },
    })
    const fetched = await apiRequest<PurchaseInvoiceDto & { details?: unknown[] }>(`/purchase-invoices/${created.id}`, { method: 'GET' })
    expect(Array.isArray(fetched.details)).toBe(true)
    expect(fetched.details?.length).toBe(1)
  })
})
