import { beforeAll, vi } from 'vitest';

vi.stubEnv('VITE_API_BASE_URL', 'http://localhost:8080/api');

let cachedToken = '';
const store: Record<string, string> = {};

if (typeof globalThis.window === 'undefined') {
(globalThis as Record<string, unknown>).window = {
    sessionStorage: {
    getItem: (k: string) => store[k] ?? null,
    setItem: (k: string, v: string) => { store[k] = v; },
    removeItem: (k: string) => { delete store[k]; },
    },
    dispatchEvent: () => true,
};
}

beforeAll(async () => {
if (!cachedToken) {
    const res = await fetch('http://localhost:8080/api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username: 'admin', password: 'admin123' }),
    });
    if (!res.ok) throw new Error(`Login fallido en setup.ts: HTTP ${res.status}`);
    const data = (await res.json()) as { token: string };
    cachedToken = data.token;
}
store['simesa.token'] = cachedToken;
});