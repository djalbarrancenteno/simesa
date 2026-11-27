import { describe, expect, it } from 'vitest';
import { apiRequest } from '../../api/http';
import { getToken } from '../../auth/token';
import { createSector } from '../../api/sectors';
import { createTable, getTable } from '../../api/tables';
import {
  addOrderItem,
  cancelOrderItem,
  getActiveOrder,
  getOrder,
  listOrders,
  mergeOrders,
  openOrder,
  patchOrderStatus,
  transferOrder,
  updateOrderItem,
} from '../../api/orders';
import { newClientUuid } from '../../sync/orders';
import type { CategoryDto, OrderDto, TableDto } from '../../api/types';

const suffix = (): string => `${Date.now()}-${Math.floor(Math.random() * 1_000_000)}`;

async function newTable(): Promise<TableDto> {
  const sector = await createSector({ name: `Sector-${suffix()}` });
  return createTable({ sectorId: sector.id, numberIdentifier: `M-${suffix()}` });
}

async function newProduct(basePrice = 10.5, stockCurrent = 100): Promise<{ id: number }> {
  const category = await apiRequest<CategoryDto>('/categories', {
    method: 'POST',
    body: { name: `Cat-${suffix()}`, description: 'Categoría de prueba' },
  });
  return apiRequest<{ id: number }>('/products', {
    method: 'POST',
    body: {
      categoryId: category.id,
      name: `Producto-${suffix()}`,
      description: 'Producto de prueba',
      basePrice,
      isComposite: false,
      stockCurrent,
      destinationArea: 'Cocina',
      isActive: true,
    },
  });
}

async function newOrder(): Promise<{ order: OrderDto; table: TableDto; product: { id: number } }> {
  const table = await newTable();
  const product = await newProduct();
  const order = await openOrder({ clientUuid: newClientUuid(), tableId: table.id });
  return { order, table, product };
}

describe('Módulo 3 - CH-M03-03: Comandas', () => {
  it('CH-M03-03a: debería abrir una comanda (201) y ser idempotente (200, mismo id)', async () => {
    const table = await newTable();
    const clientUuid = newClientUuid();
    const response = await fetch('http://localhost:8080/api/orders', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${getToken()}` },
      body: JSON.stringify({ clientUuid, tableId: table.id, dinersCount: 3 }),
    });
    expect(response.status).toBe(201);
    const created = (await response.json()) as OrderDto;
    expect(created.status).toBe('OPEN');
    expect(created.statusLabel).toBe('Abierta');
    expect(created.dinersCount).toBe(3);
    // Auditable.@PrePersist fuerza syncStatus='PENDING' en la inserción (backend = fuente de verdad).
    expect(created.syncStatus).toBe('PENDING');

    const replayResponse = await fetch('http://localhost:8080/api/orders', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${getToken()}` },
      body: JSON.stringify({ clientUuid, tableId: table.id, dinersCount: 3 }),
    });
    expect(replayResponse.status).toBe(200);
    const replay = (await replayResponse.json()) as OrderDto;
    expect(replay.id).toBe(created.id);
    expect(replay.clientUuid).toBe(clientUuid);
  });

  it('CH-M03-03b: debería rechazar la apertura en una mesa ocupada (409)', async () => {
    const table = await newTable();
    await openOrder({ clientUuid: newClientUuid(), tableId: table.id });
    await expect(openOrder({ clientUuid: newClientUuid(), tableId: table.id })).rejects.toMatchObject({
      status: 409,
    });
  });

  it('CH-M03-03c: debería obtener la comanda activa de la mesa y 404 si no la hay', async () => {
    const { order, table } = await newOrder();
    const active = await getActiveOrder(table.id);
    expect(active.id).toBe(order.id);
    const emptyTable = await newTable();
    await expect(getActiveOrder(emptyTable.id)).rejects.toMatchObject({ status: 404 });
  });

  it('CH-M03-06a: debería agregar un ítem con modificador y calcular lineTotal', async () => {
    const { order, product } = await newOrder();
    const item = await addOrderItem(order.id, {
      clientUuid: newClientUuid(),
      productId: product.id,
      quantity: 2,
      modifiers: [{ modifierName: 'Extra queso', additionalCost: 2.5 }],
    });
    expect(item.id).toBeGreaterThan(0);
    expect(item.quantity).toBe(2);
    expect(item.unitPrice).toBeCloseTo(10.5, 2);
    expect(item.lineTotal).toBeCloseTo(2 * 10.5 + 2.5, 2);
    expect(item.status).toBe('PENDING');
    const full = await getOrder(order.id);
    expect(full.itemsCount).toBe(1);
    expect(full.subtotal).toBeCloseTo(23.5, 2);
  });

  it('CH-M03-06b: el ítem debería ser idempotente por clientUuid', async () => {
    const { order, product } = await newOrder();
    const clientUuid = newClientUuid();
    const first = await addOrderItem(order.id, { clientUuid, productId: product.id, quantity: 1 });
    const second = await addOrderItem(order.id, { clientUuid, productId: product.id, quantity: 1 });
    expect(second.id).toBe(first.id);
    const full = await getOrder(order.id);
    expect(full.itemsCount).toBe(1);
  });

  it('CH-M03-06c: debería rechazar un ítem sin stock en línea (409)', async () => {
    const { order } = await newOrder();
    const product = await newProduct(10.5, 0);
    await expect(
      addOrderItem(order.id, { clientUuid: newClientUuid(), productId: product.id, quantity: 1 }),
    ).rejects.toMatchObject({ status: 409 });
  });

  it('CH-M03-07a: debería modificar la cantidad y las notas de un ítem', async () => {
    const { order, product } = await newOrder();
    const item = await addOrderItem(order.id, {
      clientUuid: newClientUuid(),
      productId: product.id,
      quantity: 2,
    });
    const updated = await updateOrderItem(order.id, item.id, { quantity: 3, notes: 'Sin cebolla' });
    expect(updated.quantity).toBe(3);
    expect(updated.notes).toBe('Sin cebolla');
    const decreased = await updateOrderItem(order.id, item.id, { quantity: 1 });
    expect(decreased.quantity).toBe(1);
    expect(decreased.isWaste).toBe(false);
  });

  it('CH-M03-07b: debería anular un ítem pendiente y excluirlo de los totales', async () => {
    const { order, product } = await newOrder();
    const item = await addOrderItem(order.id, {
      clientUuid: newClientUuid(),
      productId: product.id,
      quantity: 2,
    });
    const cancelled = await cancelOrderItem(order.id, item.id);
    expect(cancelled.status).toBe('CANCELLED');
    expect(cancelled.isWaste).toBe(false);
    expect(cancelled.wasteQuantity).toBe(0);
    const full = await getOrder(order.id);
    expect(full.itemsCount).toBe(0);
    expect(full.subtotal).toBe(0);
  });

  it('CH-M03-03d: debería enviar la comanda a cocina y ocupar la mesa', async () => {
    const { order, table, product } = await newOrder();
    await addOrderItem(order.id, { clientUuid: newClientUuid(), productId: product.id, quantity: 1 });
    const sent = await patchOrderStatus(order.id, { status: 'SENT' });
    expect(sent.status).toBe('SENT');
    expect(sent.statusLabel).toBe('Enviada');
    const tableAfter = await getTable(table.id);
    expect(tableAfter.status).toBe('OCCUPIED');
    expect(tableAfter.activeOrderId).toBe(order.id);
  });

  it('CH-M03-03e: debería rechazar el envío a cocina sin ítems (409)', async () => {
    const { order } = await newOrder();
    await expect(patchOrderStatus(order.id, { status: 'SENT' })).rejects.toMatchObject({ status: 409 });
  });

  it('CH-M03-07c: debería generar la precuenta cuando no hay ítems pendientes', async () => {
    const { order, table, product } = await newOrder();
    const item = await addOrderItem(order.id, {
      clientUuid: newClientUuid(),
      productId: product.id,
      quantity: 1,
    });
    await patchOrderStatus(order.id, { status: 'SENT' });
    await cancelOrderItem(order.id, item.id);
    const prebill = await patchOrderStatus(order.id, { status: 'PREBILL' });
    expect(prebill.status).toBe('PREBILL');
    expect(prebill.statusLabel).toBe('Precuenta');
    const tableAfter = await getTable(table.id);
    expect(tableAfter.status).toBe('TO_BILL');
  });

  it('CH-M03-07d: debería anular la comanda con motivo obligatorio y liberar la mesa', async () => {
    const { order, table, product } = await newOrder();
    await addOrderItem(order.id, { clientUuid: newClientUuid(), productId: product.id, quantity: 1 });
    await expect(patchOrderStatus(order.id, { status: 'CANCELLED' })).rejects.toMatchObject({ status: 400 });
    const cancelled = await patchOrderStatus(order.id, { status: 'CANCELLED', reason: 'Cliente se retiró' });
    expect(cancelled.status).toBe('CANCELLED');
    const tableAfter = await getTable(table.id);
    expect(tableAfter.status).toBe('AVAILABLE');
    expect(tableAfter.activeOrderId).toBeNull();
  });

  it('CH-M03-03f: debería rechazar transiciones de estado no permitidas (409)', async () => {
    const { order } = await newOrder();
    await expect(patchOrderStatus(order.id, { status: 'PAID' })).rejects.toMatchObject({ status: 409 });
  });

  it('CH-M03-05a: debería trasladar la comanda a otra mesa', async () => {
    const { order, table, product } = await newOrder();
    const target = await newTable();
    await addOrderItem(order.id, { clientUuid: newClientUuid(), productId: product.id, quantity: 1 });
    const moved = await transferOrder(order.id, { targetTableId: target.id });
    expect(moved.tableId).toBe(target.id);
    const origin = await getTable(table.id);
    expect(origin.status).toBe('AVAILABLE');
    expect(origin.activeOrderId).toBeNull();
    const targetAfter = await getTable(target.id);
    expect(targetAfter.status).toBe('OCCUPIED');
    expect(targetAfter.activeOrderId).toBe(order.id);
  });

  it('CH-M03-05b: debería rechazar el traslado a una mesa ocupada (409)', async () => {
    const { order } = await newOrder();
    const target = await newTable();
    await openOrder({ clientUuid: newClientUuid(), tableId: target.id });
    await expect(transferOrder(order.id, { targetTableId: target.id })).rejects.toMatchObject({
      status: 409,
    });
  });

  it('CH-M03-05c: debería fusionar dos comandas', async () => {
    const target = await newOrder();
    const source = await newOrder();
    await addOrderItem(target.order.id, {
      clientUuid: newClientUuid(),
      productId: target.product.id,
      quantity: 1,
    });
    const sourceItem = await addOrderItem(source.order.id, {
      clientUuid: newClientUuid(),
      productId: source.product.id,
      quantity: 2,
    });
    const merged = await mergeOrders(target.order.id, { sourceOrderId: source.order.id });
    // itemsCount cuenta líneas activas (no cantidades): 1 del destino + 1 movida del origen.
    expect(merged.itemsCount).toBe(2);
    expect(merged.items.some((i) => i.id === sourceItem.id)).toBe(true);
    const sourceAfter = await getOrder(source.order.id);
    expect(sourceAfter.status).toBe('CANCELLED');
    const sourceTable = await getTable(source.table.id);
    expect(sourceTable.status).toBe('AVAILABLE');
    expect(sourceTable.activeOrderId).toBeNull();
  });

  it('CH-M03-03g: debería listar comandas filtradas por mesa y estado', async () => {
    const { order, table } = await newOrder();
    const byTable = await listOrders({ tableId: table.id });
    expect(byTable.some((o) => o.id === order.id)).toBe(true);
    const byStatus = await listOrders({ status: 'OPEN', tableId: table.id });
    expect(byStatus.some((o) => o.id === order.id)).toBe(true);
    const byClosed = await listOrders({ status: 'PREBILL', tableId: table.id });
    expect(byClosed.some((o) => o.id === order.id)).toBe(false);
  });
});
