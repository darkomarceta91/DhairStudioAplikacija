import React, { useMemo, useState } from 'react';
import { Award, Calendar as CalendarIcon, ChevronLeft, ChevronRight, Clock, Plus } from 'lucide-react';
import { useSalon } from '../context/SalonContext';
import { DEFAULT_LOYALTY_SETTINGS } from '../data/seedData';
import { Appointment, Customer, STATUS_META } from '../types/salon';
import {
  addDaysISO,
  computeFreeGapsForDay,
  DAY_NAMES_FULL,
  DAY_NAMES_SHORT,
  formatBam,
  formatDateDMY,
  formatDuration,
  formatLongDate,
  getAppointmentFinalAmount,
  getAppointmentServicesLabel,
  getDaySlotStatuses,
  getEffectiveSchedule,
  getMonthCalendarGrid,
  getTodayISO,
  getWeekDatesISO,
  isActiveAppointment,
  isOccupyingSlot,
  MONTH_NAMES,
  parseISODate,
  timeToMinutes,
} from '../utils/formatters';

interface CalendarScreenProps {
  onNewAppointment: (prefill?: {
    date?: string;
    startTime?: string;
    employeeId?: string;
  }) => void;
  onSelectAppointment: (apt: Appointment) => void;
  onOpenScheduleSettings: () => void;
}

type CalendarMode = 'dan' | 'sedmica' | 'mjesec';

export const CalendarScreen: React.FC<CalendarScreenProps> = ({
  onNewAppointment,
  onSelectAppointment,
  onOpenScheduleSettings,
}) => {
  const { appointments, customers, employees, settings, currentUser } = useSalon();
  const [mode, setMode] = useState<CalendarMode>('dan');
  const [selectedDate, setSelectedDate] = useState<string>(getTodayISO());
  const [employeeFilter, setEmployeeFilter] = useState<string>('all');

  const isOwner = currentUser.role === 'owner';
  const effectiveFilter = isOwner ? employeeFilter : currentUser.id;
  const todayISO = getTodayISO();
  const loyaltyCfg = settings.loyaltySettings || DEFAULT_LOYALTY_SETTINGS;
  const loyaltyThreshold = Math.max(1, loyaltyCfg.rewardThresholdPoints || 100);
  const loyaltyDiscountPct = Math.max(0, loyaltyCfg.rewardDiscountPercent || 15);

  const customerMap = useMemo(() => {
    const map = new Map<string, Customer>();
    for (const c of customers) map.set(c.id, c);
    return map;
  }, [customers]);

  const isAptLoyaltyReady = (apt: Appointment) => {
    if (!loyaltyCfg.enabled || !isOccupyingSlot(apt.status)) return false;
    if (apt.discountBam && apt.discountBam > 0 && apt.note?.includes('Popust lojalnosti')) {
      return false;
    }
    const cust = customerMap.get(apt.customerId);
    return (cust?.loyaltyPoints || 0) >= loyaltyThreshold;
  };

  const activeEmployees = useMemo(() => employees.filter((e) => e.active), [employees]);
  const selectedEmployee = useMemo(
    () => activeEmployees.find((e) => e.id === effectiveFilter),
    [activeEmployees, effectiveFilter]
  );

  const navigatePeriod = (dir: -1 | 1) => {
    if (mode === 'dan') {
      setSelectedDate((d) => addDaysISO(d, dir));
    } else if (mode === 'sedmica') {
      setSelectedDate((d) => addDaysISO(d, dir * 7));
    } else {
      const dt = parseISODate(selectedDate);
      const next = new Date(dt.getFullYear(), dt.getMonth() + dir, 1);
      const yy = next.getFullYear();
      const mm = String(next.getMonth() + 1).padStart(2, '0');
      setSelectedDate(`${yy}-${mm}-01`);
    }
  };

  const dayAppointments = useMemo(() => {
    return appointments
      .filter((a) => a.date === selectedDate && isActiveAppointment(a.status))
      .filter((a) => (effectiveFilter === 'all' ? true : a.employeeId === effectiveFilter))
      .sort((a, b) => timeToMinutes(a.startTime) - timeToMinutes(b.startTime));
  }, [appointments, selectedDate, effectiveFilter]);

  const daySchedule = useMemo(
    () => getEffectiveSchedule(selectedDate, settings, selectedEmployee),
    [selectedDate, settings, selectedEmployee]
  );

  const availabilityByEmployee = useMemo(() => {
    const targets = selectedEmployee
      ? [selectedEmployee]
      : isOwner
      ? activeEmployees
      : [currentUser];
    const step = settings.slotIntervalMinutes || 30;
    return targets.map((emp) => {
      const schedule = getEffectiveSchedule(selectedDate, settings, emp);
      const slotStatuses = getDaySlotStatuses(appointments, selectedDate, emp, step, settings);
      const empDayApts = appointments.filter(
        (a) => a.date === selectedDate && a.employeeId === emp.id && isOccupyingSlot(a.status)
      );
      const freeGaps = computeFreeGapsForDay(empDayApts, schedule, 30);
      const freeCount = slotStatuses.filter((s) => !s.conflict).length;
      const busyCount = slotStatuses.filter((s) => Boolean(s.conflict)).length;
      return {
        employee: emp,
        schedule,
        slotStatuses,
        freeGaps,
        freeCount,
        busyCount,
      };
    });
  }, [selectedEmployee, isOwner, activeEmployees, currentUser, appointments, selectedDate, settings]);

  const weekDates = useMemo(() => getWeekDatesISO(selectedDate), [selectedDate]);

  const parsedAnchor = parseISODate(selectedDate);
  const monthGrid = useMemo(
    () => getMonthCalendarGrid(parsedAnchor.getFullYear(), parsedAnchor.getMonth()),
    [parsedAnchor]
  );

  return (
    <div className="space-y-5 pb-24 lg:pb-10">
      {/* Header & Controls */}
      <div className="rounded-3xl bg-white border border-[#C59B43]/30 p-5 shadow-[0_4px_24px_rgba(20,18,16,0.04)] space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h1 className="font-display text-2xl sm:text-3xl font-semibold text-[#141210]">
              Kalendar termina
            </h1>
            <p className="text-sm text-[#6F675E]">
              Pregled zakazanih i slobodnih termina po danima i zaposlenima
            </p>
          </div>

          <button
            type="button"
            onClick={onOpenScheduleSettings}
            className="min-h-[44px] px-4 rounded-xl bg-[#F7F1E4] border border-[#DEC68E] text-sm font-medium text-[#141210] hover:bg-[#EFE4CC] transition-colors whitespace-nowrap shrink-0 self-start sm:self-center cursor-pointer"
          >
            Radno vrijeme
          </button>
        </div>

        {/* View Mode + Date Navigation */}
        <div className="flex flex-col md:flex-row md:items-center justify-between gap-3">
          <div className="inline-flex items-center p-1 bg-[#FAF8F4] rounded-xl border border-[#141210]/10 self-start">
            {(
              [
                ['dan', 'Dan'],
                ['sedmica', 'Sedmica'],
                ['mjesec', 'Mjesec'],
              ] as Array<[CalendarMode, string]>
            ).map(([key, label]) => (
              <button
                key={key}
                type="button"
                onClick={() => setMode(key)}
                className={`min-h-[40px] px-4 rounded-lg text-sm font-medium whitespace-nowrap transition-colors cursor-pointer ${
                  mode === key
                    ? 'bg-[#141210] text-[#E4C67D]'
                    : 'text-[#6F675E] hover:text-[#141210]'
                }`}
              >
                {label}
              </button>
            ))}
          </div>

          <div className="flex items-center gap-2 min-w-0">
            <button
              type="button"
              onClick={() => navigatePeriod(-1)}
              aria-label="Prethodni period"
              className="min-w-[44px] min-h-[44px] rounded-xl border border-[#141210]/12 bg-white flex items-center justify-center text-[#141210] hover:bg-[#F7F1E4] shrink-0 cursor-pointer"
            >
              <ChevronLeft className="w-5 h-5" />
            </button>
            <button
              type="button"
              onClick={() => setSelectedDate(todayISO)}
              className="flex-1 sm:flex-none min-w-0 min-h-[44px] px-3 sm:px-4 rounded-xl border border-[#141210]/12 bg-white text-xs sm:text-sm font-medium text-[#141210] hover:bg-[#F7F1E4] whitespace-nowrap truncate tabular-nums cursor-pointer"
            >
              Danas · {formatDateDMY(todayISO)}
            </button>
            <button
              type="button"
              onClick={() => navigatePeriod(1)}
              aria-label="Sljedeći period"
              className="min-w-[44px] min-h-[44px] rounded-xl border border-[#141210]/12 bg-white flex items-center justify-center text-[#141210] hover:bg-[#F7F1E4] shrink-0 cursor-pointer"
            >
              <ChevronRight className="w-5 h-5" />
            </button>
          </div>
        </div>

        {/* 1-Tap 7-Day Quick Strip in Daily Mode */}
        {mode === 'dan' && (
          <div className="grid grid-cols-7 gap-1.5 pt-1">
            {weekDates.map((iso) => {
              const dt = parseISODate(iso);
              const isSelected = iso === selectedDate;
              const isToday = iso === todayISO;
              const count = appointments
                .filter((a) => a.date === iso && isOccupyingSlot(a.status))
                .filter((a) =>
                  effectiveFilter === 'all' ? true : a.employeeId === effectiveFilter
                ).length;

              return (
                <button
                  key={iso}
                  type="button"
                  onClick={() => setSelectedDate(iso)}
                  className={`min-h-[58px] rounded-2xl border px-1 py-1.5 flex flex-col items-center justify-center gap-0.5 transition-colors cursor-pointer ${
                    isSelected
                      ? 'bg-[#141210] border-[#C59B43] text-white'
                      : isToday
                      ? 'bg-[#F7F1E4] border-[#C59B43]/60 text-[#141210]'
                      : 'bg-[#FAF8F4] border-[#141210]/10 text-[#141210] hover:bg-[#F7F1E4]'
                  }`}
                >
                  <span
                    className={`text-[10px] font-medium ${
                      isSelected ? 'text-white/75' : 'text-[#6F675E]'
                    }`}
                  >
                    {DAY_NAMES_SHORT[dt.getDay()]}
                  </span>
                  <span className="font-sans text-sm font-bold tabular-nums leading-none">
                    {dt.getDate()}
                  </span>
                  <span
                    className={`text-[10px] font-semibold tabular-nums leading-none ${
                      isSelected
                        ? 'text-[#E4C67D]'
                        : count > 0
                        ? 'text-[#7A5A1B]'
                        : 'text-[#6F675E]/70'
                    }`}
                  >
                    {count > 0 ? `${count}` : '—'}
                  </span>
                </button>
              );
            })}
          </div>
        )}

        {/* Employee Filter */}
        {isOwner && activeEmployees.length > 1 && (
          <div className="flex items-center gap-1.5 overflow-x-auto pb-1">
            <button
              type="button"
              onClick={() => setEmployeeFilter('all')}
              className={`min-h-[42px] px-4 rounded-xl text-sm font-medium whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                employeeFilter === 'all'
                  ? 'bg-[#141210] border border-[#C59B43]/50 text-[#E4C67D]'
                  : 'bg-[#FAF8F4] text-[#6F675E] hover:text-[#141210]'
              }`}
            >
              Sve zaposlene
            </button>
            {activeEmployees.map((emp) => (
              <button
                key={emp.id}
                type="button"
                onClick={() => setEmployeeFilter(emp.id)}
                className={`min-h-[42px] px-4 rounded-xl text-sm font-medium whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                  employeeFilter === emp.id
                    ? 'bg-[#141210] border border-[#C59B43]/50 text-[#E4C67D]'
                    : 'bg-[#FAF8F4] text-[#6F675E] hover:text-[#141210]'
                }`}
              >
                {emp.name}
              </button>
            ))}
          </div>
        )}
      </div>

      {/* DAILY VIEW */}
      {mode === 'dan' && (
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-5">
          {/* Left: Appointments for selected date */}
          <div className="lg:col-span-7 space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2.5">
              <div className="min-w-0">
                <h2 className="font-display text-xl font-semibold text-[#141210] truncate">
                  {formatLongDate(selectedDate)}
                </h2>
                <p className="text-xs text-[#6F675E] tabular-nums">
                  {daySchedule.enabled
                    ? `Radno vrijeme: ${daySchedule.start} – ${daySchedule.end}`
                    : 'Neradni dan'}
                </p>
              </div>
              <button
                type="button"
                onClick={() =>
                  onNewAppointment({
                    date: selectedDate,
                    employeeId: effectiveFilter !== 'all' ? effectiveFilter : undefined,
                  })
                }
                className="min-h-[44px] px-4 rounded-xl bg-[#141210] border border-[#C59B43]/50 text-[#FAF8F4] text-sm font-medium flex items-center gap-1.5 hover:bg-[#29241F] whitespace-nowrap shrink-0 cursor-pointer"
              >
                <Plus className="w-4 h-4 text-[#E4C67D] shrink-0" />
                <span>Novi termin</span>
              </button>
            </div>

            {dayAppointments.length === 0 ? (
              <div className="rounded-2xl bg-white border border-[#C59B43]/25 p-6 text-center">
                <CalendarIcon className="w-8 h-8 text-[#C59B43] mx-auto" />
                <p className="mt-2 text-sm font-medium text-[#141210]">
                  Nema zakazanih termina za {formatDateDMY(selectedDate)}
                </p>
                <p className="mt-1 text-xs text-[#6F675E]">
                  Odaberite slobodno vrijeme u satnici da odmah zakažete.
                </p>
              </div>
            ) : (
              <div className="space-y-2.5">
                {dayAppointments.map((apt) => {
                  const st = STATUS_META[apt.status];
                  const loyaltyReady = isAptLoyaltyReady(apt);
                  const pts = customerMap.get(apt.customerId)?.loyaltyPoints || 0;
                  return (
                    <button
                      key={apt.id}
                      type="button"
                      onClick={() => onSelectAppointment(apt)}
                      className={`w-full text-left rounded-2xl p-4 flex items-center justify-between gap-3 hover:shadow-sm transition-shadow cursor-pointer ${
                        loyaltyReady
                          ? 'bg-gradient-to-br from-[#FFFDF5] to-[#FAF1D6] border-2 border-[#C59B43] ring-2 ring-[#E4C67D]/30'
                          : `border ${st.border} ${st.bg}`
                      }`}
                    >
                      <div className="flex items-center gap-3.5 min-w-0">
                        <div className="w-14 shrink-0">
                          <p className="font-sans text-base font-bold text-[#141210] tabular-nums">
                            {apt.startTime}
                          </p>
                          <p className="text-xs text-[#6F675E] tabular-nums">
                            {apt.durationMinutes} min
                          </p>
                        </div>
                        <div className="min-w-0">
                          <div className="flex items-center gap-2 flex-wrap">
                            <p className="text-sm font-semibold text-[#141210] truncate">
                              {apt.customerName}
                            </p>
                            <span className={`text-xs font-semibold ${st.text}`}>
                              {st.label}
                            </span>
                          </div>
                          {loyaltyReady && (
                            <p className="text-[11px] font-bold text-[#7A5A1B] flex items-center gap-1 mt-0.5">
                              <Award className="w-3.5 h-3.5 text-[#B5892F] shrink-0" />
                              <span>
                                Kvota lojalnosti ({pts} bod. · -{loyaltyDiscountPct}% popusta)
                              </span>
                            </p>
                          )}
                          <p className="text-xs text-[#6F675E] truncate mt-0.5">
                            {getAppointmentServicesLabel(apt)} · {apt.employeeName}
                          </p>
                        </div>
                      </div>
                      <span className="font-sans text-sm font-bold text-[#7A5A1B] tabular-nums shrink-0">
                        {formatBam(getAppointmentFinalAmount(apt))}
                      </span>
                    </button>
                  );
                })}
              </div>
            )}
          </div>

          {/* Right: Free Windows + All Time Slots per Employee */}
          <div className="lg:col-span-5 space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h2 className="font-display text-xl font-semibold text-[#141210]">
                Satnica ({formatDateDMY(selectedDate)})
              </h2>
              <div className="flex items-center gap-3 text-xs text-[#6F675E]">
                <span className="inline-flex items-center gap-1.5">
                  <span className="w-2.5 h-2.5 rounded-sm bg-white border border-[#141210]/25" />
                  Slobodno
                </span>
                <span className="inline-flex items-center gap-1.5 text-[#141210] font-medium">
                  <span className="w-2.5 h-2.5 rounded-sm bg-[#141210] border border-[#C59B43]" />
                  Zauzeto
                </span>
              </div>
            </div>

            {availabilityByEmployee.map(
              ({ employee, schedule, slotStatuses, freeGaps, freeCount, busyCount }) => (
                <div
                  key={employee.id}
                  className="rounded-2xl bg-white border border-[#C59B43]/25 p-4 space-y-3"
                >
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2.5 min-w-0">
                      <img
                        src={employee.avatar}
                        alt={employee.name}
                        referrerPolicy="no-referrer"
                        className="w-9 h-9 rounded-xl object-cover shrink-0"
                      />
                      <div className="min-w-0">
                        <p className="text-sm font-semibold text-[#141210] truncate">
                          {employee.name}
                        </p>
                        <p className="text-xs text-[#6F675E] tabular-nums">
                          {schedule.enabled ? `${schedule.start} – ${schedule.end}` : 'Neradni dan'}
                        </p>
                      </div>
                    </div>
                    <div className="text-right text-xs tabular-nums shrink-0">
                      <span className="font-medium text-[#1F6B3D]">{freeCount} slobodno</span>
                      {busyCount > 0 && (
                        <span className="block font-semibold text-[#7A5A1B]">
                          {busyCount} zauzeto
                        </span>
                      )}
                    </div>
                  </div>

                  {schedule.enabled && freeGaps.length > 0 && (
                    <div className="flex flex-wrap gap-1.5">
                      {freeGaps.map((gap) => (
                        <button
                          key={`${gap.startTime}-${gap.endTime}`}
                          type="button"
                          onClick={() =>
                            onNewAppointment({
                              date: selectedDate,
                              startTime: gap.startTime,
                              employeeId: employee.id,
                            })
                          }
                          className="min-h-[34px] px-2.5 rounded-lg bg-[#F7F1E4] border border-[#DEC68E] text-[11px] font-semibold text-[#7A5A1B] hover:bg-[#EFE4CC] tabular-nums cursor-pointer"
                        >
                          {gap.startTime}–{gap.endTime} ({formatDuration(gap.durationMinutes)})
                        </button>
                      ))}
                    </div>
                  )}

                  {!schedule.enabled ? (
                    <p className="text-xs text-[#6F675E]">
                      Zaposlena ne radi u{' '}
                      {DAY_NAMES_FULL[parseISODate(selectedDate).getDay()].toLowerCase()}.
                    </p>
                  ) : slotStatuses.length === 0 ? (
                    <p className="text-xs text-[#6F675E]">Nema definisanih termina za ovaj dan.</p>
                  ) : (
                    <div className="grid grid-cols-4 sm:grid-cols-5 gap-1.5">
                      {slotStatuses.map(({ time, conflict }) =>
                        conflict ? (
                          <button
                            key={time}
                            type="button"
                            onClick={() => onSelectAppointment(conflict)}
                            title={`Zauzeto: ${conflict.customerName} (${getAppointmentServicesLabel(conflict)})`}
                            className="min-h-[44px] px-1 rounded-xl bg-[#141210] border border-[#C59B43]/55 text-xs font-semibold text-[#FAF8F4] hover:bg-[#29241F] tabular-nums transition-colors flex flex-col items-center justify-center leading-tight cursor-pointer overflow-hidden"
                          >
                            <span>{time}</span>
                            <span className="text-[10px] font-medium text-[#E4C67D] truncate max-w-full px-1">
                              {conflict.customerName.split(' ')[0]}
                            </span>
                          </button>
                        ) : (
                          <button
                            key={time}
                            type="button"
                            onClick={() =>
                              onNewAppointment({
                                date: selectedDate,
                                startTime: time,
                                employeeId: employee.id,
                              })
                            }
                            className="min-h-[44px] rounded-xl bg-white border border-[#141210]/12 text-xs font-semibold text-[#141210] hover:bg-[#F7F1E4] hover:border-[#C59B43] tabular-nums transition-colors cursor-pointer"
                          >
                            {time}
                          </button>
                        )
                      )}
                    </div>
                  )}
                </div>
              )
            )}
          </div>
        </div>
      )}

      {/* WEEKLY VIEW */}
      {mode === 'sedmica' && (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-7 gap-3">
          {weekDates.map((iso) => {
            const dt = parseISODate(iso);
            const isSelected = iso === selectedDate;
            const isToday = iso === todayISO;
            const list = appointments
              .filter((a) => a.date === iso && isActiveAppointment(a.status))
              .filter((a) => (effectiveFilter === 'all' ? true : a.employeeId === effectiveFilter))
              .sort((a, b) => timeToMinutes(a.startTime) - timeToMinutes(b.startTime));
            const sched = getEffectiveSchedule(iso, settings, selectedEmployee);

            return (
              <div
                key={iso}
                className={`rounded-2xl bg-white border p-3 flex flex-col justify-between min-h-[200px] ${
                  isSelected ? 'border-[#C59B43] ring-1 ring-[#C59B43]/45' : 'border-[#141210]/10'
                }`}
              >
                <div>
                  <button
                    type="button"
                    onClick={() => {
                      setSelectedDate(iso);
                      setMode('dan');
                    }}
                    className="w-full text-left pb-2 border-b border-[#141210]/10 flex items-center justify-between cursor-pointer"
                  >
                    <div>
                      <p className="text-xs font-medium text-[#6F675E]">
                        {DAY_NAMES_SHORT[dt.getDay()]}
                      </p>
                      <p className="font-sans text-base font-bold text-[#141210] tabular-nums">
                        {formatDateDMY(iso).slice(0, 5)}
                      </p>
                    </div>
                    {isToday && (
                      <span className="text-[11px] font-semibold text-[#7A5A1B]">Danas</span>
                    )}
                  </button>

                  {!sched.enabled ? (
                    <p className="mt-3 text-xs text-[#6F675E]">Neradni dan</p>
                  ) : list.length === 0 ? (
                    <p className="mt-3 text-xs text-[#6F675E]">Slobodno čitav dan</p>
                  ) : (
                    <div className="mt-2.5 space-y-1.5">
                      {list.map((apt) => {
                        const st = STATUS_META[apt.status];
                        const loyaltyReady = isAptLoyaltyReady(apt);
                        return (
                          <button
                            key={apt.id}
                            type="button"
                            onClick={() => onSelectAppointment(apt)}
                            className={`w-full text-left rounded-xl px-2.5 py-2 cursor-pointer ${
                              loyaltyReady
                                ? 'bg-[#FFFDF5] border-2 border-[#C59B43]'
                                : `${st.bg} border ${st.border}`
                            }`}
                          >
                            <div className="flex items-center justify-between text-xs font-bold text-[#141210] tabular-nums">
                              <span>{apt.startTime}</span>
                              <span>{loyaltyReady ? `★ -${loyaltyDiscountPct}%` : `${apt.durationMinutes}m`}</span>
                            </div>
                            <p className="text-xs font-medium text-[#141210] truncate mt-0.5">
                              {apt.customerName}
                            </p>
                            <p className="text-[11px] text-[#6F675E] truncate">
                              {getAppointmentServicesLabel(apt)}
                            </p>
                          </button>
                        );
                      })}
                    </div>
                  )}
                </div>

                {sched.enabled && (
                  <button
                    type="button"
                    onClick={() =>
                      onNewAppointment({
                        date: iso,
                        employeeId: effectiveFilter !== 'all' ? effectiveFilter : undefined,
                      })
                    }
                    className="mt-3 min-h-[40px] w-full rounded-xl bg-[#FAF8F4] text-xs font-medium text-[#141210] hover:bg-[#F7F1E4] transition-colors flex items-center justify-center gap-1 cursor-pointer"
                  >
                    <Plus className="w-3.5 h-3.5 text-[#B5892F]" />
                    Dodaj
                  </button>
                )}
              </div>
            );
          })}
        </div>
      )}

      {/* MONTHLY VIEW */}
      {mode === 'mjesec' && (
        <div className="rounded-3xl bg-white border border-[#C59B43]/30 p-4 sm:p-6 space-y-4">
          <div className="flex items-center justify-between">
            <h2 className="font-display text-2xl font-semibold text-[#141210]">
              {MONTH_NAMES[parsedAnchor.getMonth()]} {parsedAnchor.getFullYear()}.
            </h2>
            <div className="flex items-center gap-3 text-xs text-[#6F675E]">
              <span className="inline-flex items-center gap-1.5">
                <Clock className="w-3.5 h-3.5 text-[#C59B43]" />
                Dodirnite dan za detalje
              </span>
            </div>
          </div>

          <div className="grid grid-cols-7 gap-1.5 text-center text-xs font-medium text-[#6F675E]">
            {['Pon', 'Uto', 'Sri', 'Čet', 'Pet', 'Sub', 'Ned'].map((d) => (
              <div key={d} className="py-1.5">
                {d}
              </div>
            ))}
          </div>

          <div className="grid grid-cols-7 gap-1.5">
            {monthGrid.map((iso, i) => {
              if (!iso) {
                return <div key={`empty-${i}`} className="min-h-[68px] sm:min-h-[82px]" />;
              }
              const dayNum = Number(iso.split('-')[2]);
              const dayApts = appointments
                .filter((a) => a.date === iso && isActiveAppointment(a.status))
                .filter((a) =>
                  effectiveFilter === 'all' ? true : a.employeeId === effectiveFilter
                );
              const hasLoyalClient = dayApts.some((a) => isAptLoyaltyReady(a));
              const isToday = iso === todayISO;
              const isSelected = iso === selectedDate;
              const sched = getEffectiveSchedule(iso, settings, selectedEmployee);

              return (
                <button
                  key={iso}
                  type="button"
                  onClick={() => {
                    setSelectedDate(iso);
                    setMode('dan');
                  }}
                  className={`min-h-[68px] sm:min-h-[82px] rounded-2xl border p-2 text-left flex flex-col justify-between transition-colors cursor-pointer ${
                    isSelected
                      ? 'border-[#C59B43] bg-[#F7F1E4]'
                      : hasLoyalClient
                      ? 'border-[#C59B43] bg-[#FFFDF5]'
                      : sched.enabled
                      ? 'border-[#141210]/10 bg-[#FAF8F4]/70 hover:bg-[#F7F1E4]'
                      : 'border-[#141210]/5 bg-[#F2F0EC]/60 text-[#6F675E]'
                  }`}
                >
                  <div className="flex items-center justify-between w-full">
                    <span
                      className={`font-sans text-sm font-bold tabular-nums ${
                        isToday ? 'text-[#7A5A1B]' : 'text-[#141210]'
                      }`}
                    >
                      {dayNum}
                    </span>
                    {dayApts.length > 0 && (
                      <span className="font-sans text-[11px] font-bold text-[#7A5A1B] tabular-nums">
                        {dayApts.length}
                      </span>
                    )}
                  </div>
                  <div className="w-full">
                    {!sched.enabled ? (
                      <span className="text-[10px] text-[#6F675E] hidden sm:inline">Ne radi</span>
                    ) : dayApts.length > 0 ? (
                      <span className="text-[10px] text-[#4D463F] hidden sm:inline">
                        {dayApts.length === 1 ? '1 termin' : `${dayApts.length} termina`}
                      </span>
                    ) : (
                      <span className="text-[10px] text-[#6F675E] hidden sm:inline">Slobodno</span>
                    )}
                  </div>
                </button>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
};
