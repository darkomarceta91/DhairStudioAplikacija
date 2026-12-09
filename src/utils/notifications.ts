import { Appointment } from '../types/salon';
import {
  formatDateDMY,
  getAppointmentServicesLabel,
  getTodayISO,
  isActiveAppointment,
} from './formatters';

const scheduledTimers = new Map<string, number>();
const NOTIFIED_STORAGE_KEY = 'dhair_notified_reminders_v1';

export function isNotificationSupported(): boolean {
  return typeof window !== 'undefined' && 'Notification' in window;
}

export function getNotificationPermission(): NotificationPermission | 'unsupported' {
  if (!isNotificationSupported()) return 'unsupported';
  return Notification.permission;
}

export async function requestNotificationPermission(): Promise<NotificationPermission | 'unsupported'> {
  if (!isNotificationSupported()) return 'unsupported';
  try {
    return await Notification.requestPermission();
  } catch {
    return Notification.permission;
  }
}

function getNotifiedMap(): Record<string, string> {
  try {
    const raw = localStorage.getItem(NOTIFIED_STORAGE_KEY);
    return raw ? (JSON.parse(raw) as Record<string, string>) : {};
  } catch {
    return {};
  }
}

function markAppointmentNotified(aptKey: string) {
  try {
    const map = getNotifiedMap();
    map[aptKey] = new Date().toISOString();
    // Keep only last 100 entries
    const entries = Object.entries(map).slice(-100);
    localStorage.setItem(NOTIFIED_STORAGE_KEY, JSON.stringify(Object.fromEntries(entries)));
  } catch {
    // Ignore storage errors
  }
}

export function wasAppointmentNotified(apt: Appointment): boolean {
  const key = `${apt.id}_${apt.date}_${apt.startTime}`;
  return Boolean(getNotifiedMap()[key]);
}

export function clearAllAppointmentReminders() {
  for (const timerId of scheduledTimers.values()) {
    window.clearTimeout(timerId);
  }
  scheduledTimers.clear();
}

export function formatReminderNotificationBody(apt: Appointment): string {
  const serviceName = getAppointmentServicesLabel(apt);
  return `Klijentica ${apt.customerName} dolazi u ${apt.startTime} časova na ${serviceName}. Želite li poslati podsjetnik klijentici?`;
}

export function syncAppointmentReminders(
  appointments: Appointment[],
  enabled: boolean,
  minutesBefore = 60,
  onTriggerReminder?: (apt: Appointment) => void
) {
  clearAllAppointmentReminders();
  if (!enabled) return;

  const today = getTodayISO();
  const nowMs = Date.now();

  for (const apt of appointments) {
    if (!isActiveAppointment(apt.status) || apt.status === 'zavrseno' || apt.status === 'u_toku') {
      continue;
    }
    if (apt.date < today) continue;

    const aptKey = `${apt.id}_${apt.date}_${apt.startTime}`;
    if (wasAppointmentNotified(apt)) continue;

    const [y, m, d] = apt.date.split('-').map(Number);
    const [hh, mm] = apt.startTime.split(':').map(Number);
    const aptTimeMs = new Date(y, m - 1, d, hh, mm, 0, 0).getTime();
    const triggerAtMs = aptTimeMs - minutesBefore * 60 * 1000;
    const delayMs = triggerAtMs - nowMs;

    // Trigger immediately if we are already inside the reminder window (< minutesBefore ahead, appointment still upcoming)
    if (delayMs <= 0 && aptTimeMs > nowMs) {
      markAppointmentNotified(aptKey);
      const title = 'D’Hair Studio – Termin za sat vremena!';
      const body = formatReminderNotificationBody(apt);
      showSalonNotification(title, body, () => onTriggerReminder?.(apt));
      onTriggerReminder?.(apt);
      continue;
    }

    // Schedule browser timers within next 24h window
    if (delayMs > 0 && delayMs <= 24 * 60 * 60 * 1000) {
      const timerId = window.setTimeout(() => {
        markAppointmentNotified(aptKey);
        const title = 'D’Hair Studio – Termin za sat vremena!';
        const body = formatReminderNotificationBody(apt);
        showSalonNotification(title, body, () => onTriggerReminder?.(apt));
        onTriggerReminder?.(apt);
      }, delayMs);
      scheduledTimers.set(apt.id, timerId);
    }
  }
}

export function showSalonNotification(
  title: string,
  body: string,
  onClick?: () => void
) {
  if (!isNotificationSupported() || Notification.permission !== 'granted') return;
  try {
    const notif = new Notification(title, {
      body,
      icon: '/pwa-192x192.png',
      badge: '/pwa-192x192.png',
    });
    if (onClick) {
      notif.onclick = () => {
        try {
          window.focus();
        } catch {
          // Ignore focus restrictions
        }
        onClick();
        notif.close();
      };
    }
  } catch {
    // Fallback silently if restricted by browser frame
  }
}

export function getNextUpcomingReminderPreview(
  appointments: Appointment[],
  minutesBefore = 60
): string | null {
  const today = getTodayISO();
  const now = new Date();
  const upcoming = appointments
    .filter(
      (a) =>
        isActiveAppointment(a.status) &&
        a.status !== 'zavrseno' &&
        a.date >= today
    )
    .map((a) => {
      const [y, m, d] = a.date.split('-').map(Number);
      const [hh, mm] = a.startTime.split(':').map(Number);
      return {
        apt: a,
        ts: new Date(y, m - 1, d, hh, mm).getTime(),
      };
    })
    .filter((item) => item.ts > now.getTime())
    .sort((a, b) => a.ts - b.ts);

  if (upcoming.length === 0) return null;
  const first = upcoming[0].apt;
  const reminderDate = new Date(upcoming[0].ts - minutesBefore * 60 * 1000);
  const hh = String(reminderDate.getHours()).padStart(2, '0');
  const mm = String(reminderDate.getMinutes()).padStart(2, '0');
  return `${first.customerName} (${formatDateDMY(first.date)} u ${first.startTime}) — podsjetnik u ${hh}:${mm}`;
}
