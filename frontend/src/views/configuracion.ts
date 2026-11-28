import { getLogoBlob, getSystemConfig, updateSystemConfig, uploadLogo } from '../api/systemConfig';
import { ApiError, errorMessage } from '../api/http';
import type { SystemConfigDto, SystemConfigRequest } from '../api/types';
import { el, clear, formatUtc, renderError, renderLoading, textField, toast } from '../ui/dom';
import type { FieldHandle } from '../ui/dom';

/** Límite del servidor al subir el logotipo: 2 MiB. */
const MAX_LOGO_BYTES = 2 * 1024 * 1024;
/** Extensiones aceptadas por el servidor. */
const LOGO_EXTENSIONS: readonly string[] = ['png', 'jpg', 'jpeg', 'webp'];

/**
 * Empresa e impuestos: identidad fiscal del establecimiento, tasa de cambio
 * BCV, alícuotas de IVA e IGTF y logotipo para comprobantes. La edición es
 * exclusiva del administrador.
 */
export async function renderConfiguracion(content: HTMLElement): Promise<void> {
  renderLoading(content, 'Cargando datos de la empresa…');
  let config: SystemConfigDto;
  try {
    config = await getSystemConfig();
  } catch (error) {
    clear(content);
    content.appendChild(el('h2', { class: 'section-title', text: 'Empresa e impuestos' }));
    renderError(content, errorMessage(error), () => void renderConfiguracion(content));
    return;
  }

  clear(content);
  content.appendChild(el('h2', { class: 'section-title', text: 'Empresa e impuestos' }));
  content.appendChild(
    el('p', {
      class: 'page-subtitle',
      text: 'Identidad fiscal, tasa de cambio y alícuotas que se aplican a los cobros.',
    }),
  );

  let currentLogoPath: string | null = config.logoPath;

  /* --------------------------- Card del logotipo -------------------------- */
  const logoCard = el('div', { class: 'card' });
  logoCard.appendChild(el('h3', { class: 'card-title', text: 'Logotipo del establecimiento' }));
  const previewRegion = el('div');
  logoCard.appendChild(previewRegion);
  logoCard.appendChild(
    el('p', {
      class: 'muted',
      text: 'PNG, JPG o WEBP, máximo 2 MB. El logotipo se muestra en la barra lateral y en los comprobantes.',
    }),
  );

  let previewUrl: string | null = null;

  async function loadPreview(): Promise<void> {
    clear(previewRegion);
    try {
      const logo = await getLogoBlob();
      if (previewUrl !== null) URL.revokeObjectURL(previewUrl);
      previewUrl = URL.createObjectURL(logo.blob);
      previewRegion.appendChild(
        el('img', { class: 'logo-preview', src: previewUrl, alt: 'Logotipo institucional' }),
      );
    } catch (error) {
      if (previewUrl !== null) {
        URL.revokeObjectURL(previewUrl);
        previewUrl = null;
      }
      const notConfigured = error instanceof ApiError && error.status === 404;
      previewRegion.appendChild(
        el('p', {
          class: 'muted',
          text: notConfigured
            ? 'Sin logotipo configurado.'
            : 'No se pudo cargar la vista previa (sin conexión con el servidor).',
        }),
      );
    }
  }

  const fileInput = el('input', {
    id: 'logo-upload',
    class: 'input',
    type: 'file',
    accept: '.png,.jpg,.jpeg,.webp,image/png,image/jpeg,image/webp',
  });
  fileInput.addEventListener('change', () => {
    const file = fileInput.files !== null && fileInput.files.length > 0 ? fileInput.files[0] : null;
    fileInput.value = '';
    if (file === null) return;
    const ext = (file.name.split('.').pop() ?? '').toLowerCase();
    if (!LOGO_EXTENSIONS.includes(ext)) {
      toast('El logotipo debe ser un archivo PNG, JPG o WEBP', 'error');
      return;
    }
    if (file.size > MAX_LOGO_BYTES) {
      toast('El logotipo no puede exceder 2 MB', 'error');
      return;
    }
    fileInput.disabled = true;
    uploadLogo(file, file.name)
      .then((updated) => {
        currentLogoPath = updated.logoPath;
        toast('Logotipo actualizado.', 'success');
        void loadPreview();
      })
      .catch((error: unknown) => {
        toast(errorMessage(error), 'error');
      })
      .finally(() => {
        fileInput.disabled = false;
      });
  });
  logoCard.appendChild(el('div', { class: 'field' }, [
    el('label', { for: 'logo-upload', text: 'Cargar logotipo' }),
    fileInput,
  ]));
  content.appendChild(logoCard);
  void loadPreview();

  /* ------------------------ Datos fiscales y tasas ------------------------ */
  const formCard = el('div', { class: 'card' });
  formCard.appendChild(el('h3', { class: 'card-title', text: 'Datos fiscales y tasas' }));
  const nameField = textField('Razón social', { value: config.companyName, maxlength: 150 });
  const taxIdField = textField('RIF de la empresa', { value: config.companyTaxId, maxlength: 30 });
  const addressField = textField('Dirección fiscal', { value: config.address });
  const phoneField = textField('Teléfono', { value: config.phone, maxlength: 50 });
  const rateField = textField('Tasa BCV (Bs por USD)', { type: 'number', value: String(config.exchangeRate) });
  const ivaField = textField('Alícuota IVA (%)', { type: 'number', value: String(config.ivaPercentage) });
  const igtfField = textField('Alícuota IGTF (%)', { type: 'number', value: String(config.igtfPercentage) });
  formCard.append(nameField.wrap, taxIdField.wrap, addressField.wrap, phoneField.wrap, rateField.wrap, ivaField.wrap, igtfField.wrap);
  formCard.appendChild(
    el('p', {
      class: 'muted',
      text: 'El logotipo se gestiona arriba. Los cambios aplican a los cobros siguientes; los comprobantes ya emitidos no se recalculan.',
    }),
  );
  const updatedLabel = el('p', { class: 'muted', text: `Última actualización: ${formatUtc(config.updatedAt)}` });
  formCard.appendChild(updatedLabel);

  const saveBtn = el('button', { class: 'btn btn-primary', type: 'button', text: 'Guardar parámetros' });
  saveBtn.addEventListener('click', () => {
    let valid = true;
    const requireText = (field: FieldHandle, message: string): void => {
      if (field.input.value.trim() === '') {
        field.setError(message);
        valid = false;
      } else {
        field.setError(null);
      }
    };
    const requireNumber = (field: FieldHandle, min: number, strict: boolean, message: string): void => {
      const value = Number(field.input.value);
      if (!Number.isFinite(value) || (strict ? value <= min : value < min)) {
        field.setError(message);
        valid = false;
      } else {
        field.setError(null);
      }
    };
    requireText(nameField, 'El nombre de la empresa es obligatorio');
    requireText(taxIdField, 'El RIF de la empresa es obligatorio');
    requireText(addressField, 'La dirección es obligatoria');
    requireText(phoneField, 'El teléfono es obligatorio');
    requireNumber(rateField, 0, true, 'La tasa de cambio debe ser mayor que cero');
    requireNumber(ivaField, 0, false, 'El porcentaje de IVA no puede ser negativo');
    requireNumber(igtfField, 0, false, 'El porcentaje de IGTF no puede ser negativo');
    if (!valid) return;

    const request: SystemConfigRequest = {
      companyName: nameField.input.value.trim(),
      companyTaxId: taxIdField.input.value.trim(),
      address: addressField.input.value.trim(),
      phone: phoneField.input.value.trim(),
      logoPath: currentLogoPath,
      exchangeRate: Number(rateField.input.value),
      ivaPercentage: Number(ivaField.input.value),
      igtfPercentage: Number(igtfField.input.value),
    };
    saveBtn.disabled = true;
    updateSystemConfig(request)
      .then((updated) => {
        toast('Parámetros actualizados.', 'success');
        updatedLabel.textContent = `Última actualización: ${formatUtc(updated.updatedAt)}`;
        saveBtn.disabled = false;
      })
      .catch((error: unknown) => {
        saveBtn.disabled = false;
        toast(errorMessage(error), 'error');
      });
  });
  formCard.appendChild(saveBtn);
  content.appendChild(formCard);
}
