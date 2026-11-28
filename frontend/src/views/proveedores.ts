import { errorMessage, isOffline } from '../api/http';
import {
  createSupplier,
  deactivateSupplier,
  listSuppliers,
  updateSupplier,
} from '../api/suppliers';
import type { CreateSupplierRequest, SupplierDto } from '../api/types';
import { confirmDialog, openDialog } from '../ui/dialog';
import {
  el,
  noticeBanner,
  renderEmpty,
  renderError,
  renderLoading,
  textField,
  toast,
} from '../ui/dom';

/**
 * Proveedores: directorio comercial con identificación fiscal (RIF), datos de
 * contacto y alta/edición directa. Las facturas de compra se registran contra
 * los proveedores activos.
 */
export async function renderProveedores(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h2', { class: 'section-title', text: 'Proveedores' }));

  const region = el('div');
  const createBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nuevo proveedor' });
  const toolbar = el('div', { class: 'toolbar toolbar-start' }, [createBtn]);
  content.append(toolbar, region);

  createBtn.addEventListener('click', () => openSupplierForm(null, reload));

  async function reload(): Promise<void> {
    renderLoading(region, 'Cargando proveedores…');
    try {
      renderSuppliers(await listSuppliers());
    } catch (error) {
      if (isOffline(error)) {
        region.appendChild(noticeBanner('warn', 'Sin conexión: el directorio de proveedores requiere del servidor.'));
        return;
      }
      renderError(region, errorMessage(error), () => void reload());
    }
  }

  function renderSuppliers(suppliers: SupplierDto[]): void {
    region.innerHTML = '';
    if (suppliers.length === 0) {
      renderEmpty(region, 'No hay proveedores registrados todavía.');
      return;
    }
    const table = el('table', { class: 'table' });
    const headRow = el('tr');
    for (const title of ['RIF / Identificación', 'Razón social', 'Teléfono', 'Correo', 'Estado', 'Acciones']) {
      headRow.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [headRow]));
    const body = el('tbody');
    for (const supplier of suppliers) body.appendChild(buildSupplierRow(supplier));
    table.appendChild(body);
    region.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function buildSupplierRow(supplier: SupplierDto): HTMLElement {
    const tr = el('tr');
    tr.appendChild(el('td', { class: 'cell-code', text: supplier.taxId }));
    tr.appendChild(el('td', { text: supplier.name }));
    tr.appendChild(el('td', { text: supplier.phone ?? '—' }));
    tr.appendChild(el('td', { text: supplier.email ?? '—' }));
    const statusCell = el('td');
    statusCell.appendChild(
      el('span', {
        class: supplier.isActive ? 'badge badge-ok' : 'badge badge-muted',
        text: supplier.isActive ? 'Activo' : 'Inactivo',
      }),
    );
    tr.appendChild(statusCell);

    const actions = el('td', { class: 'cell-actions' });
    const editBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Editar' });
    editBtn.addEventListener('click', () => openSupplierForm(supplier, reload));
    actions.appendChild(editBtn);
    if (supplier.isActive) {
      const offBtn = el('button', { class: 'btn btn-sm btn-danger', type: 'button', text: 'Desactivar' });
      offBtn.addEventListener('click', () => {
        void confirmDialog({
          title: 'Desactivar proveedor',
          message: `¿Desactivar a «${supplier.name}»? Dejará de estar disponible para nuevas compras.`,
          confirmLabel: 'Desactivar',
          danger: true,
        })
          .then((ok) => {
            if (!ok) return undefined;
            return deactivateSupplier(supplier.id).then(() => {
              toast('Proveedor desactivado.', 'success');
              return reload();
            });
          })
          .catch((error: unknown) => toast(errorMessage(error), 'error'));
      });
      actions.appendChild(offBtn);
    }
    tr.appendChild(actions);
    return tr;
  }

  /** Diálogo de alta/edición de proveedor. */
  function openSupplierForm(existing: SupplierDto | null, afterSave: () => Promise<void>): void {
    const handle = openDialog(existing ? 'Editar proveedor' : 'Nuevo proveedor');
    const alertNode = el('p', { class: 'alert alert-error', role: 'alert', hidden: '' });
    handle.body.appendChild(alertNode);
    const taxIdField = textField('RIF / Identificación fiscal', {
      value: existing?.taxId ?? '',
      maxlength: 30,
      placeholder: 'Ej. J-12345678-9',
    });
    const nameField = textField('Razón social', { value: existing?.name ?? '', maxlength: 150 });
    const phoneField = textField('Teléfono (opcional)', { value: existing?.phone ?? '', maxlength: 30 });
    const emailField = textField('Correo (opcional)', { value: existing?.email ?? '', maxlength: 120 });
    const addressField = textField('Dirección (opcional)', { value: existing?.address ?? '' });
    handle.body.append(taxIdField.wrap, nameField.wrap, phoneField.wrap, emailField.wrap, addressField.wrap);

    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Guardar' });
    handle.footer.append(cancelBtn, saveBtn);
    cancelBtn.addEventListener('click', () => handle.close());

    saveBtn.addEventListener('click', () => {
      alertNode.hidden = true;
      const taxId = taxIdField.input.value.trim();
      const name = nameField.input.value.trim();
      if (taxId.length === 0) {
        taxIdField.setError('La identificación fiscal es obligatoria.');
        return;
      }
      taxIdField.setError(null);
      if (name.length === 0) {
        nameField.setError('La razón social es obligatoria.');
        return;
      }
      nameField.setError(null);
      const request: CreateSupplierRequest = {
        taxId,
        name,
        phone: phoneField.input.value.trim().length > 0 ? phoneField.input.value.trim() : null,
        email: emailField.input.value.trim().length > 0 ? emailField.input.value.trim() : null,
        address: addressField.input.value.trim().length > 0 ? addressField.input.value.trim() : null,
        isActive: existing ? existing.isActive : true,
      };
      saveBtn.disabled = true;
      const action = existing ? updateSupplier(existing.id, request) : createSupplier(request);
      void action
        .then(() => {
          handle.close();
          toast(existing ? 'Proveedor actualizado.' : 'Proveedor registrado.', 'success');
          return afterSave();
        })
        .catch((error: unknown) => {
          alertNode.textContent = errorMessage(error);
          alertNode.hidden = false;
          saveBtn.disabled = false;
        });
    });
  }

  void reload();
}
