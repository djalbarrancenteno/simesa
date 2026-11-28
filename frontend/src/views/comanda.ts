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
import { listPromotions } from '../api/promotions';
import { listTables } from '../api/tables';
import type {
  AddOrderItemRequest,
  ModifierInput,
  OpenOrderRequest,
  OrderDto,
  OrderItemDto,
  OrderStatus,
  OrderStatusUpdateRequest,
  OrderTransferRequest,
  PromotionDto,
  UpdateOrderItemRequest,
} from '../api/types';
import { getCurrentUser } from '../auth/session';
import { findPendingOrderByTable, getOfflineOrder, upsertOfflineOrder } from '../db';
import type { OfflineOrderRecord } from '../db';
import { flushSyncQueue, newClientUuid } from '../sync/orders';
import { openDialog } from '../ui/dialog';
import { el, noticeBanner, renderError, renderLoading, textField, toast } from '../ui/dom';

/**
 * Toma de comanda por mesa: captura de ítems con modificadores y guarniciones,
 * envío a cocina, precuenta, traslado, fusión y anulaciones con autorización
 * del administrador. Respeta la custodia de cada comanda: si la atiende otro
 * mesonero, la vista queda en solo lectura salvo para el administrador.
 */

/** Opciones de montaje de la vista de comanda. */
export interface ComandaOptions {
  /** Montaje incrustado (panel de detalle del salón). */
  embedded?: boolean;
  /** Al cerrar el panel incrustado (botón «Cerrar»). */
  onClosePanel?: () => void;
}

/* ------------------------- Promociones vigentes ------------------------- */

const WEEKDAY_CODES = ['SUN', 'MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT'] as const;

/** true si la promoción está vigente AHORA (fecha, día y franja horaria). */
function isPromotionLive(promo: PromotionDto, now: Date): boolean {
  if (!promo.isActive) return false;
  const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
  if (promo.startDate > today || promo.endDate < today) return false;
  const dayCode = WEEKDAY_CODES[now.getDay()];
  const days = (promo.daysOfWeek ?? '').toUpperCase().split(',').map((d) => d.trim());
  if (days.length > 0 && !days.includes(dayCode)) return false;
  const minutes = now.getHours() * 60 + now.getMinutes();
  const toMinutes = (value: string): number => {
    const [h, m] = value.split(':');
    return Number(h) * 60 + Number(m ?? '0');
  };
  return minutes >= toMinutes(promo.timeStart) && minutes <= toMinutes(promo.timeEnd);
}

/** Precio promocional de un producto; null si no aplica ninguna tarifa. */
function promotionPrice(
  basePrice: number,
  productId: number,
  categoryId: number | undefined,
  promos: readonly PromotionDto[],
  now: Date,
): { price: number; promo: PromotionDto } | null {
  let best: { price: number; promo: PromotionDto } | null = null;
  for (const promo of promos) {
    if (!isPromotionLive(promo, now)) continue;
    const matches =
      (promo.targetType === 'product' && promo.targetId === productId) ||
      (promo.targetType === 'category' && categoryId !== undefined && promo.targetId === categoryId);
    if (!matches) continue;
    const price =
      promo.discountType === 'percentage'
        ? basePrice * (1 - promo.discountValue / 100)
        : basePrice - promo.discountValue;
    const safePrice = Math.max(price, 0.01);
    if (best === null || safePrice < best.price) {
      best = { price: safePrice, promo };
    }
  }
  return best;
}

/* ------------------------------ Vista principal ------------------------- */

export async function renderComanda(
  content: HTMLElement,
  params: string[],
  options: ComandaOptions = {},
): Promise<void> {
  content.innerHTML = '';
  const tableId = Number(params[0] ?? '');
  if (!Number.isInteger(tableId) || tableId <= 0) {
    content.appendChild(el('h1', { class: 'page-title', text: 'Comanda' }));
    content.appendChild(el('a', { class: 'btn btn-ghost', href: '#/salon', text: '← Volver al salón' }));
    content.appendChild(
      el('p', { class: 'state-text', text: 'Mesa no válida. Vuelva al salón y seleccione una mesa.' }),
    );
    return;
  }

  const user = getCurrentUser();
  const isAdmin = user?.role === 'admin';
  /** Mesonero y administrador pueden operar la comanda; el cajero solo consulta. */
  const canOperate = user?.role === 'admin' || user?.role === 'waiter';

  const region = el('div', { class: 'comanda-region' });
  content.appendChild(region);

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

  /** Custodia de la comanda: solo el mesonero que la abrió (o el admin) edita. */
  function hasCustody(order: OrderDto): boolean {
    if (!user) return false;
    return isAdmin || order.userId === user.id;
  }

  /* ------------------------------ Comanda en línea ------------------------------ */

  function renderOnline(order: OrderDto): void {
    mirrorOrder(order);
    region.innerHTML = '';
    const editableStatus = order.status === 'OPEN' || order.status === 'SENT';
    const canEdit = canOperate && editableStatus && hasCustody(order);

    if (!isAdmin && canOperate && !hasCustody(order)) {
      region.appendChild(
        noticeBanner(
          'warn',
          `Esta comanda está siendo atendida por ${order.userFullName}. Para modificarla, solicite la reasignación a un administrador.`,
        ),
      );
    }

    renderHeader(order);
    renderActions(order, canEdit);
    renderItems(order, canEdit);
    if (canEdit) renderAddItemForm(order);
  }

  function renderHeader(order: OrderDto): void {
    const head = el('div', { class: 'order-head' });
    head.appendChild(el('span', { class: 'badge badge-role', text: order.statusLabel }));
    if (options.embedded && options.onClosePanel) {
      const closeBtn = el('button', {
        class: 'btn btn-ghost btn-sm',
        type: 'button',
        text: 'Cerrar',
        title: 'Cerrar el detalle de la comanda',
      });
      closeBtn.addEventListener('click', () => options.onClosePanel?.());
      head.appendChild(closeBtn);
    }
    region.appendChild(head);

    const summary = el('div', { class: 'order-summary' }, [
      el('span', { text: `Mesa ${order.tableNumberIdentifier}` }),
      el('span', { text: `Atiende: ${order.userFullName}` }),
      el('span', { text: `Comensales: ${order.dinersCount}` }),
      el('span', { text: `Subtotal: ${order.subtotal.toFixed(2)} Bs` }),
      el('span', { text: `Ítems: ${order.itemsCount}` }),
    ]);
    if (order.clientName) summary.appendChild(el('span', { text: `Cliente: ${order.clientName}` }));
    region.appendChild(summary);
  }

  function renderActions(order: OrderDto, canEdit: boolean): void {
    const actions = el('div', { class: 'toolbar toolbar-start' });

    if (canEdit && order.status === 'OPEN') {
      const sendBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Enviar a cocina' });
      sendBtn.addEventListener('click', () => void patchStatus(order, 'SENT'));
      actions.appendChild(sendBtn);
    }
    if (canOperate && (order.status === 'OPEN' || order.status === 'SENT') && isAdmin) {
      const prebillBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Solicitar precuenta' });
      prebillBtn.addEventListener('click', () => void patchStatus(order, 'PREBILL'));
      actions.appendChild(prebillBtn);
    }
    if (order.status === 'PREBILL') {
      // La precuenta sellada y el cobro se gestionan en Caja.
      if (user?.role === 'admin' || user?.role === 'cashier') {
        actions.appendChild(
          el('a', { class: 'btn btn-primary', href: `#/caja/${order.id}`, text: 'Ir a Caja a cobrar' }),
        );
      } else {
        actions.appendChild(
          el('span', { class: 'badge badge-warn', text: 'Cuenta por cobrar — acuda a Caja' }),
        );
      }
    }
    if (order.status === 'PAID') {
      actions.appendChild(el('span', { class: 'badge badge-ok', text: 'Cobrada' }));
    }
    if (canEdit) {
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

  /* ------------------------------ Ítems ------------------------------ */

  function renderItems(order: OrderDto, canEdit: boolean): void {
    if (order.items.length === 0) {
      region.appendChild(el('p', { class: 'state-text', text: 'La comanda aún no tiene productos.' }));
      return;
    }
    const table = el('table', { class: 'table' });
    const head = el('tr');
    for (const title of ['Producto', 'Cant.', 'P. Unit.', 'Total', 'Estado', 'Notas', 'Modificadores', 'Acciones']) {
      head.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [head]));
    const body = el('tbody');
    for (const item of order.items) body.appendChild(buildItemRow(order, item, canEdit));
    table.appendChild(body);
    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function buildItemRow(order: OrderDto, item: OrderItemDto, canEdit: boolean): HTMLElement {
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
    if (item.status !== 'CANCELLED' && canEdit) {
      const editBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Editar' });
      editBtn.addEventListener('click', () => openItemEditDialog(order, item));
      const cancelItemBtn = el('button', { class: 'btn btn-sm btn-danger', type: 'button', text: 'Anular' });
      cancelItemBtn.addEventListener('click', () => openItemCancelDialog(order, item));
      actions.append(editBtn, cancelItemBtn);
    }
    tr.appendChild(actions);
    return tr;
  }

  /** Campos de autorización de administrador para anulaciones/reducciones. */
  function appendAuthorizationFields(host: HTMLElement, needsAuth: boolean): {
    getAuthorizedByUserId: () => number | undefined;
  } {
    if (!needsAuth) {
      return { getAuthorizedByUserId: () => undefined };
    }
    if (isAdmin && user) {
      host.appendChild(
        el('p', {
          class: 'muted',
          text: `La anulación queda autorizada por su sesión de administrador (${user.fullName}).`,
        }),
      );
      return { getAuthorizedByUserId: () => user.id };
    }
    const authField = textField('Identificador del administrador que autoriza', {
      type: 'number',
      placeholder: 'Lo encuentra en Administración › Usuarios',
    });
    host.appendChild(authField.wrap);
    return {
      getAuthorizedByUserId: () => {
        const raw = authField.input.value.trim();
        if (raw === '') return undefined;
        const parsed = Number(raw);
        return Number.isInteger(parsed) && parsed > 0 ? parsed : -1;
      },
    };
  }

  function openItemEditDialog(order: OrderDto, item: OrderItemDto): void {
    const handle = openDialog('Modificar producto de la comanda');
    const quantityField = textField('Cantidad', { type: 'number', value: String(item.quantity) });
    const notesField = textField('Notas para cocina (opcional)', { value: item.notes ?? '', maxlength: 255 });
    handle.body.append(quantityField.wrap, notesField.wrap);

    const diminishNeedsAuth = item.status !== 'PENDING' && item.status !== 'CANCELLED';
    if (diminishNeedsAuth) {
      handle.body.appendChild(
        el('p', {
          class: 'dialog-text',
          text: 'Este producto ya fue enviado a preparación: reducir su cantidad exige motivo y autorización de un administrador.',
        }),
      );
      const reasonField = textField('Motivo (obligatorio si reduce la cantidad)', { maxlength: 255 });
      handle.body.appendChild(reasonField.wrap);
      const auth = appendAuthorizationFields(handle.body, true);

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
        quantityField.setError(null);
        const request: UpdateOrderItemRequest = {};
        if (quantity !== item.quantity) request.quantity = quantity;
        const notes = notesField.input.value.trim();
        if (notes !== (item.notes ?? '')) request.notes = notes;
        if (quantity < item.quantity) {
          const reason = reasonField.input.value.trim();
          const authorizedByUserId = auth.getAuthorizedByUserId();
          if (reason.length === 0) {
            reasonField.setError('Indique el motivo de la reducción.');
            return;
          }
          if (authorizedByUserId === -1) {
            toast('Indique un identificador de administrador válido.', 'error');
            return;
          }
          request.reason = reason;
          if (authorizedByUserId !== undefined) request.authorizedByUserId = authorizedByUserId;
        }
        if (Object.keys(request).length === 0) {
          handle.close();
          return;
        }
        confirmBtn.disabled = true;
        void updateOrderItem(order.id, item.id, request)
          .then(() => {
            handle.close();
            toast('Producto actualizado.', 'success');
            void load();
          })
          .catch((error: unknown) => {
            confirmBtn.disabled = false;
            toast(errorMessage(error), 'error');
          });
      });
      return;
    }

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
          toast('Producto actualizado.', 'success');
          void load();
        })
        .catch((error: unknown) => {
          confirmBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
  }

  function openItemCancelDialog(order: OrderDto, item: OrderItemDto): void {
    const alreadyPreparing = item.status !== 'PENDING' && item.status !== 'CANCELLED';
    const handle = openDialog('Anular producto de la comanda');
    handle.body.appendChild(
      el('p', {
        class: 'dialog-text',
        text: alreadyPreparing
          ? 'Este producto ya fue enviado a preparación: la anulación registra la merma y exige motivo y autorización de un administrador.'
          : 'El producto se quita de la comanda. Mientras la comanda esté en borrador esta anulación es libre.',
      }),
    );
    const reasonField = textField('Motivo de la anulación', { maxlength: 255 });
    handle.body.appendChild(reasonField.wrap);
    const auth = appendAuthorizationFields(handle.body, alreadyPreparing);

    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const confirmBtn = el('button', { class: 'btn btn-danger', type: 'button', text: 'Anular producto' });
    handle.footer.append(cancelBtn, confirmBtn);
    cancelBtn.addEventListener('click', () => handle.close());
    confirmBtn.addEventListener('click', () => {
      const reason = reasonField.input.value.trim();
      const authorizedByUserId = auth.getAuthorizedByUserId();
      if (alreadyPreparing && reason.length === 0) {
        reasonField.setError('El motivo es obligatorio en este caso.');
        return;
      }
      reasonField.setError(null);
      if (authorizedByUserId === -1) {
        toast('Indique un identificador de administrador válido.', 'error');
        return;
      }
      confirmBtn.disabled = true;
      void cancelOrderItem(
        order.id,
        item.id,
        reason.length > 0 ? reason : undefined,
        authorizedByUserId !== -1 ? authorizedByUserId : undefined,
      )
        .then(() => {
          handle.close();
          toast('Producto anulado.', 'success');
          void load();
        })
        .catch((error: unknown) => {
          confirmBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
  }

  /* ------------------------------ Agregar productos ------------------------------ */

  interface CatalogEntry {
    id: number;
    name: string;
    basePrice: number;
    categoryId?: number;
    isComposite: boolean;
    available: boolean;
    promoPrice: number | null;
    promoName: string | null;
  }

  function renderAddItemForm(order: OrderDto): void {
    region.appendChild(el('h2', { class: 'section-title', text: 'Agregar productos' }));
    const form = el('form', { class: 'dialog-form', novalidate: '' });
    const productSelect = el('select', { class: 'input', id: 'comanda-product-select' });
    form.appendChild(el('label', { for: 'comanda-product-select', text: 'Producto del menú' }));
    form.appendChild(productSelect);
    const quantityField = textField('Cantidad', { type: 'number', value: '1' });
    const notesField = textField('Notas para cocina / guarniciones (opcional)', { maxlength: 255 });
    form.append(quantityField.wrap, notesField.wrap);
    form.appendChild(el('p', { class: 'page-subtitle', text: 'Acompañamientos y extras (opcional)' }));
    const modifiersBox = el('div');
    const addModifierBtn = el('button', { class: 'btn btn-ghost btn-sm', type: 'button', text: '+ Acompañamiento o extra' });
    form.append(modifiersBox, addModifierBtn);
    const pricePreview = el('p', { class: 'muted', 'aria-live': 'polite' });
    form.appendChild(pricePreview);
    const submitBtn = el('button', { class: 'btn btn-primary', type: 'submit', text: 'Agregar a la comanda' });
    form.appendChild(submitBtn);
    region.appendChild(form);

    const catalog: CatalogEntry[] = [];
    void loadProductOptions(productSelect, catalog, pricePreview);

    productSelect.addEventListener('change', () => updatePricePreview());
    function updatePricePreview(): void {
      const entry = catalog.find((c) => c.id === Number(productSelect.value));
      if (!entry) {
        pricePreview.textContent = '';
        return;
      }
      if (entry.promoPrice !== null) {
        pricePreview.textContent = `Precio promocional vigente: ${entry.promoPrice.toFixed(2)} Bs (${entry.promoName}).`;
      } else {
        pricePreview.textContent = `Precio: ${entry.basePrice.toFixed(2)} Bs.`;
      }
    }

    addModifierBtn.addEventListener('click', () => {
      const row = el('div', { class: 'toolbar toolbar-start' });
      const nameField = textField('Nombre (ej. extra queso)', { maxlength: 100 });
      const costField = textField('Costo adicional', { type: 'number', value: '0' });
      const removeBtn = el('button', { class: 'btn btn-ghost btn-sm', type: 'button', text: 'Quitar' });
      removeBtn.addEventListener('click', () => row.remove());
      row.append(nameField.wrap, costField.wrap, removeBtn);
      modifiersBox.appendChild(row);
    });

    form.addEventListener('submit', (event) => {
      event.preventDefault();
      const entry = catalog.find((c) => c.id === Number(productSelect.value));
      if (!entry || !Number.isInteger(entry.id) || entry.id <= 0) {
        toast('Seleccione un producto del menú.', 'error');
        return;
      }
      if (!entry.available) {
        toast('Ese producto está agotado en este momento.', 'error');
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
      const request: AddOrderItemRequest = { clientUuid: newClientUuid(), productId: entry.id, quantity };
      // Tarifa vigente: precio base o promoción programada activa hoy.
      request.unitPrice = entry.promoPrice !== null ? entry.promoPrice : entry.basePrice;
      const notes = notesField.input.value.trim();
      if (notes.length > 0) request.notes = notes;
      if (modifiers.length > 0) request.modifiers = modifiers;
      submitBtn.disabled = true;
      void addOrderItem(order.id, request)
        .then(() => {
          toast('Producto agregado a la comanda.', 'success');
          void load();
        })
        .catch((error: unknown) => {
          submitBtn.disabled = false;
          if (isOffline(error)) {
            void enqueueItemOffline(order, request)
              .then(() => toast('Sin conexión: producto guardado para sincronizar.', 'info'))
              .catch(() => toast('No se pudo guardar el producto localmente.', 'error'));
            return;
          }
          toast(errorMessage(error), 'error');
        });
    });
  }

  async function loadProductOptions(
    productSelect: HTMLSelectElement,
    catalog: CatalogEntry[],
    pricePreview: HTMLElement,
  ): Promise<void> {
    try {
      const [products, promos] = await Promise.all([
        apiRequest<
          {
            id: number;
            name: string;
            basePrice: number;
            categoryId: number;
            isComposite: boolean;
            available: boolean;
          }[]
        >('/products?isActive=true'),
        listPromotions({ isActive: true }).catch(() => [] as PromotionDto[]),
      ]);
      const now = new Date();
      for (const product of products) {
        const promoHit = promotionPrice(product.basePrice, product.id, product.categoryId, promos, now);
        catalog.push({
          id: product.id,
          name: product.name,
          basePrice: product.basePrice,
          categoryId: product.categoryId,
          isComposite: product.isComposite,
          available: product.available,
          promoPrice: promoHit ? Number(promoHit.price.toFixed(2)) : null,
          promoName: promoHit ? promoHit.promo.name : null,
        });
        const labelPrice = promoHit ? promoHit.price.toFixed(2) : product.basePrice.toFixed(2);
        const option = el('option', {
          value: String(product.id),
          text:
            `${product.name}${product.isComposite ? ' (preparación)' : ''} — ${labelPrice} Bs` +
            (promoHit ? ` · ${promoHit.promo.name}` : ''),
        });
        if (!product.available) {
          option.disabled = true;
          option.textContent += ' · Agotado';
        }
        productSelect.appendChild(option);
      }
      if (catalog.length === 0) {
        productSelect.appendChild(el('option', { value: '', text: 'No hay productos activos en el menú' }));
      }
      if (catalog.length > 0) {
        const first = catalog.find((c) => c.available) ?? catalog[0];
        productSelect.value = String(first.id);
        const entry = catalog.find((c) => c.id === first.id);
        if (entry?.promoPrice) {
          pricePreview.textContent = `Precio promocional vigente: ${entry.promoPrice.toFixed(2)} Bs (${entry.promoName}).`;
        }
      }
    } catch (error) {
      productSelect.appendChild(el('option', { value: '', text: 'Menú no disponible en este momento' }));
      if (!isOffline(error)) toast(errorMessage(error), 'error');
    }
  }

  /** Sin conexión: agrega el producto a la comanda local encolada. */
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

  /* ------------------------------ Traslado y fusión ------------------------------ */

  function openTransferDialog(order: OrderDto): void {
    void listTables({ isActive: true })
      .then((tables) => {
        const handle = openDialog('Trasladar comanda');
        const targetOptions = tables
          .filter((t) => t.id !== order.tableId && (t.status === 'AVAILABLE' || t.status === 'RESERVED'))
          .map((t) => ({ value: String(t.id), label: `${t.numberIdentifier} — ${t.sectorName}` }));
        if (targetOptions.length === 0) {
          handle.body.appendChild(
            el('p', { class: 'dialog-text', text: 'No hay mesas libres para recibir esta comanda.' }),
          );
          const closeBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Entendido' });
          closeBtn.addEventListener('click', () => handle.close());
          handle.footer.appendChild(closeBtn);
          return;
        }
        const targetField = selectFromOptions('Mesa destino', targetOptions);
        handle.body.appendChild(targetField.wrap);
        let targetUserWrap: HTMLElement | null = null;
        let targetUserInput: HTMLInputElement | HTMLSelectElement | null = null;
        if (isAdmin) {
          const targetUserField = textField('Mesonero destino (opcional, reasigna la custodia)', {
            type: 'number',
            placeholder: 'Identificador del mesonero',
          });
          targetUserWrap = targetUserField.wrap;
          targetUserInput = targetUserField.input;
          handle.body.appendChild(targetUserWrap);
          handle.body.appendChild(
            el('p', {
              class: 'muted',
              text: 'Como administrador puede reasignar la comanda a otro mesonero indicando su identificador.',
            }),
          );
        }
        const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
        const confirmBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Trasladar' });
        handle.footer.append(cancelBtn, confirmBtn);
        cancelBtn.addEventListener('click', () => handle.close());
        confirmBtn.addEventListener('click', () => {
          const targetTableId = Number(targetField.input.value);
          if (!Number.isInteger(targetTableId) || targetTableId <= 0) {
            targetField.input.classList.add('has-error');
            return;
          }
          const request: OrderTransferRequest = { targetTableId };
          if (targetUserInput) {
            const targetUserId = Number(targetUserInput.value);
            if (
              targetUserInput.value.trim() !== '' &&
              Number.isInteger(targetUserId) &&
              targetUserId > 0
            ) {
              request.targetUserId = targetUserId;
            }
          }
          confirmBtn.disabled = true;
          void transferOrder(order.id, request)
            .then((moved) => {
              handle.close();
              toast(`Comanda trasladada a la mesa ${moved.tableNumberIdentifier}.`, 'success');
              if (options.embedded) {
                options.onClosePanel?.();
                window.location.hash = `#/comanda/${moved.tableId}`;
              } else {
                window.location.hash = `#/comanda/${moved.tableId}`;
              }
            })
            .catch((error: unknown) => {
              confirmBtn.disabled = false;
              toast(errorMessage(error), 'error');
            });
        });
      })
      .catch((error: unknown) => toast(errorMessage(error), 'error'));
  }

  function openMergeDialog(order: OrderDto): void {
    const handle = openDialog('Fusionar otra comanda aquí');
    handle.body.appendChild(
      el('p', {
        class: 'dialog-text',
        text: 'Los productos de la comanda de origen se suman a esta mesa; la comanda de origen queda anulada.',
      }),
    );
    const sourceField = textField('Número de la comanda de origen', { type: 'number', placeholder: 'Ej. 12' });
    handle.body.appendChild(sourceField.wrap);
    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const confirmBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Fusionar' });
    handle.footer.append(cancelBtn, confirmBtn);
    cancelBtn.addEventListener('click', () => handle.close());
    confirmBtn.addEventListener('click', () => {
      const sourceOrderId = Number(sourceField.input.value);
      if (!Number.isInteger(sourceOrderId) || sourceOrderId <= 0) {
        sourceField.setError('Indique el número de la comanda de origen.');
        return;
      }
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
    const handle = openDialog('Anular comanda completa');
    const reasonField = textField('Motivo de la anulación', { maxlength: 255 });
    handle.body.appendChild(reasonField.wrap);
    handle.body.appendChild(
      el('p', { class: 'dialog-text', text: 'La mesa queda libre y los productos ya preparados se registran como merma.' }),
    );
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
      confirmBtn.disabled = true;
      void patchOrderStatus(order.id, { status: 'CANCELLED', reason })
        .then(() => {
          handle.close();
          toast('Comanda anulada.', 'success');
          if (options.embedded && options.onClosePanel) {
            options.onClosePanel();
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

  /* ------------------------------ Apertura en línea ------------------------------ */

  function renderOpenForm(): void {
    region.innerHTML = '';
    region.appendChild(el('p', { class: 'page-subtitle', text: 'La mesa está libre: abra la comanda para atenderla.' }));
    const form = el('form', { class: 'dialog-form', novalidate: '' });
    const dinersField = textField('Comensales', { type: 'number', value: '2' });
    const nameField = textField('Nombre del cliente (opcional)', { maxlength: 150 });
    const taxIdField = textField('Cédula / RIF del cliente (opcional)', { maxlength: 30 });
    form.append(dinersField.wrap, nameField.wrap, taxIdField.wrap);
    const submitBtn = el('button', { class: 'btn btn-primary btn-lg', type: 'submit', text: 'Abrir comanda' });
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
    const dinersField = textField('Comensales', { type: 'number', value: '2' });
    const nameField = textField('Nombre del cliente (opcional)', { maxlength: 150 });
    form.append(dinersField.wrap, nameField.wrap);
    const submitBtn = el('button', { class: 'btn btn-primary btn-lg', type: 'submit', text: 'Abrir comanda sin conexión' });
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
          toast('Comanda guardada localmente.', 'success');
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
        `Sin conexión: comanda local en cola (${record.items.length} producto(s)).`,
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
    for (const title of ['Producto', 'Cant.', 'P. Unit.', 'Notas', 'Acompañamientos']) {
      itemsHead.appendChild(el('th', { scope: 'col', text: title }));
    }
    itemsTable.appendChild(el('thead', {}, [itemsHead]));
    const itemsBody = el('tbody');
    for (const item of record.items) {
      const tr = el('tr');
      tr.appendChild(el('td', { text: `Producto #${item.productId}` }));
      tr.appendChild(el('td', { text: String(item.quantity) }));
      tr.appendChild(el('td', { text: item.unitPrice.toFixed(2) }));
      tr.appendChild(el('td', { text: item.notes ?? '' }));
      tr.appendChild(el('td', { text: item.modifiers.map((m) => m.modifierName).join(', ') }));
      itemsBody.appendChild(tr);
    }
    itemsTable.appendChild(itemsBody);
    region.appendChild(el('div', { class: 'table-wrap' }, [itemsTable]));

    const form = el('form', { class: 'dialog-form', novalidate: '' });
    const productIdField = textField('Producto del menú (número)', { type: 'number' });
    const quantityField = textField('Cantidad', { type: 'number', value: '1' });
    const priceField = textField('Precio unitario', { type: 'number', value: '0' });
    const notesField = textField('Notas para cocina (opcional)', { maxlength: 255 });
    form.append(productIdField.wrap, quantityField.wrap, priceField.wrap, notesField.wrap);
    const submitBtn = el('button', { class: 'btn btn-primary', type: 'submit', text: 'Agregar producto (sin conexión)' });
    form.appendChild(submitBtn);
    region.appendChild(form);
    form.addEventListener('submit', (event) => {
      event.preventDefault();
      const productId = Number(productIdField.input.value);
      const quantity = Number(quantityField.input.value);
      const unitPrice = Number(priceField.input.value);
      if (!Number.isInteger(productId) || productId <= 0) {
        productIdField.setError('Indique un número de producto válido.');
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
          toast('Producto agregado a la comanda local.', 'success');
          void load();
        })
        .catch(() => toast('No se pudo guardar el producto localmente.', 'error'));
    });
  }
}

/** Select simple a partir de opciones ya construidas. */
function selectFromOptions(
  labelText: string,
  options: readonly { value: string; label: string }[],
): { wrap: HTMLElement; input: HTMLSelectElement } {
  const select = el('select', { class: 'input' });
  for (const option of options) {
    select.appendChild(el('option', { value: option.value, text: option.label }));
  }
  const label = el('label', { text: labelText });
  const wrap = el('div', { class: 'field' }, [label, select]);
  return { wrap, input: select };
}
