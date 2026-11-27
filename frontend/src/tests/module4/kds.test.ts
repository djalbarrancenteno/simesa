import { describe, expect, it } from 'vitest';
import { apiRequest, ApiError } from '../../api/http';
import { getKdsNotifications, getKdsQueue, setKdsItemStatus } from '../../api/kds';
import { addOrderItem, openOrder, patchOrderStatus, updateOrderItem } from '../../api/orders';
import { createPreparationArea, updatePreparationArea } from '../../api/preparationAreas';
import { createSector } from '../../api/sectors';
import { createTable } from '../../api/tables';
import { newClientUuid } from '../../sync/orders';
import type { CategoryDto, OrderDto, ProductSimpleDto, TableDto } from '../../api/types';

/** Sufijo compacto (~11 chars): los nombres de área caben en destinationArea (max 30). */
const sfx = (): string => Date.now().toString(36) + Math.floor(Math.random() * 1000);

async function newTable(): Promise<TableDto> {
  const sector = await createSector({ name: `Sector-${sfx()}` });
  return createTable({ sectorId: sector.id, numberIdentifier: `M-${sfx()}` });
}

/** Crea un producto simple en `areaName` con el stock indicado (destinationArea ≤ 30 chars). */
async function newProduct(areaName: string, stock: number): Promise<{ id: number; name: string }> {
  const category = await apiRequest<CategoryDto>('/categories', {
    method: 'POST',
    body: { name: `Cat-${sfx()}`, description: 'Categoría de prueba', destinationArea: areaName },
  });
  return apiRequest<{ id: number; name: string }>('/products', {
    method: 'POST',
    body: {
      categoryId: category.id,
      name: `Producto-${sfx()}`,
      description: 'Producto de prueba',
      basePrice: 10.5,
      isComposite: false,
      stockCurrent: stock,
      destinationArea: areaName,
      isActive: true,
    },
  });
}

/** Abre una comanda OPEN en una mesa nueva (idempotente por clientUuid). */
async function newOrder(): Promise<OrderDto> {
  const table = await newTable();
  return openOrder({ clientUuid: newClientUuid(), tableId: table.id });
}

describe('Módulo 4 - CH-M04-03: KDS — cola y transiciones de despacho', () => {
  it('CH-M04-03a: la cola por área muestra la comanda solo tras enviarla (OPEN no sale)', async () => {
    const areaName = `Área-${sfx()}`;
    await createPreparationArea({ name: areaName });
    const product = await newProduct(areaName, 50);
    const order = await newOrder();
    const item = await addOrderItem(order.id, {
      clientUuid: newClientUuid(),
      productId: product.id,
      quantity: 2,
      modifiers: [{ modifierName: 'Sin cebolla', additionalCost: 0 }],
    });

    // OPEN no sale en la cola.
    const queueBefore = await getKdsQueue(areaName);
    expect(queueBefore.some((queued) => queued.orderId === order.id)).toBe(false);

    const sent = await patchOrderStatus(order.id, { status: 'SENT' });
    expect(sent.status).toBe('SENT');
    expect(typeof sent.sentAt).toBe('string');
    expect((sent.sentAt ?? '').length).toBeGreaterThan(0);

    const queue = await getKdsQueue(areaName);
    const queued = queue.find((queuedOrder) => queuedOrder.orderId === order.id);
    expect(queued).toBeDefined();
    const queuedItem = queued?.items.find((queuedOrderItem) => queuedOrderItem.itemId === item.id);
    expect(queuedItem).toBeDefined();
    expect(queuedItem?.status).toBe('PENDING');
    expect(queuedItem?.statusLabel).toBe('Pendiente');
    expect(queuedItem?.elapsedMinutes).toBeGreaterThanOrEqual(0);
    expect(queuedItem?.productName).toBe(product.name);
    expect(queuedItem?.quantity).toBe(2);
    expect(queuedItem?.modifierNames).toContain('Sin cebolla');

    // La cola global también la contiene; otra área no.
    const globalQueue = await getKdsQueue();
    expect(globalQueue.some((queued) => queued.orderId === order.id)).toBe(true);
    const barraQueue = await getKdsQueue('Barra');
    expect(barraQueue.some((queued) => queued.orderId === order.id)).toBe(false);
  });

  it('CH-M04-03b: la cola es FIFO por sentAt (desempate orderId)', async () => {
    const areaName = `Área-${sfx()}`;
    await createPreparationArea({ name: areaName });
    const product = await newProduct(areaName, 50);

    const orderA = await newOrder();
    await addOrderItem(orderA.id, { clientUuid: newClientUuid(), productId: product.id, quantity: 1 });
    await patchOrderStatus(orderA.id, { status: 'SENT' });

    const orderB = await newOrder();
    await addOrderItem(orderB.id, { clientUuid: newClientUuid(), productId: product.id, quantity: 1 });
    await patchOrderStatus(orderB.id, { status: 'SENT' });

    // Área única del test: la cola contiene exactamente estas dos comandas, A antes que B.
    const queue = await getKdsQueue(areaName);
    expect(queue.map((queued) => queued.orderId)).toEqual([orderA.id, orderB.id]);
  });

  it('CH-M04-03c: área inexistente da 404; área inactiva resuelve con cola vacía', async () => {
    await expect(getKdsQueue(`NoExiste-${sfx()}`)).rejects.toMatchObject({
      status: 404,
      message: 'Área de preparación no encontrada',
    });
    const inactive = await createPreparationArea({ name: `Área-${sfx()}` });
    await updatePreparationArea(inactive.id, { name: inactive.name, isActive: false });
    const queue = await getKdsQueue(inactive.name);
    expect(queue).toEqual([]);
  });

  it('CH-M04-03d: ciclo completo PENDING → PREPARING → READY → DELIVERED como admin', async () => {
    const areaName = `Área-${sfx()}`;
    await createPreparationArea({ name: areaName });
    const product = await newProduct(areaName, 50);
    const order = await newOrder();
    const item = await addOrderItem(order.id, {
      clientUuid: newClientUuid(),
      productId: product.id,
      quantity: 1,
    });
    await patchOrderStatus(order.id, { status: 'SENT' });

    const preparing = await setKdsItemStatus(order.id, item.id, 'PREPARING');
    expect(preparing.status).toBe('PREPARING');
    expect(preparing.statusLabel).toBe('En Preparación');

    const ready = await setKdsItemStatus(order.id, item.id, 'READY');
    expect(ready.status).toBe('READY');

    const notifications = await getKdsNotifications();
    const notification = notifications.find((candidate) => candidate.orderId === order.id);
    expect(notification).toBeDefined();
    expect(notification?.readyItemsCount).toBe(1);
    expect(notification?.readyItemNames).toEqual([product.name]);

    const delivered = await setKdsItemStatus(order.id, item.id, 'DELIVERED');
    expect(delivered.status).toBe('DELIVERED');

    // Ítems DELIVERED salen de la cola y de las notificaciones.
    const queueAfter = await getKdsQueue(areaName);
    expect(queueAfter.some((queued) => queued.orderId === order.id)).toBe(false);
    const notificationsAfter = await getKdsNotifications();
    expect(notificationsAfter.some((candidate) => candidate.orderId === order.id)).toBe(false);
  });

  it('CH-M04-03e: transiciones inválidas de despacho (409 / 400 / 409)', async () => {
    const areaName = `Área-${sfx()}`;
    await createPreparationArea({ name: areaName });
    const product = await newProduct(areaName, 50);

    // READY desde PENDING sobre comanda SENT → 409.
    const sentOrder = await newOrder();
    const sentItem = await addOrderItem(sentOrder.id, {
      clientUuid: newClientUuid(),
      productId: product.id,
      quantity: 1,
    });
    await patchOrderStatus(sentOrder.id, { status: 'SENT' });
    await expect(setKdsItemStatus(sentOrder.id, sentItem.id, 'READY')).rejects.toMatchObject({
      status: 409,
      message: 'Transición de estado no permitida: PENDING → READY',
    });

    // Cuerpo con campos extra → 400 (el despacho solo admite el campo status).
    await expect(
      updateOrderItem(sentOrder.id, sentItem.id, { status: 'PREPARING', notes: 'x' }),
    ).rejects.toMatchObject({
      status: 400,
      message: 'La transición de despacho solo admite el campo status',
    });

    // Despacho sobre comanda OPEN (sin enviar) → 409.
    const openOrderResult = await newOrder();
    const openItem = await addOrderItem(openOrderResult.id, {
      clientUuid: newClientUuid(),
      productId: product.id,
      quantity: 1,
    });
    await expect(setKdsItemStatus(openOrderResult.id, openItem.id, 'PREPARING')).rejects.toMatchObject({
      status: 409,
      message: 'La transición de despacho requiere una comanda en estado SENT',
    });
  });

  it('CH-M04-03f: una adición tardía sobre comanda SENT aparece en la cola', async () => {
    const areaName = `Área-${sfx()}`;
    await createPreparationArea({ name: areaName });
    const productA = await newProduct(areaName, 50);
    const productB = await newProduct(areaName, 50);
    const order = await newOrder();
    await addOrderItem(order.id, { clientUuid: newClientUuid(), productId: productA.id, quantity: 1 });
    await patchOrderStatus(order.id, { status: 'SENT' });

    // Adición tardía: crea reservas y el ítem nuevo aparece en la cola.
    await addOrderItem(order.id, { clientUuid: newClientUuid(), productId: productB.id, quantity: 1 });

    const queue = await getKdsQueue(areaName);
    const queued = queue.find((queuedOrder) => queuedOrder.orderId === order.id);
    expect(queued).toBeDefined();
    expect(queued?.items.length).toBe(2);
  });

  it('CH-M04-04: pasar a PREPARING deduce stock (RF-28): 10 − 2 = 8', async () => {
    const areaName = `Área-${sfx()}`;
    await createPreparationArea({ name: areaName });
    const product = await newProduct(areaName, 10);
    const order = await newOrder();
    const item = await addOrderItem(order.id, {
      clientUuid: newClientUuid(),
      productId: product.id,
      quantity: 2,
    });
    await patchOrderStatus(order.id, { status: 'SENT' });
    await setKdsItemStatus(order.id, item.id, 'PREPARING');

    // GET /api/products?isComposite=false&destinationArea=… (patrón de los tests de M2):
    // el helper listProductsSimple apunta a /products/simple, ruta que el backend no expone.
    const products = await apiRequest<ProductSimpleDto[]>(
      `/products?isComposite=false&destinationArea=${encodeURIComponent(areaName)}`,
    );
    const updated = products.find((candidate) => candidate.id === product.id);
    expect(updated?.stockCurrent).toBe(8);
  });

  it('CH-M04-05: la transmisión valida el stock reservado (409 Stock insuficiente)', async () => {
    const areaName = `Área-${sfx()}`;
    await createPreparationArea({ name: areaName });
    const product = await newProduct(areaName, 5);

    // Comanda A consume todo el stock disponible y se envía.
    const orderA = await newOrder();
    const itemA = await addOrderItem(orderA.id, {
      clientUuid: newClientUuid(),
      productId: product.id,
      quantity: 5,
    });
    await patchOrderStatus(orderA.id, { status: 'SENT' });

    // Comanda B en otra mesa: el alta del ítem se acepta (aún hay 5 en ese momento).
    const orderB = await newOrder();
    await addOrderItem(orderB.id, { clientUuid: newClientUuid(), productId: product.id, quantity: 3 });

    // PREPARING deduce el stock reservado de A: 5 → 0.
    await setKdsItemStatus(orderA.id, itemA.id, 'PREPARING');

    // Enviar B ahora falla: no queda stock para sus reservas.
    let failed = false;
    try {
      await patchOrderStatus(orderB.id, { status: 'SENT' });
    } catch (error) {
      failed = true;
      const apiError = error as ApiError;
      expect(apiError.status).toBe(409);
      expect(apiError.message).toContain('Stock insuficiente');
    }
    expect(failed).toBe(true);
  });
});
