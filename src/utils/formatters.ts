import { Appointment, DaySchedule, Employee, PaymentStatus, SalonSettings } from '../types/salon';

export const DAY_NAMES_FULL = [
  'Nedjelja',
  'Ponedjeljak',
  'Utorak',
  'Srijeda',
  'Četvrtak',
  'Petak',
  'Subota',
];

export const DAY_NAMES_SHORT = ['Ned', 'Pon', 'Uto', 'Sri', 'Čet', 'Pet', 'Sub'];

export const MONTH_NAMES = [
  'Januar',
  'Februar',
  'Mart',
  'April',
  'Maj',
  'Juni',
  'Juli',
  'Avgust',
  'Septembar',
  'Oktobar',
  'Novembar',
  'Decembar',
];

export function getTodayISO(): string {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, '0');
  const d = String(now.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function getCurrentTimeHHMM(): string {
  const now = new Date();
  return `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
}

export function addDaysISO(isoDate: string, days: number): string {
  const [y, m, d] = isoDate.split('-').map(Number);
  const dt = new Date(y, m - 1, d + days);
  const yy = dt.getFullYear();
  const mm = String(dt.getMonth() + 1).padStart(2, '0');
  const dd = String(dt.getDate()).padStart(2, '0');
  return `${yy}-${mm}-${dd}`;
}

export function parseISODate(isoDate: string): Date {
  const [y, m, d] = isoDate.split('-').map(Number);
  return new Date(y, m - 1, d);
}

export function getDayOfWeek(isoDate: string): number {
  return parseISODate(isoDate).getDay();
}

export function formatDateDMY(isoDate: string): string {
  if (!isoDate || !isoDate.includes('-')) return isoDate;
  const [y, m, d] = isoDate.split('-');
  return `${d}.${m}.${y}`;
}

export function formatLongDate(isoDate: string): string {
  const dt = parseISODate(isoDate);
  const dayName = DAY_NAMES_FULL[dt.getDay()];
  return `${dayName}, ${formatDateDMY(isoDate)}.`;
}

export function formatBam(amount: number): string {
  const safe = Number.isFinite(amount) ? amount : 0;
  const formatted = Number.isInteger(safe)
    ? safe.toString()
    : safe.toFixed(2).replace('.', ',');
  return `${formatted} KM`;
}

export function timeToMinutes(timeStr: string): number {
  const parts = (timeStr || '00:00').split(':').map(Number);
  const h = Number.isFinite(parts[0]) ? parts[0] : 0;
  const m = Number.isFinite(parts[1]) ? parts[1] : 0;
  return h * 60 + m;
}

export function minutesToTime(totalMinutes: number): string {
  const clamped = Math.max(0, totalMinutes);
  const h = Math.floor(clamped / 60);
  const m = clamped % 60;
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`;
}

export function formatDuration(minutes: number): string {
  if (minutes < 60) return `${minutes} min`;
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  return m === 0 ? `${h} h` : `${h} h ${m} min`;
}

export function getEffectiveSchedule(
  isoDate: string,
  settings: SalonSettings,
  employee?: Employee
): DaySchedule {
  const dow = getDayOfWeek(isoDate);
  const salonDay = settings.workingHours[dow] ?? { enabled: false, start: '09:00', end: '20:00' };
  if (!employee) return salonDay;
  const empDay = employee.schedule[dow] ?? salonDay;
  if (!salonDay.enabled || !empDay.enabled) {
    return { enabled: false, start: empDay.start, end: empDay.end };
  }
  const start = Math.max(timeToMinutes(salonDay.start), timeToMinutes(empDay.start));
  const end = Math.min(timeToMinutes(salonDay.end), timeToMinutes(empDay.end));
  if (start >= end) {
    return { enabled: false, start: empDay.start, end: empDay.end };
  }
  return {
    enabled: true,
    start: minutesToTime(start),
    end: minutesToTime(end),
    breakStart: empDay.breakStart || salonDay.breakStart,
    breakEnd: empDay.breakEnd || salonDay.breakEnd,
  };
}

export function isSalonOpenNow(settings: SalonSettings): { open: boolean; detail: string } {
  const today = getTodayISO();
  const nowMin = timeToMinutes(getCurrentTimeHHMM());
  const sched = getEffectiveSchedule(today, settings);
  if (!sched.enabled) {
    return { open: false, detail: 'Zatvoreno · Neradni dan' };
  }
  const openMin = timeToMinutes(sched.start);
  const closeMin = timeToMinutes(sched.end);
  if (nowMin < openMin || nowMin >= closeMin) {
    return { open: false, detail: `Zatvoreno · Radno vrijeme ${sched.start}–${sched.end}` };
  }
  if (sched.breakStart && sched.breakEnd) {
    const bStart = timeToMinutes(sched.breakStart);
    const bEnd = timeToMinutes(sched.breakEnd);
    if (bStart < bEnd && nowMin >= bStart && nowMin < bEnd) {
      return { open: false, detail: `Pauza (${sched.breakStart}–${sched.breakEnd})` };
    }
  }
  return { open: true, detail: `Otvoreno do ${sched.end}` };
}

export function isSlotInBreak(
  startMin: number,
  durationMinutes: number,
  schedule: DaySchedule
): boolean {
  if (!schedule.breakStart || !schedule.breakEnd) return false;
  const bStart = timeToMinutes(schedule.breakStart);
  const bEnd = timeToMinutes(schedule.breakEnd);
  if (bStart >= bEnd) return false;
  const endMin = startMin + durationMinutes;
  return startMin < bEnd && endMin > bStart;
}

export function isActiveAppointment(status: Appointment['status']): boolean {
  return status !== 'otkazano' && status !== 'nije_dosao';
}

export function getAppointmentServicesLabel(apt: Appointment): string {
  if (apt.services && apt.services.length > 0) {
    return apt.services.map((s) => s.serviceName).join(' + ');
  }
  return apt.serviceName;
}

export function getAppointmentFinalAmount(apt: Appointment): number {
  if (typeof apt.finalAmountBam === 'number') return Math.max(0, apt.finalAmountBam);
  const discount = typeof apt.discountBam === 'number' ? apt.discountBam : 0;
  return Math.max(0, (apt.priceBam || 0) - discount);
}

export function getAppointmentPaymentStatus(apt: Appointment): PaymentStatus {
  if (apt.paymentStatus) return apt.paymentStatus;
  if (apt.status === 'zavrseno' && apt.paidAmountBam === undefined) return 'placeno';
  return 'nije_placeno';
}

export function getAppointmentPaidAmount(apt: Appointment): number {
  if (typeof apt.paidAmountBam === 'number') return Math.max(0, apt.paidAmountBam);
  if (apt.status === 'zavrseno' && !apt.paymentStatus) {
    return getAppointmentFinalAmount(apt);
  }
  return 0;
}

export function getAppointmentDebtAmount(apt: Appointment): number {
  if (!isActiveAppointment(apt.status)) return 0;
  return Math.max(0, getAppointmentFinalAmount(apt) - getAppointmentPaidAmount(apt));
}

export function findNextClientAppointment(
  appointments: Appointment[],
  todayISO: string,
  nowHHMM: string,
  employeeFilter: string
): Appointment | null {
  const candidates = appointments
    .filter((a) => a.date === todayISO)
    .filter((a) => (employeeFilter === 'all' ? true : a.employeeId === employeeFilter))
    .filter((a) => a.status !== 'otkazano' && a.status !== 'nije_dosao' && a.status !== 'zavrseno')
    .sort((a, b) => timeToMinutes(a.startTime) - timeToMinutes(b.startTime));

  if (candidates.length === 0) return null;

  // 1. Prioritize treatment currently in progress
  const inProgress = candidates.find((a) => a.status === 'u_toku');
  if (inProgress) return inProgress;

  const nowMin = timeToMinutes(nowHHMM);
  // 2. Otherwise pick the earliest active appointment whose end hasn't passed by >30 min
  const upcoming = candidates.find(
    (a) => timeToMinutes(a.startTime) + a.durationMinutes + (a.delayMinutes || 0) >= nowMin - 15
  );
  return upcoming || candidates[candidates.length - 1];
}

export function hasAppointmentConflict(
  appointments: Appointment[],
  candidate: {
    id?: string;
    date: string;
    startTime: string;
    durationMinutes: number;
    employeeId: string;
  }
): Appointment | null {
  const candStart = timeToMinutes(candidate.startTime);
  const candEnd = candStart + candidate.durationMinutes;

  for (const apt of appointments) {
    if (apt.id === candidate.id) continue;
    if (apt.date !== candidate.date) continue;
    if (apt.employeeId !== candidate.employeeId) continue;
    if (!isActiveAppointment(apt.status)) continue;

    const aptStart = timeToMinutes(apt.startTime);
    const aptEnd = aptStart + apt.durationMinutes;

    if (candStart < aptEnd && candEnd > aptStart) {
      return apt;
    }
  }
  return null;
}

export interface TimelineGap {
  startTime: string;
  endTime: string;
  durationMinutes: number;
}

export function computeFreeGapsForDay(
  appointments: Appointment[],
  schedule: DaySchedule,
  minGapMinutes = 30
): TimelineGap[] {
  if (!schedule.enabled) return [];
  const openMin = timeToMinutes(schedule.start);
  const closeMin = timeToMinutes(schedule.end);

  const occupied = appointments
    .filter((a) => isActiveAppointment(a.status))
    .map((a) => ({
      start: timeToMinutes(a.startTime),
      end: timeToMinutes(a.startTime) + a.durationMinutes,
    }));

  if (schedule.breakStart && schedule.breakEnd) {
    const bStart = timeToMinutes(schedule.breakStart);
    const bEnd = timeToMinutes(schedule.breakEnd);
    if (bStart < bEnd) {
      occupied.push({ start: bStart, end: bEnd });
    }
  }

  occupied.sort((a, b) => a.start - b.start);

  const merged: Array<{ start: number; end: number }> = [];
  for (const iv of occupied) {
    if (merged.length === 0 || iv.start > merged[merged.length - 1].end) {
      merged.push({ ...iv });
    } else {
      merged[merged.length - 1].end = Math.max(merged[merged.length - 1].end, iv.end);
    }
  }

  const gaps: TimelineGap[] = [];
  let cursor = openMin;

  for (const block of merged) {
    if (block.start > cursor && block.start - cursor >= minGapMinutes) {
      gaps.push({
        startTime: minutesToTime(cursor),
        endTime: minutesToTime(block.start),
        durationMinutes: block.start - cursor,
      });
    }
    cursor = Math.max(cursor, block.end);
  }

  if (closeMin > cursor && closeMin - cursor >= minGapMinutes) {
    gaps.push({
      startTime: minutesToTime(cursor),
      endTime: minutesToTime(closeMin),
      durationMinutes: closeMin - cursor,
    });
  }

  return gaps;
}

export function getAvailableStartSlots(
  appointments: Appointment[],
  date: string,
  employee: Employee | undefined,
  durationMinutes: number,
  settings: SalonSettings,
  ignoreAppointmentId?: string
): string[] {
  const schedule = getEffectiveSchedule(date, settings, employee);
  if (!schedule.enabled || !employee) return [];

  const openMin = timeToMinutes(schedule.start);
  const closeMin = timeToMinutes(schedule.end);
  const step = settings.slotIntervalMinutes || 30;
  const slots: string[] = [];

  for (let t = openMin; t + durationMinutes <= closeMin; t += step) {
    if (isSlotInBreak(t, durationMinutes, schedule)) continue;
    const startTime = minutesToTime(t);
    const conflict = hasAppointmentConflict(appointments, {
      id: ignoreAppointmentId,
      date,
      startTime,
      durationMinutes,
      employeeId: employee.id,
    });
    if (!conflict) {
      slots.push(startTime);
    }
  }

  return slots;
}

export interface TimeSlotStatus {
  time: string;
  conflict: Appointment | null;
  isBreak?: boolean;
}

export function getDaySlotStatuses(
  appointments: Appointment[],
  date: string,
  employee: Employee | undefined,
  durationMinutes: number,
  settings: SalonSettings,
  ignoreAppointmentId?: string
): TimeSlotStatus[] {
  const schedule = getEffectiveSchedule(date, settings, employee);
  if (!schedule.enabled || !employee) return [];

  const openMin = timeToMinutes(schedule.start);
  const closeMin = timeToMinutes(schedule.end);
  const step = settings.slotIntervalMinutes || 30;
  const checkDuration = Math.max(step, durationMinutes);
  const slots: TimeSlotStatus[] = [];

  for (let t = openMin; t + step <= closeMin; t += step) {
    const startTime = minutesToTime(t);
    const inBreak = isSlotInBreak(t, step, schedule);
    const conflict = hasAppointmentConflict(appointments, {
      id: ignoreAppointmentId,
      date,
      startTime,
      durationMinutes: checkDuration,
      employeeId: employee.id,
    });
    slots.push({ time: startTime, conflict, isBreak: inBreak });
  }

  return slots;
}

export function getWeekDatesISO(anchorIso: string): string[] {
  const dt = parseISODate(anchorIso);
  const dow = dt.getDay(); // 0=Sun, 1=Mon
  const diffToMon = dow === 0 ? -6 : 1 - dow;
  const monday = addDaysISO(anchorIso, diffToMon);
  return Array.from({ length: 7 }, (_, i) => addDaysISO(monday, i));
}

export function getMonthCalendarGrid(year: number, monthIndex: number): Array<string | null> {
  const firstDay = new Date(year, monthIndex, 1);
  const startDow = firstDay.getDay(); // 0=Sun
  const leadingEmpty = startDow === 0 ? 6 : startDow - 1; // Monday-first
  const daysInMonth = new Date(year, monthIndex + 1, 0).getDate();

  const cells: Array<string | null> = [];
  for (let i = 0; i < leadingEmpty; i++) cells.push(null);
  for (let day = 1; day <= daysInMonth; day++) {
    const mm = String(monthIndex + 1).padStart(2, '0');
    const dd = String(day).padStart(2, '0');
    cells.push(`${year}-${mm}-${dd}`);
  }
  while (cells.length % 7 !== 0) cells.push(null);
  return cells;
}

export function normalizePhoneDigits(phone: string): string {
  const raw = (phone || '').replace(/[^\d+]/g, '');
  if (!raw) return '';
  if (raw.startsWith('+')) return raw.slice(1);
  if (raw.startsWith('00')) return raw.slice(2);
  if (raw.startsWith('0')) return `387${raw.slice(1)}`;
  return raw;
}
