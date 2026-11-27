import { ApiError, apiRequest, errorMessage, isOffline } from '../api/http';
import {
  addOrderItem,
  cancelOrderItem,
  getActiveOrder,
  mergeOrders,
  openOrder,
  patchOrderStatus,
  transferOrder,
  updateOrderItem,
} from '../api/orders';
import type {
  AddOrderItemRequest,
  ModifierInput,
  OpenOrderRequest,
  OrderDto,
  OrderItemDto,
  OrderStatus,
  OrderStatusUpdateRequest,
  OrderTransferRequest,
  UpdateOrderItemRequest,
} from '../api/types';
import { getCurrentUser } from '../auth/session';
import { findPendingOrderByTable, getOfflineOrder, upsertOfflineOrder } from '../db';
import type { OfflineOrderRecord } from '../db';
import { flushSyncQueue, newClientUuid } from '../sync/orders';
import { openDialog } from '../ui/dialog';
import { el, noticeBanner, renderError, renderLoading, textField, toast } from '../ui/dom';

/**
 * Vista de comanda por mesa (RF-13 a RF-17): captura de ítems con modificadores,
 * envío a cocina, precuenta, traslado, fusión, anulación con merma y cola de
 * sincronización offline (CH-M03-03/06/07/08).
 */
export async function renderComanda(content: HTMLElement, params: string[]): Promise<void> {
  content.innerHTML = '';
  const tableId = Number(params[0] ?? '');
  if (!Number.isInteger(tableId) || tableId <= 0) {
    content.appendChild(el('h1', { class: 'page-title', text: 'Comanda' }));
    content.appendChild(el('a', { class: 'nav-link', href: '#/salon', text: '← Volver al salón' }));
    content.appendChild(el('p', { class: 'state-text', text: 'Mesa no válida. Vuelva al salón y seleccione una mesa.' }));
    return;
  }

  content.appendChild(el('h1', { class: 'page-title', text: `Comanda — Mesa #${tableId}` }));
  content.appendChild(el('a', { class: 'nav-link', href: '#/salon', text: '← Volver al salón' }));
  const region = el('div', { class: 'list-region' });
  content.appendChild(region);

  const user = getCurrentUser();
  const isAdmin = user?.role === 'admin';

  await load();

  /* ------------------------------ Carga de estado ------------------------------ */

  async function load(): Promise<void> {
    renderLoading(region, 'Cargando comanda…');
    try {
      const order = await getActiveOrder(tableId);
      renderOnline(order);
    } catch (error) {
      if (isOffline(error)) {
        const pending = await findPendingOrderByTable(tableId).catch(() => undefined);
        if (pending) renderOffline(pending);
        else renderOfflineOpenForm();
        return;
      }
      if (error instanceof ApiError && error.status === 404) {
        renderOpenForm();
        return;
      }
      renderError(region, errorMessage(error), () => void load());
    }
  }

  /** Guarda un espejo local de la comanda del servidor (clave `clientUuid`). */
  function mirrorOrder(order: OrderDto): void {
    const now = Date.now();
    void upsertOfflineOrder({
      clientUuid: order.clientUuid,
      serverId: order.id,
      tableId: order.tableId,
      userId: order.userId,
      dinersCount: order.dinersCount,
      clientName: order.clientName,
      clientTaxId: order.clientTaxId,
      status: order.status,
      items: order.items.map((item) => ({
        clientUuid: item.clientUuid,
        productId: item.productId,
        quantity: item.quantity,
        unitPrice: item.unitPrice,
        status: item.status,
        destinationArea: item.destinationArea,
        notes: item.notes,
        modifiers: item.modifiers.map((m) => ({
          modifierName: m.modifierName,
          additionalCost: m.additionalCost,
        })),
        updatedAt: Date.parse(item.updatedAt),
      })),
      updatedAt: now,
      createdAt: now,
      queuedAt: now,
      syncStatus: 'SYNCED',
      lastConflictMessage: null,
    }).catch(() => undefined);
  }

  /* ------------------------------ Comanda en línea ------------------------------ */

  function renderOnline(order: OrderDto): void {
    mirrorOrder(order);
    region.innerHTML = '';
    renderHeader(order);
    renderActions(order);
    renderItems(order);
    if (order.status === 'OPEN' || order.status === 'SENT') {
      renderAddItemForm(order);
    }
  }

  function renderHeader(order: OrderDto): void {
    const info = el('div', { class: 'toolbar' });
    info.appendChild(el('span', { class: 'badge badge-role', text: order.statusLabel }));
    info.appendChild(el('span', { text: `Mesonero: ${order.userFullName}` }));
    info.appendChild(el('span', { text: `Comensales: ${order.dinersCount}` }));
    if (order.clientName) info.appendChild(el('span', { text: `Cliente: ${order.clientName}` }));
    info.appendChild(el('span', { text: `Subtotal: ${order.subtotal.toFixed(2)}` }));
    info.appendChild(el('span', { text: `Ítems activos: ${order.itemsCount}` }));
    region.appendChild(info);
  }

  function renderActions(order: OrderDto): void {
    const editable = order.status === 'OPEN' || order.status === 'SENT';
    const actions = el('div', { class: 'toolbar' });
    if (editable && order.status === 'OPEN') {
      const sendBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Enviar a cocina' });
      sendBtn.addEventListener('click', () => void patchStatus(order, 'SENT'));
      actions.appendChild(sendBtn);
    }
    if (editable && isAdmin) {
      const prebillBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Precuenta' });
      prebillBtn.addEventListener('click', () => void patchStatus(order, 'PREBILL'));
      actions.appendChild(prebillBtn);
    }
    if (order.status === 'PREBILL') {
      // (M5) Enlace directo al panel de cobro de Caja.
      actions.appendChild(el('a', { class: 'btn btn-primary', href: `#/caja/${order.id}`, text: 'Ir a Caja a cobrar' }));
    }
    if (editable) {
      const transferBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Trasladar' });
      transferBtn.addEventListener('click', () => openTransferDialog(order));
      const mergeBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Fusionar aquí' });
      mergeBtn.addEventListener('click', () => openMergeDialog(order));
      const cancelBtn = el('button', { class: 'btn btn-danger', type: 'button', text: 'Anular comanda' });
      cancelBtn.addEventListener('click', () => openCancelOrderDialog(order));
      actions.append(transferBtn, mergeBtn, cancelBtn);
    }
    if (actions.childElementCount > 0) region.appendChild(actions);
  }

  function patchStatus(order: OrderDto, status: OrderStatus): Promise<void> {
    const request: OrderStatusUpdateRequest = { status };
    return patchOrderStatus(order.id, request)
      .then(() => {
        toast('Comanda actualizada.', 'success');
        void load();
      })
      .catch((error: unknown) => toast(errorMessage(error), 'error'));
  }

  function renderItems(order: OrderDto): void {
    if (order.items.length === 0) {
      region.appendChild(el('p', { class: 'state-text', text: 'La comanda no tiene ítems todavía.' }));
      return;
    }
    const table = el('table', { class: 'table' });
    const head = el('tr');
    for (const title of ['Producto', 'Cant.', 'P. Unit.', 'Total', 'Estado', 'Notas', 'Modificadores', 'Acciones']) {
      head.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [head]));
    const body = el('tbody');
    for (const item of order.items) body.appendChild(buildItemRow(order, item));
    table.appendChild(body);
    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function buildItemRow(order: OrderDto, item: OrderItemDto): HTMLElement {
    const tr = el('tr');
    tr.appendChild(el('td', { text: item.productName }));
    tr.appendChild(el('td', { text: String(item.quantity) }));
    tr.appendChild(el('td', { text: item.unitPrice.toFixed(2) }));
    tr.appendChild(el('td', { text: item.lineTotal.toFixed(2) }));
    const statusCell = el('td');
    const badgeClass = item.status === 'CANCELLED' ? 'badge badge-muted' : 'badge badge-ok';
    statusCell.appendChild(el('span', { class: badgeClass, text: item.statusLabel }));
    if (item.isWaste && item.wasteQuantity > 0) {
      statusCell.appendChild(el('span', { class: 'badge badge-muted', text: `Merma ${item.wasteQuantity}` }));
    }
    tr.appendChild(statusCell);
    tr.appendChild(el('td', { text: item.notes ?? '' }));
    const modifierNames = item.modifiers
      .map((m) => `${m.modifierName} (+${m.additionalCost.toFixed(2)})`)
      .join(', ');
    tr.appendChild(el('td', { text: modifierNames }));
    const actions = el('td', { class: 'cell-actions' });
    const editable = order.status === 'OPEN' || order.status === 'SENT';
    if (item.status !== 'CANCELLED' && editable) {
      const editBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Editar' });
      editBtn.addEventListener('click', () => openItemEditDialog(order, item));
      const cancelItemBtn = el('button', { class: 'btn btn-sm btn-danger', type: 'button', text: 'Anular' });
      cancelItemBtn.addEventListener('click', () => openItemCancelDialog(order, item));
      actions.append(editBtn, cancelItemBtn);
    }
    tr.appendChild(actions);
    return tr;
  }

  function openItemEditDialog(order: OrderDto, item: OrderItemDto): void {
    const handle = openDialog('Modificar ítem');
    const quantityField = textField('Cantidad', { type: 'number', value: String(item.quantity) });
    const notesField = textField('Notas (opcional)', { value: item.notes ?? '', maxlength: 255 });
    handle.body.append(quantityField.wrap, notesField.wrap);
    handle.body.appendChild(
      el('p', {
        class: 'dialog-text',
        text: 'Disminuir un ítem ya enviado a cocina exige motivo y autorización de un administrador.',
      }),
    );
    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const confirmBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Guardar' });
    handle.footer.append(cancelBtn, confirmBtn);
    cancelBtn.addEventListener('click', () => handle.close());
    confirmBtn.addEventListener('click', () => {
      const quantity = Number(quantityField.input.value);
      if (!Number.isInteger(quantity) || quantity < 1) {
        quantityField.setError('La cantidad debe ser mayor o igual a 1.');
        return;
      }
      const request: UpdateOrderItemRequest = {};
      if (quantity !== item.quantity) request.quantity = quantity;
      const notes = notesField.input.value.trim();
      if (notes !== (item.notes ?? '')) request.notes = notes;
      if (Object.keys(request).length === 0) {
        handle.close();
        return;
      }
      confirmBtn.disabled = true;
      void updateOrderItem(order.id, item.id, request)
        .then(() => {
          handle.close();
          toast('Ítem actualizado.', 'success');
          void load();
        })
        .catch((error: unknown) => {
          confirmBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
  }

  function openItemCancelDialog(order: OrderDto, item: OrderItemDto): void {
    const handle = openDialog('Anular ítem');
    handle.body.appendChild(
      el('p', {
        class: 'dialog-text',
        text: 'Si el ítem ya fue despachado, la anulación registra merma y exige motivo y autorización de un administrador.',
      }),
    );
    const reasonField = textField('Motivo (obligatorio si ya se preparó)', { maxlength: 255 });
    const authField = textField('ID del administrador que autoriza (si ya se preparó)', { type: 'number' });
    handle.body.append(reasonField.wrap, authField.wrap);
    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const confirmBtn = el('button', { class: 'btn btn-danger', type: 'button', text: 'Anular ítem' });
    handle.footer.append(cancelBtn, confirmBtn);
    cancelBtn.addEventListener('click', () => handle.close());
    confirmBtn.addEventListener('click', () => {
      const reason = reasonField.input.value.trim();
      const authRaw = authField.input.value.trim();
      const authorizedByUserId = authRaw !== '' ? Number(authRaw) : undefined;
      if (authorizedByUserId !== undefined && (!Number.isInteger(authorizedByUserId) || authorizedByUserId <= 0)) {
        authField.setError('Indique un ID de administrador válido o déjelo vacío.');
        return;
      }
      confirmBtn.disabled = true;
      void cancelOrderItem(order.id, item.id, reason.length > 0 ? reason : undefined, authorizedByUserId)
        .then(() => {
          handle.close();
          toast('Ítem anulado.', 'success');
          void load();
        })
        .catch((error: unknown) => {
          confirmBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
  }

  function renderAddItemForm(order: OrderDto): void {
    region.appendChild(el('h2', { class: 'page-title', text: 'Agregar ítem' }));
    const form = el('form', { class: 'dialog-form', novalidate: '' });
    const productSelect = el('select', { class: 'input', id: 'comanda-product-select' });
    form.appendChild(el('label', { for: 'comanda-product-select', text: 'Producto' }));
    form.appendChild(productSelect);
    const quantityField = textField('Cantidad', { type: 'number', value: '1' });
    const notesField = textField('Notas (opcional)', { maxlength: 255 });
    form.append(quantityField.wrap, notesField.wrap);
    form.appendChild(el('p', { class: 'page-subtitle', text: 'Modificadores (opcional)' }));
    const modifiersBox = el('div');
    const addModifierBtn = el('button', { class: 'btn btn-ghost btn-sm', type: 'button', text: '+ Modificador' });
    form.append(modifiersBox, addModifierBtn);
    const submitBtn = el('button', { class: 'btn btn-primary', type: 'submit', text: 'Agregar ítem' });
    form.appendChild(submitBtn);
    region.appendChild(form);

    const catalog: { id: number; basePrice: number }[] = [];
    void loadProductOptions(productSelect, catalog);

    addModifierBtn.addEventListener('click', () => {
      const row = el('div', { class: 'toolbar' });
      const nameField = textField('Nombre', { placeholder: 'Ej. Extra queso', maxlength: 100 });
      const costField = textField('Costo adicional', { type: 'number', value: '0' });
      const removeBtn = el('button', { class: 'btn btn-ghost btn-sm', type: 'button', text: 'Quitar' });
      removeBtn.addEventListener('click', () => row.remove());
      row.append(nameField.wrap, costField.wrap, removeBtn);
      modifiersBox.appendChild(row);
    });

    form.addEventListener('submit', (event) => {
      event.preventDefault();
      const productId = Number(productSelect.value);
      if (!Number.isInteger(productId) || productId <= 0) {
        toast('Seleccione un producto válido.', 'error');
        return;
      }
      const quantity = Number(quantityField.input.value);
      if (!Number.isInteger(quantity) || quantity < 1) {
        quantityField.setError('La cantidad debe ser mayor o igual a 1.');
        return;
      }
      const modifiers: ModifierInput[] = [];
      for (const row of Array.from(modifiersBox.children)) {
        const inputs = row.querySelectorAll('input');
        const nameInput = inputs[0];
        const costInput = inputs[1];
        if (!nameInput || !costInput) continue;
        const modifierName = nameInput.value.trim();
        if (modifierName.length === 0) continue;
        const cost = Number(costInput.value);
        const modifier: ModifierInput = { modifierName };
        if (Number.isFinite(cost) && cost > 0) modifier.additionalCost = cost;
        modifiers.push(modifier);
      }
      const request: AddOrderItemRequest = { clientUuid: newClientUuid(), productId, quantity };
      const selectedProduct = catalog.find((entry) => entry.id === productId);
      if (selectedProduct) request.unitPrice = selectedProduct.basePrice;
      const notes = notesField.input.value.trim();
      if (notes.length > 0) request.notes = notes;
      if (modifiers.length > 0) request.modifiers = modifiers;
      submitBtn.disabled = true;
      void addOrderItem(order.id, request)
        .then(() => {
          toast('Ítem agregado.', 'success');
          void load();
        })
        .catch((error: unknown) => {
          submitBtn.disabled = false;
          if (isOffline(error)) {
            void enqueueItemOffline(order, request)
              .then(() => toast('Sin conexión: ítem guardado en la cola de sincronización.', 'info'))
              .catch(() => toast('No se pudo guardar el ítem localmente.', 'error'));
            return;
          }
          toast(errorMessage(error), 'error');
        });
    });
  }

  async function loadProductOptions(
    productSelect: HTMLSelectElement,
    catalog: { id: number; basePrice: number }[],
  ): Promise<void> {
    try {
      const products = await apiRequest<
        { id: number; name: string; basePrice: number; isComposite: boolean }[]
      >('/products?isActive=true');
      for (const product of products) {
        catalog.push({ id: product.id, basePrice: product.basePrice });
        productSelect.appendChild(
          el('option', {
            value: String(product.id),
            text: `${product.name}${product.isComposite ? ' (compuesto)' : ''} — ${product.basePrice.toFixed(2)}`,
          }),
        );
      }
      if (catalog.length === 0) {
        productSelect.appendChild(el('option', { value: '', text: 'No hay productos activos' }));
      }
    } catch (error) {
      productSelect.appendChild(el('option', { value: '', text: 'Catálogo no disponible' }));
      if (!isOffline(error)) toast(errorMessage(error), 'error');
    }
  }

  /** Sin conexión: agrega el ítem a la comanda local encolada (clave `clientUuid`). */
  async function enqueueItemOffline(order: OrderDto, request: AddOrderItemRequest): Promise<void> {
    const now = Date.now();
    const existing = await getOfflineOrder(order.clientUuid);
    const record: OfflineOrderRecord = existing ?? {
      clientUuid: order.clientUuid,
      serverId: order.id,
      tableId: order.tableId,
      userId: order.userId,
      dinersCount: order.dinersCount,
      clientName: order.clientName,
      clientTaxId: order.clientTaxId,
      status: order.status,
      items: [],
      updatedAt: now,
      createdAt: now,
      queuedAt: now,
      syncStatus: 'PENDING',
      lastConflictMessage: null,
    };
    record.items = record.items.filter((i) => i.clientUuid !== request.clientUuid);
    record.items.push({
      clientUuid: request.clientUuid,
      productId: request.productId,
      quantity: request.quantity,
      unitPrice: request.unitPrice ?? 0,
      status: 'PENDING',
      destinationArea: request.destinationArea ?? null,
      notes: request.notes ?? null,
      modifiers: (request.modifiers ?? []).map((m) => ({
        modifierName: m.modifierName,
        additionalCost: m.additionalCost ?? 0,
      })),
      updatedAt: now,
    });
    record.status = 'OPEN';
    record.updatedAt = now;
    record.queuedAt = now;
    record.syncStatus = 'PENDING';
    await upsertOfflineOrder(record);
  }

  function openTransferDialog(order: OrderDto): void {
    const handle = openDialog('Trasladar comanda');
    const targetField = textField('ID de la mesa destino', { type: 'number', placeholder: 'Ej. 7' });
    handle.body.appendChild(targetField.wrap);
    const targetUserField = isAdmin
      ? textField('ID del mesonero destino (opcional, solo admin)', { type: 'number' })
      : null;
    if (targetUserField) handle.body.appendChild(targetUserField.wrap);
    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const confirmBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Trasladar' });
    handle.footer.append(cancelBtn, confirmBtn);
    cancelBtn.addEventListener('click', () => handle.close());
    confirmBtn.addEventListener('click', () => {
      const targetTableId = Number(targetField.input.value);
      if (!Number.isInteger(targetTableId) || targetTableId <= 0) {
        targetField.setError('Indique el ID de la mesa destino.');
        return;
      }
      targetField.setError(null);
      const request: OrderTransferRequest = { targetTableId };
      if (targetUserField) {
        const targetUserId = Number(targetUserField.input.value);
        if (targetUserField.input.value.trim() !== '' && Number.isInteger(targetUserId) && targetUserId > 0) {
          request.targetUserId = targetUserId;
        }
      }
      confirmBtn.disabled = true;
      void transferOrder(order.id, request)
        .then((moved) => {
          handle.close();
          toast(`Comanda trasladada a la mesa ${moved.tableNumberIdentifier}.`, 'success');
          if (moved.tableId !== tableId) {
            window.location.hash = `#/comanda/${moved.tableId}`;
          } else {
            void load();
          }
        })
        .catch((error: unknown) => {
          confirmBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
  }

  function openMergeDialog(order: OrderDto): void {
    const handle = openDialog('Fusionar comanda aquí');
    handle.body.appendChild(
      el('p', {
        class: 'dialog-text',
        text: 'Los ítems de la comanda origen se suman a esta comanda; la comanda origen queda anulada.',
      }),
    );
    const sourceField = textField('ID de la comanda origen', { type: 'number', placeholder: 'Ej. 12' });
    handle.body.appendChild(sourceField.wrap);
    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const confirmBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Fusionar' });
    handle.footer.append(cancelBtn, confirmBtn);
    cancelBtn.addEventListener('click', () => handle.close());
    confirmBtn.addEventListener('click', () => {
      const sourceOrderId = Number(sourceField.input.value);
      if (!Number.isInteger(sourceOrderId) || sourceOrderId <= 0) {
        sourceField.setError('Indique el ID de la comanda origen.');
        return;
      }
      sourceField.setError(null);
      confirmBtn.disabled = true;
      void mergeOrders(order.id, { sourceOrderId })
        .then(() => {
          handle.close();
          toast('Comandas fusionadas.', 'success');
          void load();
        })
        .catch((error: unknown) => {
          confirmBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
  }

  function openCancelOrderDialog(order: OrderDto): void {
    const handle = openDialog('Anular comanda');
    const reasonField = textField('Motivo de anulación (obligatorio)', { maxlength: 255 });
    handle.body.appendChild(reasonField.wrap);
    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const confirmBtn = el('button', { class: 'btn btn-danger', type: 'button', text: 'Anular comanda' });
    handle.footer.append(cancelBtn, confirmBtn);
    cancelBtn.addEventListener('click', () => handle.close());
    confirmBtn.addEventListener('click', () => {
      const reason = reasonField.input.value.trim();
      if (reason.length === 0) {
        reasonField.setError('El motivo de anulación es obligatorio.');
        return;
      }
      reasonField.setError(null);
      confirmBtn.disabled = true;
      void patchOrderStatus(order.id, { status: 'CANCELLED', reason })
        .then(() => {
          handle.close();
          toast('Comanda anulada.', 'success');
          void load();
        })
        .catch((error: unknown) => {
          confirmBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
  }

  /* ------------------------------ Apertura en línea ------------------------------ */

  function renderOpenForm(): void {
    region.innerHTML = '';
    region.appendChild(el('p', { class: 'page-subtitle', text: 'La mesa no tiene una comanda activa.' }));
    const form = el('form', { class: 'dialog-form', novalidate: '' });
    const dinersField = textField('Comensales', { type: 'number', value: '1' });
    const nameField = textField('Nombre del cliente (opcional)', { maxlength: 150 });
    const taxIdField = textField('Identificación fiscal (opcional)', { maxlength: 30 });
    form.append(dinersField.wrap, nameField.wrap, taxIdField.wrap);
    const submitBtn = el('button', { class: 'btn btn-primary', type: 'submit', text: 'Abrir comanda' });
    form.appendChild(submitBtn);
    region.appendChild(form);
    form.addEventListener('submit', (event) => {
      event.preventDefault();
      const diners = Number(dinersField.input.value);
      const dinersCount = Number.isFinite(diners) && diners >= 1 ? Math.floor(diners) : 1;
      const payload: OpenOrderRequest = { clientUuid: newClientUuid(), tableId, dinersCount };
      const clientName = nameField.input.value.trim();
      const clientTaxId = taxIdField.input.value.trim();
      if (clientName.length > 0) payload.clientName = clientName;
      if (clientTaxId.length > 0) payload.clientTaxId = clientTaxId;
      submitBtn.disabled = true;
      void openOrder(payload)
        .then(() => {
          toast('Comanda abierta.', 'success');
          void load();
        })
        .catch((error: unknown) => {
          submitBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
  }

  /* ------------------------------ Modo offline ------------------------------ */

  function renderOfflineOpenForm(): void {
    region.innerHTML = '';
    region.appendChild(
      noticeBanner('warn', 'Sin conexión: la comanda se abrirá localmente y se sincronizará cuando vuelva la red.'),
    );
    const form = el('form', { class: 'dialog-form', novalidate: '' });
    const dinersField = textField('Comensales', { type: 'number', value: '1' });
    const nameField = textField('Nombre del cliente (opcional)', { maxlength: 150 });
    form.append(dinersField.wrap, nameField.wrap);
    const submitBtn = el('button', { class: 'btn btn-primary', type: 'submit', text: 'Abrir comanda offline' });
    form.appendChild(submitBtn);
    region.appendChild(form);
    form.addEventListener('submit', (event) => {
      event.preventDefault();
      if (!user) {
        toast('Sesión no disponible.', 'error');
        return;
      }
      const diners = Number(dinersField.input.value);
      const dinersCount = Number.isFinite(diners) && diners >= 1 ? Math.floor(diners) : 1;
      const clientName = nameField.input.value.trim();
      const now = Date.now();
      const record: OfflineOrderRecord = {
        clientUuid: newClientUuid(),
        serverId: null,
        tableId,
        userId: user.id,
        dinersCount,
        clientName: clientName.length > 0 ? clientName : null,
        clientTaxId: null,
        status: 'OPEN',
        items: [],
        updatedAt: now,
        createdAt: now,
        queuedAt: now,
        syncStatus: 'PENDING',
        lastConflictMessage: null,
      };
      void upsertOfflineOrder(record)
        .then(() => {
          toast('Comanda encolada localmente.', 'success');
          void load();
        })
        .catch(() => toast('No se pudo guardar la comanda localmente.', 'error'));
    });
  }

  function renderOffline(record: OfflineOrderRecord): void {
    region.innerHTML = '';
    region.appendChild(
      noticeBanner(
        'warn',
        `Sin conexión: comanda local en cola (${record.items.length} ítem(s)). Estado: ${record.status}.`,
      ),
    );
    if (record.lastConflictMessage) {
      region.appendChild(noticeBanner('info', `Último conflicto: ${record.lastConflictMessage}`));
    }
    const syncBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Intentar sincronizar ahora' });
    syncBtn.addEventListener('click', () => {
      syncBtn.disabled = true;
      void flushSyncQueue()
        .then((summary) => {
          toast(
            `Sincronizadas: ${summary.applied.length}; conflictos: ${summary.conflicts.length}.`,
            summary.conflicts.length > 0 ? 'error' : 'success',
          );
          void load();
        })
        .catch((error: unknown) => {
          syncBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
    region.appendChild(syncBtn);

    const itemsTable = el('table', { class: 'table' });
    const itemsHead = el('tr');
    for (const title of ['Producto (id)', 'Cant.', 'P. Unit.', 'Estado', 'Notas', 'Modificadores']) {
      itemsHead.appendChild(el('th', { scope: 'col', text: title }));
    }
    itemsTable.appendChild(el('thead', {}, [itemsHead]));
    const itemsBody = el('tbody');
    for (const item of record.items) {
      const tr = el('tr');
      tr.appendChild(el('td', { text: String(item.productId) }));
      tr.appendChild(el('td', { text: String(item.quantity) }));
      tr.appendChild(el('td', { text: item.unitPrice.toFixed(2) }));
      tr.appendChild(el('td', { text: item.status }));
      tr.appendChild(el('td', { text: item.notes ?? '' }));
      tr.appendChild(el('td', { text: item.modifiers.map((m) => m.modifierName).join(', ') }));
      itemsBody.appendChild(tr);
    }
    itemsTable.appendChild(itemsBody);
    region.appendChild(el('div', { class: 'table-wrap' }, [itemsTable]));

    const form = el('form', { class: 'dialog-form', novalidate: '' });
    const productIdField = textField('ID del producto', { type: 'number' });
    const quantityField = textField('Cantidad', { type: 'number', value: '1' });
    const priceField = textField('Precio unitario', { type: 'number', value: '0' });
    const notesField = textField('Notas (opcional)', { maxlength: 255 });
    form.append(productIdField.wrap, quantityField.wrap, priceField.wrap, notesField.wrap);
    const submitBtn = el('button', { class: 'btn btn-primary', type: 'submit', text: 'Agregar ítem (offline)' });
    form.appendChild(submitBtn);
    region.appendChild(form);
    form.addEventListener('submit', (event) => {
      event.preventDefault();
      const productId = Number(productIdField.input.value);
      const quantity = Number(quantityField.input.value);
      const unitPrice = Number(priceField.input.value);
      if (!Number.isInteger(productId) || productId <= 0) {
        productIdField.setError('Indique un ID de producto válido.');
        return;
      }
      if (!Number.isInteger(quantity) || quantity < 1) {
        quantityField.setError('La cantidad debe ser mayor o igual a 1.');
        return;
      }
      const now = Date.now();
      record.items.push({
        clientUuid: newClientUuid(),
        productId,
        quantity,
        unitPrice: Number.isFinite(unitPrice) && unitPrice > 0 ? unitPrice : 0,
        status: 'PENDING',
        destinationArea: null,
        notes: notesField.input.value.trim().length > 0 ? notesField.input.value.trim() : null,
        modifiers: [],
        updatedAt: now,
      });
      record.updatedAt = now;
      record.queuedAt = now;
      void upsertOfflineOrder(record)
        .then(() => {
          toast('Ítem agregado a la comanda local.', 'success');
          void load();
        })
        .catch(() => toast('No se pudo guardar el ítem localmente.', 'error'));
    });
  }
}
