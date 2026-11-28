import { describe, it, expect } from 'vitest';
import { apiRequest } from '../../api/http';
import { createUser, resetUserPassword } from '../../api/users';
import type { LoginResponse } from '../../api/types';

/**
 * Prueba de integración del cambio de contraseña gestionado por el
 * administrador (RF-03): crear una cuenta, restablecer su contraseña con el
 * cliente de la app, verificar el mensaje de éxito implícito (sin rechazo) y
 * comprobar el login posterior con la contraseña nueva y el rechazo 401 con
 * la anterior. Requiere el backend activo en localhost:8080 con sesión
 * `admin` (el token lo provee el setup global).
 */
describe('Módulo 1 - RF-03: Cambio de contraseña gestionado por el administrador', () => {
  it('debería cambiar la contraseña: el nuevo login funciona y el anterior responde 401', async () => {
    const suffix = Date.now();
    const username = `pwuser-${suffix}`;
    const oldPassword = 'ViejaClave01';
    const newPassword = 'NuevaClave02';

    // Aislamiento: cuenta propia creada vía API con sufijo único.
    const created = await createUser({
      username,
      password: oldPassword,
      fullName: `Usuario Cambio Clave ${suffix}`,
      role: 'waiter',
    });
    expect(created.id).toBeGreaterThan(0);
    expect(created.username).toBe(username);

    // POST /api/users/{id}/password con el body { newPassword } del cliente.
    await resetUserPassword(created.id, newPassword);

    // Login con la nueva contraseña → 200 con token y usuario.
    const relogin = await apiRequest<LoginResponse>('/auth/login', {
      method: 'POST',
      auth: false,
      body: { username, password: newPassword },
    });
    expect(typeof relogin.token).toBe('string');
    expect(relogin.token.length).toBeGreaterThan(0);
    expect(relogin.user.username).toBe(username);

    // Login con la contraseña anterior → 401 «Credenciales inválidas».
    await expect(
      apiRequest<LoginResponse>('/auth/login', {
        method: 'POST',
        auth: false,
        body: { username, password: oldPassword },
      }),
    ).rejects.toMatchObject({ status: 401, message: 'Credenciales inválidas' });
  });

  it('debería rechazar el cambio con contraseña vacía (400 de validación)', async () => {
    const suffix = Date.now();
    const username = `pwuser2-${suffix}`;

    const created = await createUser({
      username,
      password: 'ViejaClave01',
      fullName: `Usuario Validación Clave ${suffix}`,
      role: 'cashier',
    });

    // @NotBlank del servidor: newPassword vacío → 400 con su mensaje.
    await expect(
      apiRequest<void>(`/users/${created.id}/password`, {
        method: 'POST',
        body: { newPassword: '' },
      }),
    ).rejects.toMatchObject({ status: 400, message: 'La nueva contraseña es obligatoria' });
  });
});
