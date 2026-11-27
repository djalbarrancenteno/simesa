import { describe, expect, it } from 'vitest';
import { apiRequest } from '../../api/http';
import { createSector } from '../../api/sectors';
import { createTable, getTable } from '../../api/tables';
import { cancelOrderItem, getActiveOrder, syncOrders } from '../../api/orders';
import { buildSyncBatch, newClientUuid, partitionSyncResponse } from '../../sync/orders';
import type { LoginResponse, OrderSyncOrderPayload, OrderSyncResponseDto, TableDto } from '../../api/types';
import type { OfflineOrderRecord } from '../../db';

const suffix = (): string => `${Date.now()}-${Math.floor(Math.random() * 1_000_000)}`;

async function newAvailableTable(): Promise<TableDto> {
  const sector = await createSector({ name: `Sector-${suffix()}` });
  return createTable({ sectorId: sector.id, numberIdentifier: `M-${suffix()}` });
}

async function newProduct(stockCurrent = 100): Promise<{ id: number }> {
  const category = await apiRequest<{ id: number }>('/categories', {
    method: 'POST',
    body: { name: `Cat-${suffix()}`, description: 'Categoría de prueba' },
  });
  return apiRequest<{ id: number }>('/products', {
    method: 'POST',
    body: {
      categoryId: category.id,
      name: `Producto-${suffix()}`,
      description: 'Producto de prueba',
      basePrice: 8.25,
      isComposite: false,
      stockCurrent,
      destinationArea: 'Cocina',
      isActive: true,
    },
  });
}

async function currentUserId(): Promise<number> {
  // GET /api/auth/session está defectuoso en el backend cerrado (principal String vs
  // @AuthenticationPrincipal User): el id real se toma del propio login (fuente de verdad).
  const login = await apiRequest<LoginResponse>('/auth/login', {
    method: 'POST',
    body: { username: 'admin', password: 'admin123' },
    auth: false,
  });
  return login.user.id;
}

describe('Módulo 3 - CH-M03-08: Sincronización offline de comandas', () => {
  it('CH-M03-08a: debería aplicar un lote con una comanda nueva', async () => {
    const table = await newAvailableTable();
    const product = await newProduct();
    const userId = await currentUserId();
    const orderUuid = newClientUuid();
    const itemUuid = newClientUuid();
    const response = await syncOrders({
      deviceId: `terminal-${suffix()}`,
      orders: [
        {
          clientUuid: orderUuid,
          tableId: table.id,
          userId,
          dinersCount: 2,
          status: 'OPEN',
          updatedAt: new Date().toISOString(),
          items: [
            {
              clientUuid: itemUuid,
              productId: product.id,
              quantity: 2,
              unitPrice: 8.25,
              modifiers: [{ modifierName: 'Salsa extra', additionalCost: 1.5 }],
            },
          ],
        },
      ],
    });
    expect(response.applied).toContain(orderUuid);
    expect(response.conflicts).toHaveLength(0);
    const serverOrder = response.serverOrders.find((o) => o.clientUuid === orderUuid);
    expect(serverOrder).toBeDefined();
    expect(serverOrder?.status).toBe('OPEN');
    expect(serverOrder?.items[0]?.lineTotal).toBeCloseTo(2 * 8.25 + 1.5, 2);
    const active = await getActiveOrder(table.id);
    expect(active.clientUuid).toBe(orderUuid);
    const tableAfter = await getTable(table.id);
    expect(tableAfter.status).toBe('OCCUPIED');
  });

  it('CH-M03-08b: debería generar conflicto SERVER_NEWER al reenviar el mismo payload', async () => {
    const table = await newAvailableTable();
    const userId = await currentUserId();
    const orderUuid = newClientUuid();
    const payload: OrderSyncOrderPayload = {
      clientUuid: orderUuid,
      tableId: table.id,
      userId,
      status: 'OPEN',
      updatedAt: new Date().toISOString(),
    };
    const first = await syncOrders({ orders: [payload] });
    expect(first.applied).toContain(orderUuid);
    const second = await syncOrders({ orders: [payload] });
    expect(second.applied).not.toContain(orderUuid);
    expect(second.conflicts.some((c) => c.clientUuid === orderUuid && c.type === 'SERVER_NEWER')).toBe(true);
  });

  it('CH-M03-08c: debería aplicar la actualización LWW y registrar merma al anular', async () => {
    const table = await newAvailableTable();
    const product = await newProduct();
    const userId = await currentUserId();
    const orderUuid = newClientUuid();
    const itemUuid = newClientUuid();
    const createPayload: OrderSyncOrderPayload = {
      clientUuid: orderUuid,
      tableId: table.id,
      userId,
      status: 'OPEN',
      updatedAt: new Date().toISOString(),
      items: [{ clientUuid: itemUuid, productId: product.id, quantity: 3, unitPrice: 8.25 }],
    };
    const created = await syncOrders({ orders: [createPayload] });
    expect(created.applied).toContain(orderUuid);

    await new Promise((resolve) => setTimeout(resolve, 60));
    const serverOrder = await getActiveOrder(table.id);
    const updatePayload: OrderSyncOrderPayload = {
      clientUuid: orderUuid,
      tableId: table.id,
      userId,
      status: 'SENT',
      updatedAt: new Date().toISOString(),
      items: [{ clientUuid: itemUuid, productId: product.id, quantity: 3, unitPrice: 8.25, status: 'DELIVERED' }],
    };
    const updated = await syncOrders({ orders: [updatePayload] });
    expect(updated.applied).toContain(orderUuid);
    const sent = updated.serverOrders.find((o) => o.clientUuid === orderUuid);
    expect(sent?.status).toBe('SENT');
    expect(sent?.items[0]?.status).toBe('DELIVERED');

    const cancelled = await cancelOrderItem(serverOrder.id, serverOrder.items[0].id, 'Error de cocina', userId);
    expect(cancelled.status).toBe('CANCELLED');
    expect(cancelled.isWaste).toBe(true);
    expect(cancelled.wasteQuantity).toBe(3);
    expect(cancelled.cancellationReason).toBe('Error de cocina');
  });

  it('CH-M03-08d: debería rechazar un lote vacío (400)', async () => {
    await expect(syncOrders({ orders: [] })).rejects.toMatchObject({ status: 400 });
  });

  it('CH-M03-08e: debería rechazar una comanda para una mesa ya usada (TABLE_NOT_AVAILABLE)', async () => {
    const table = await newAvailableTable();
    const userId = await currentUserId();
    await syncOrders({
      orders: [
        {
          clientUuid: newClientUuid(),
          tableId: table.id,
          userId,
          status: 'OPEN',
          updatedAt: new Date().toISOString(),
        },
      ],
    });
    const response = await syncOrders({
      orders: [
        {
          clientUuid: newClientUuid(),
          tableId: table.id,
          userId,
          status: 'OPEN',
          updatedAt: new Date().toISOString(),
        },
      ],
    });
    expect(response.applied).toHaveLength(0);
    // El applier valida primero el estado de la mesa: una mesa ya ocupada reporta
    // TABLE_NOT_AVAILABLE ("estado actual OCCUPIED") antes que TABLE_OCCUPIED.
    expect(
      response.conflicts.some(
        (c) => c.type === 'TABLE_NOT_AVAILABLE' && c.message.includes('OCCUPIED'),
      ),
    ).toBe(true);
  });

  it('CH-M03-08f: debería aceptar offline un ítem sin stock y generar alerta RN-05', async () => {
    const table = await newAvailableTable();
    const product = await newProduct(0);
    const userId = await currentUserId();
    const orderUuid = newClientUuid();
    const response = await syncOrders({
      orders: [
        {
          clientUuid: orderUuid,
          tableId: table.id,
          userId,
          status: 'OPEN',
          updatedAt: new Date().toISOString(),
          items: [{ clientUuid: newClientUuid(), productId: product.id, quantity: 5 }],
        },
      ],
    });
    expect(response.applied).toContain(orderUuid);
    expect(
      response.stockAlerts.some((a) => a.productId === product.id && a.orderClientUuid === orderUuid),
    ).toBe(true);
  });

  it('CH-M03-08g: debería rechazar un lote de más de 50 comandas (400)', async () => {
    const orders: OrderSyncOrderPayload[] = Array.from({ length: 51 }, () => ({
      clientUuid: newClientUuid(),
      tableId: 1,
      userId: 1,
      status: 'OPEN',
      updatedAt: new Date().toISOString(),
    }));
    await expect(syncOrders({ orders })).rejects.toMatchObject({ status: 400 });
  });

  it('CH-M03-08h: buildSyncBatch debería mapear registros offline y limitar el lote a 50', () => {
    const now = Date.now();
    const record: OfflineOrderRecord = {
      clientUuid: '11111111-1111-4111-8111-111111111111',
      serverId: null,
      tableId: 7,
      userId: 3,
      dinersCount: 2,
      clientName: 'Cliente de prueba',
      clientTaxId: null,
      status: 'OPEN',
      items: [
        {
          clientUuid: '22222222-2222-4222-8222-222222222222',
          productId: 9,
          quantity: 2,
          unitPrice: 5.5,
          status: 'PENDING',
          destinationArea: 'Cocina',
          notes: 'Sin azúcar',
          modifiers: [{ modifierName: 'Extra', additionalCost: 1 }],
          updatedAt: now,
        },
      ],
      updatedAt: now,
      createdAt: now,
      queuedAt: now,
      syncStatus: 'PENDING',
      lastConflictMessage: null,
    };
    const batch = buildSyncBatch([record], 'device-1');
    expect(batch.deviceId).toBe('device-1');
    expect(batch.orders).toHaveLength(1);
    const payload = batch.orders[0];
    expect(payload.clientUuid).toBe(record.clientUuid);
    expect(payload.tableId).toBe(7);
    expect(payload.userId).toBe(3);
    expect(payload.status).toBe('OPEN');
    expect(payload.updatedAt).toBe(new Date(now).toISOString());
    expect(payload.items?.[0]?.productId).toBe(9);
    expect(payload.items?.[0]?.modifiers?.[0]?.modifierName).toBe('Extra');

    const many = Array.from({ length: 60 }, (_, index) => ({ ...record, clientUuid: `batch-${index}` }));
    expect(buildSyncBatch(many).orders).toHaveLength(50);
  });

  it('CH-M03-08i: partitionSyncResponse debería clasificar applied, conflicts y no afectados', () => {
    const response: OrderSyncResponseDto = {
      applied: ['uuid-a'],
      conflicts: [
        {
          clientUuid: 'uuid-b',
          itemClientUuid: null,
          type: 'TABLE_OCCUPIED',
          message: 'La mesa ya tiene una comanda activa',
          serverUpdatedAt: null,
        },
      ],
      serverOrders: [],
      stockAlerts: [],
    };
    const result = partitionSyncResponse(['uuid-a', 'uuid-b', 'uuid-c'], response);
    expect(result.synced).toEqual(['uuid-a']);
    expect(result.conflicted).toEqual(['uuid-b']);
    expect(result.conflictMessages['uuid-b']).toBe('La mesa ya tiene una comanda activa');
    expect(result.synced).not.toContain('uuid-c');
    expect(result.conflicted).not.toContain('uuid-c');
  });

  it('CH-M03-08j: newClientUuid debería generar UUID v4 válidos', () => {
    const uuid = newClientUuid();
    expect(uuid).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
  });
});
