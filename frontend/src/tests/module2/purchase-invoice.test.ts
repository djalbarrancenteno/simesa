import { describe, it, expect, vi } from 'vitest'
import { apiRequest } from '../../api/http'
import type { PurchaseInvoiceDto, PurchaseDetailDto } from '../../api/types'

describe('Módulo 2 - CH-M02-08: Registro de facturas de compra y entrada de inventario', () => {
  it('CH-M02-08a: Debería listar facturas de compra', async () => {
    const result = await apiRequest<PurchaseInvoiceDto[]>('/purchase-invoices', {
      method: 'GET',
    })
    expect(Array.isArray(result)).toBe(true)
  })

  it('CH-M02-08b: Debería crear una factura de compra', async () => {
    // First create a supply if not exists (we'll use existing id 1)
    const invoiceInput = {
      supplier_id: 1,
      invoice_number: 'FAC-001/2026',
      emission_date: '2026-11-20',
      total_amount: 50000,
    }
    const created = await apiRequest<PurchaseInvoiceDto>('/purchase-invoices', {
      method: 'POST',
      body: invoiceInput,
    })
    expect(created).not.toBeNull()
    expect(created.invoice_number).toBe('FAC-001/2026')
    expect(created.total_amount).toBe(50000)
    // Cleanup: we can't delete invoice easily, but we can note it
    // Optionally create detail
    const detailInput = {
      invoice_id: created.id,
      supply_id: 1,
      quantity_purchased: 10,
      unit_cost: 5000,
    }
    await apiRequest<PurchaseDetailDto>('/purchase-details', {
      method: 'POST',
      body: detailInput,
    })
  })

  it('CH-M02-08c: Debería listar líneas de factura de compra', async () => {
    const result = await apiRequest<PurchaseDetailDto[]>('/purchase-details', {
      method: 'GET',
    })
    expect(Array.isArray(result)).toBe(true)
  })
})