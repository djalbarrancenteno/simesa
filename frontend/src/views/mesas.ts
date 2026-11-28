import { errorMessage } from '../api/http';
import { createSector, deleteSector, listSectors, updateSector } from '../api/sectors';
import { createTable, deleteTable, listTables, patchTableStatus, updateTable } from '../api/tables';
import type { SectorDto, TableDto, TableRequest, TableStatus } from '../api/types';
import { confirmDialog, openDialog } from '../ui/dialog';
import { el, renderEmpty, renderError, renderLoading, selectField, textField, toast } from '../ui/dom';

/**
 * Administración de mesas y sectores: alta individual o en lote (RF-11),
 * edición de capacidad y estado operativo, y baja lógica. El mapa de salón
 * para atender mesas está en el área de Atención.
 */
export async function renderMesas(content: HTMLElement): Promise<void> {
  content.innerHTML = '';
  content.appendChild(el('h2', { class: 'section-title', text: 'Mesas y sectores' }));

  const sectorsRegion = el('div');
  const tablesRegion = el('div');
  content.append(sectorsRegion, tablesRegion);

  let sectorsCache: SectorDto[] = [];

  /* -------------------------------- Sectores ----------------------------- */

  async function loadSectors(): Promise<void> {
    renderLoading(sectorsRegion, 'Cargando sectores…');
    try {
      sectorsCache = await listSectors();
      renderSectors(sectorsCache);
    } catch (error) {
      renderError(sectorsRegion, errorMessage(error), () => void loadSectors());
    }
  }

  function renderSectors(sectors: SectorDto[]): void {
    sectorsRegion.innerHTML = '';
    const headRow = el('div', { class: 'page-head' }, [
      el('h3', { class: 'section-title', text: 'Sectores del salón' }),
    ]);
    const newBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nuevo sector' });
    newBtn.addEventListener('click', () => openSectorForm());
    const toolbar = el('div', { class: 'toolbar toolbar-start' }, [newBtn]);
    headRow.appendChild(toolbar);
    sectorsRegion.appendChild(headRow);

    if (sectors.length === 0) {
      renderEmpty(sectorsRegion, 'No hay sectores registrados. Cree el primero (Ej. Sala principal, Terraza).');
      return;
    }
    const table = el('table', { class: 'table' });
    const head = el('tr');
    for (const title of ['Sector', 'Mesas', 'Acciones']) {
      head.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [head]));
    const body = el('tbody');
    for (const sector of sectors) {
      const tr = el('tr');
      tr.appendChild(el('td', { text: sector.name }));
      tr.appendChild(el('td', { text: String(sector.tablesCount) }));
      const actions = el('td', { class: 'cell-actions' });
      const editBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Editar' });
      editBtn.addEventListener('click', () => openSectorForm(sector));
      const delBtn = el('button', { class: 'btn btn-sm btn-danger', type: 'button', text: 'Eliminar' });
      delBtn.addEventListener('click', () => {
        void confirmDialog({
          title: 'Eliminar sector',
          message: `¿Eliminar «${sector.name}»? Solo es posible si no tiene mesas asociadas.`,
          confirmLabel: 'Eliminar',
          danger: true,
        })
          .then((ok) => {
            if (!ok) return undefined;
            return deleteSector(sector.id).then(() => {
              toast('Sector eliminado.', 'success');
              return Promise.all([loadSectors(), loadTables()]);
            });
          })
          .catch((error: unknown) => toast(errorMessage(error), 'error'));
      });
      actions.append(editBtn, delBtn);
      tr.appendChild(actions);
      body.appendChild(tr);
    }
    table.appendChild(body);
    sectorsRegion.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function openSectorForm(sector?: SectorDto): void {
    const handle = openDialog(sector ? 'Editar sector' : 'Nuevo sector');
    const nameField = textField('Nombre del sector', { value: sector?.name ?? '', maxlength: 100 });
    handle.body.appendChild(nameField.wrap);
    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Guardar' });
    handle.footer.append(cancelBtn, saveBtn);
    cancelBtn.addEventListener('click', () => handle.close());
    saveBtn.addEventListener('click', () => {
      const name = nameField.input.value.trim();
      if (name.length === 0) {
        nameField.setError('El nombre del sector es obligatorio.');
        return;
      }
      nameField.setError(null);
      saveBtn.disabled = true;
      const action = sector ? updateSector(sector.id, { name }) : createSector({ name });
      void action
        .then(() => {
          handle.close();
          toast(sector ? 'Sector actualizado.' : 'Sector creado.', 'success');
          return Promise.all([loadSectors(), loadTables()]);
        })
        .catch((error: unknown) => {
          saveBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
  }

  /* --------------------------------- Mesas -------------------------------- */

  async function loadTables(): Promise<void> {
    renderLoading(tablesRegion, 'Cargando mesas…');
    try {
      renderTablesList(await listTables());
    } catch (error) {
      renderError(tablesRegion, errorMessage(error), () => void loadTables());
    }
  }

  function renderTablesList(tables: TableDto[]): void {
    tablesRegion.innerHTML = '';
    const headRow = el('div', { class: 'page-head' }, [
      el('h3', { class: 'section-title', text: 'Mesas registradas' }),
    ]);
    const singleBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Nueva mesa' });
    singleBtn.addEventListener('click', () => openTableForm());
    const batchBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Crear en lote' });
    batchBtn.addEventListener('click', () => openBatchTableForm());
    const toolbar = el('div', { class: 'toolbar toolbar-start' }, [singleBtn, batchBtn]);
    headRow.appendChild(toolbar);
    tablesRegion.appendChild(headRow);

    if (tables.length === 0) {
      renderEmpty(tablesRegion, 'No hay mesas registradas. Cree la primera o use la creación en lote.');
      return;
    }
    const table = el('table', { class: 'table' });
    const head = el('tr');
    for (const title of ['Mesa', 'Sector', 'Capacidad', 'Estado', 'Comanda activa', 'Acciones']) {
      head.appendChild(el('th', { scope: 'col', text: title }));
    }
    table.appendChild(el('thead', {}, [head]));
    const body = el('tbody');
    for (const t of tables) body.appendChild(buildTableRow(t));
    table.appendChild(body);
    tablesRegion.appendChild(el('div', { class: 'table-wrap' }, [table]));
  }

  function buildTableRow(t: TableDto): HTMLElement {
    const tr = el('tr');
    tr.appendChild(el('td', { class: 'cell-code', text: t.numberIdentifier }));
    tr.appendChild(el('td', { text: t.sectorName }));
    tr.appendChild(el('td', { text: `${t.capacity} puestos` }));
    const statusCell = el('td');
    statusCell.appendChild(
      el('span', {
        class: t.isActive ? 'badge badge-ok' : 'badge badge-muted',
        text: t.isActive ? t.statusLabel : 'Fuera de servicio',
      }),
    );
    tr.appendChild(statusCell);
    tr.appendChild(el('td', { text: t.activeOrderId !== null ? `#${t.activeOrderId}` : '—' }));

    const actions = el('td', { class: 'cell-actions' });
    const editBtn = el('button', { class: 'btn btn-sm btn-ghost', type: 'button', text: 'Editar' });
    editBtn.addEventListener('click', () => openTableForm(t));
    actions.appendChild(editBtn);

    // Cambio manual Disponible ↔ Reservada (RF-12); el resto de transiciones
    // las maneja la operación normal (comandas y cobros).
    if (t.isActive && (t.status === 'AVAILABLE' || t.status === 'RESERVED')) {
      const toggleBtn = el('button', {
        class: 'btn btn-sm btn-ghost',
        type: 'button',
        text: t.status === 'AVAILABLE' ? 'Marcar reservada' : 'Liberar reserva',
      });
      const nextStatus: TableStatus = t.status === 'AVAILABLE' ? 'RESERVED' : 'AVAILABLE';
      toggleBtn.addEventListener('click', () => {
        void patchTableStatus(t.id, { status: nextStatus })
          .then(() => {
            toast('Estado de mesa actualizado.', 'success');
            return loadTables();
          })
          .catch((error: unknown) => toast(errorMessage(error), 'error'));
      });
      actions.appendChild(toggleBtn);
    }

    if (t.isActive) {
      const offBtn = el('button', { class: 'btn btn-sm btn-danger', type: 'button', text: 'Retirar' });
      offBtn.addEventListener('click', () => {
        void confirmDialog({
          title: 'Retirar mesa',
          message: `¿Retirar la mesa ${t.numberIdentifier} del servicio? Queda inactiva pero conservará su historial.`,
          confirmLabel: 'Retirar',
          danger: true,
        })
          .then((ok) => {
            if (!ok) return undefined;
            return deleteTable(t.id).then(() => {
              toast('Mesa retirada del servicio.', 'success');
              return Promise.all([loadSectors(), loadTables()]);
            });
          })
          .catch((error: unknown) => toast(errorMessage(error), 'error'));
      });
      actions.appendChild(offBtn);
    } else {
      const onBtn = el('button', { class: 'btn btn-sm btn-ok', type: 'button', text: 'Reactivar' });
      onBtn.addEventListener('click', () => {
        const request: TableRequest = {
          sectorId: t.sectorId,
          numberIdentifier: t.numberIdentifier,
          capacity: t.capacity,
          isActive: true,
        };
        void updateTable(t.id, request)
          .then(() => {
            toast('Mesa reactivada.', 'success');
            return loadTables();
          })
          .catch((error: unknown) => toast(errorMessage(error), 'error'));
      });
      actions.appendChild(onBtn);
    }
    tr.appendChild(actions);
    return tr;
  }

  /** Alta/edición de una mesa individual. */
  function openTableForm(existing?: TableDto): void {
    if (sectorsCache.length === 0) {
      toast('Primero registre al menos un sector.', 'info');
      return;
    }
    const handle = openDialog(existing ? `Editar mesa ${existing.numberIdentifier}` : 'Nueva mesa');
    const sectorField = selectField(
      'Sector',
      sectorsCache.map((s) => ({ value: String(s.id), label: s.name })),
      existing ? String(existing.sectorId) : undefined,
    );
    const numberField = textField('Identificador de la mesa', {
      value: existing?.numberIdentifier ?? '',
      maxlength: 30,
      placeholder: 'Ej. M12',
    });
    const capacityField = textField('Capacidad (puestos)', {
      type: 'number',
      value: existing ? String(existing.capacity) : '4',
    });
    handle.body.append(sectorField.wrap, numberField.wrap, capacityField.wrap);

    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Guardar' });
    handle.footer.append(cancelBtn, saveBtn);
    cancelBtn.addEventListener('click', () => handle.close());

    saveBtn.addEventListener('click', () => {
      const sectorId = Number(sectorField.input.value);
      const numberIdentifier = numberField.input.value.trim();
      const capacityRaw = capacityField.input.value.trim();
      const capacity = Number(capacityRaw);
      let hasError = false;
      if (!Number.isInteger(sectorId) || sectorId <= 0) {
        sectorField.setError('Seleccione un sector válido.');
        hasError = true;
      } else sectorField.setError(null);
      if (numberIdentifier.length === 0) {
        numberField.setError('El identificador es obligatorio.');
        hasError = true;
      } else numberField.setError(null);
      const capacityValue =
        capacityRaw !== '' && Number.isFinite(capacity) && capacity >= 1 ? Math.floor(capacity) : undefined;
      if (capacityRaw !== '' && capacityValue === undefined) {
        capacityField.setError('La capacidad debe ser mayor o igual a 1.');
        hasError = true;
      } else capacityField.setError(null);
      if (hasError) return;

      const request: TableRequest = { sectorId, numberIdentifier };
      if (capacityValue !== undefined) request.capacity = capacityValue;
      if (existing) request.isActive = existing.isActive;
      saveBtn.disabled = true;
      const action = existing ? updateTable(existing.id, request) : createTable(request);
      void action
        .then(() => {
          handle.close();
          toast(existing ? 'Mesa actualizada.' : 'Mesa creada.', 'success');
          return Promise.all([loadSectors(), loadTables()]);
        })
        .catch((error: unknown) => {
          saveBtn.disabled = false;
          toast(errorMessage(error), 'error');
        });
    });
  }

  /** Creación en lote: N mesas consecutivas dentro de un sector (RF-11). */
  function openBatchTableForm(): void {
    if (sectorsCache.length === 0) {
      toast('Primero registre al menos un sector.', 'info');
      return;
    }
    const handle = openDialog('Crear mesas en lote');
    const sectorField = selectField(
      'Sector',
      sectorsCache.map((s) => ({ value: String(s.id), label: s.name })),
    );
    const prefixField = textField('Prefijo del identificador', { value: 'M', maxlength: 20 });
    const fromField = textField('Número inicial', { type: 'number', value: '1' });
    const countField = textField('Cantidad de mesas', { type: 'number', value: '4' });
    const capacityField = textField('Capacidad (puestos)', { type: 'number', value: '4' });
    handle.body.append(
      sectorField.wrap,
      prefixField.wrap,
      fromField.wrap,
      countField.wrap,
      capacityField.wrap,
    );
    handle.body.appendChild(
      el('p', {
        class: 'muted',
        text: 'Ejemplo: prefijo «M», inicial 1, cantidad 4 crea M1, M2, M3 y M4 en el sector elegido.',
      }),
    );

    const cancelBtn = el('button', { class: 'btn btn-ghost', type: 'button', text: 'Cancelar' });
    const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Crear mesas' });
    handle.footer.append(cancelBtn, saveBtn);
    cancelBtn.addEventListener('click', () => handle.close());

    saveBtn.addEventListener('click', () => {
      const sectorId = Number(sectorField.input.value);
      const prefix = prefixField.input.value.trim();
      const from = Number(fromField.input.value);
      const count = Number(countField.input.value);
      const capacityRaw = capacityField.input.value.trim();
      const capacity = Number(capacityRaw);
      let hasError = false;
      if (!Number.isInteger(sectorId) || sectorId <= 0) {
        sectorField.setError('Seleccione un sector válido.');
        hasError = true;
      } else sectorField.setError(null);
      if (!Number.isInteger(from) || from < 0) {
        fromField.setError('Indique un número inicial válido (0 o más).');
        hasError = true;
      } else fromField.setError(null);
      if (!Number.isInteger(count) || count < 1 || count > 50) {
        countField.setError('La cantidad debe estar entre 1 y 50.');
        hasError = true;
      } else countField.setError(null);
      const capacityValue =
        capacityRaw !== '' && Number.isFinite(capacity) && capacity >= 1 ? Math.floor(capacity) : undefined;
      if (capacityRaw !== '' && capacityValue === undefined) {
        capacityField.setError('La capacidad debe ser mayor o igual a 1.');
        hasError = true;
      } else capacityField.setError(null);
      if (hasError) return;

      saveBtn.disabled = true;
      void (async () => {
        let created = 0;
        let failure: string | null = null;
        for (let index = from; index < from + count; index += 1) {
          const request: TableRequest = {
            sectorId,
            numberIdentifier: `${prefix}${index}`,
          };
          if (capacityValue !== undefined) request.capacity = capacityValue;
          try {
            await createTable(request);
            created += 1;
          } catch (error) {
            failure = errorMessage(error);
            break;
          }
        }
        saveBtn.disabled = false;
        if (failure !== null) {
          toast(`${created} mesa(s) creada(s); luego: ${failure}`, 'error');
        } else {
          toast(`${created} mesa(s) creada(s).`, 'success');
        }
        handle.close();
        await Promise.all([loadSectors(), loadTables()]);
      })();
    });
  }

  await Promise.all([loadSectors(), loadTables()]);
}
