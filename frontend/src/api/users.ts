import { apiRequest } from './http';
import type { CreateUserRequest, UpdateUserRequest, UserDto } from './types';

/** GET /api/users — solo rol admin. */
export function listUsers(): Promise<UserDto[]> {
  return apiRequest<UserDto[]>('/users');
}

/** POST /api/users — crea una cuenta y devuelve el usuario registrado. */
export function createUser(input: CreateUserRequest): Promise<UserDto> {
  return apiRequest<UserDto>('/users', { method: 'POST', body: input });
}

/** PUT /api/users/{id} — actualiza nombre completo, rol y estado activo. */
export function updateUser(id: number, input: UpdateUserRequest): Promise<void> {
  return apiRequest<void>(`/users/${id}`, { method: 'PUT', body: input });
}

/** POST /api/users/{id}/password — restablece la contraseña. */
export function resetUserPassword(id: number, newPassword: string): Promise<void> {
  return apiRequest<void>(`/users/${id}/password`, {
    method: 'POST',
    body: { newPassword },
  });
}
