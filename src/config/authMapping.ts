const ALLOWED_USERNAME = 'dragana.marceta';
const DEFAULT_DRAGANA_EMAIL = 'draganamarceta1996@gmail.com';
export const EXPECTED_DRAGANA_UID = 'CalPb2mYXGVUqyA7hBxUUGvnTQd2';
const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export type UsernameResolution =
  | { ok: true; email: string }
  | { ok: false; reason: 'invalid_username' };

export function resolveEmailForUsername(username: string): UsernameResolution {
  const normalized = username.trim().toLowerCase();
  if (normalized !== ALLOWED_USERNAME) {
    return { ok: false, reason: 'invalid_username' };
  }

  const envEmail = String(import.meta.env.VITE_DRAGANA_AUTH_EMAIL || '').trim();
  const resolvedEmail = EMAIL_REGEX.test(envEmail) ? envEmail : DEFAULT_DRAGANA_EMAIL;
  return { ok: true, email: resolvedEmail };
}
