import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  Award,
  Bell,
  BellOff,
  CalendarDays,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Clock,
  MessageCircle,
  Phone,
  Plus,
  Scissors,
  SlidersHorizontal,
  Sparkles,
  UserCheck,
  XCircle,
} from 'lucide-react';
import { useSalon } from '../context/SalonContext';
import { DEFAULT_LOYALTY_SETTINGS } from '../data/seedData';
import { Appointment, Customer, STATUS_META } from '../types/salon';
import {
  addDaysISO,
  computeFreeGapsForDay,
  DAY_NAMES_FULL,
  findNextClientAppointment,
  formatBam,
  formatDateDMY,
  formatDuration,
  formatLongDate,
  getAppointmentFinalAmount,
  getAppointmentServicesLabel,
  getCurrentTimeHHMM,
  getDaySlotStatuses,
  getEffectiveSchedule,
  getTodayISO,
  isActiveAppointment,
  isOccupyingSlot,
  isSalonOpenNow,
  minutesToTime,
  parseISODate,
  timeToMinutes,
} from '../utils/formatters';
import {
  getNextUpcomingReminderPreview,
  getNotificationPermission,
  isNotificationSupported,
  requestNotificationPermission,
  showSalonNotification,
} from '../utils/notifications';

interface TodayScreenProps {
  onNewAppointment: (prefill?: {
    date?: string;
    startTime?: string;
    employeeId?: string;
  }) => void;
  onSelectAppointment: (apt: Appointment) => void;
  onEditAppointment: (apt: Appointment) => void;
  onOpenCustomer: (customerId: string) => void;
  onCompleteAndCheckout: (apt: Appointment) => void;
  onNotify: (msg: string) => void;
}

interface SwipeableCardProps {
  enabled: boolean;
  onSwipeRight: () => void;
  onSwipeLeft: () => void;
  children: React.ReactNode;
}

const SwipeableAppointmentCard: React.FC<SwipeableCardProps> = ({
  enabled,
  onSwipeRight,
  onSwipeLeft,
  children,
}) => {
  const [offsetX, setOffsetX] = useState(0);
  const [dragging, setDragging] = useState(false);
  const touchStartRef = useRef<{ x: number; y: number } | null>(null);
  const lockRef = useRef<'none' | 'horizontal' | 'vertical'>('none');
  const justSwipedRef = useRef(false);

  const handleTouchStart = (e: React.TouchEvent) => {
    if (!enabled || e.touches.length !== 1) return;
    const t = e.touches[0];
    touchStartRef.current = { x: t.clientX, y: t.clientY };
    lockRef.current = 'none';
    setDragging(true);
  };

  const handleTouchMove = (e: React.TouchEvent) => {
    if (!enabled || !touchStartRef.current || e.touches.length !== 1) return;
    const t = e.touches[0];
    const dx = t.clientX - touchStartRef.current.x;
    const dy = t.clientY - touchStartRef.current.y;

    if (lockRef.current === 'none') {
      if (Math.abs(dy) > 10 && Math.abs(dy) >= Math.abs(dx)) {
        lockRef.current = 'vertical';
        return;
      }
      if (Math.abs(dx) > 10 && Math.abs(dx) > Math.abs(dy) * 1.15) {
        lockRef.current = 'horizontal';
      } else {
        return;
      }
    }

    if (lockRef.current === 'horizontal') {
      const clamped = Math.max(-115, Math.min(115, dx));
      setOffsetX(clamped);
    }
  };

  const finishTouch = () => {
    if (!enabled) return;
    setDragging(false);
    const current = offsetX;
    touchStartRef.current = null;
    lockRef.current = 'none';

    if (Math.abs(current) > 16) {
      justSwipedRef.current = true;
      window.setTimeout(() => {
        justSwipedRef.current = false;
      }, 220);
    }

    setOffsetX(0);

    if (current >= 58) {
      onSwipeRight();
    } else if (current <= -58) {
      onSwipeLeft();
    }
  };

  const handleClickCapture = (e: React.MouseEvent) => {
    if (justSwipedRef.current) {
      e.stopPropagation();
      e.preventDefault();
    }
  };

  const showRightBg = offsetX > 8;
  const showLeftBg = offsetX < -8;

  return (
    <div
      className="relative overflow-hidden rounded-3xl touch-pan-y"
      onTouchStart={handleTouchStart}
      onTouchMove={handleTouchMove}
      onTouchEnd={finishTouch}
      onTouchCancel={finishTouch}
      onClickCapture={handleClickCapture}
    >
      {showRightBg && (
        <div className="absolute inset-0 bg-[#E9F5EE] border border-[#1F6B3D]/30 rounded-3xl flex items-center justify-start px-5 text-[#1F6B3D]">
          <div className="flex items-center gap-2 font-semibold text-sm">
            <CheckCircle2 className="w-5 h-5 shrink-0" />
            <span>Gotovo</span>
          </div>
        </div>
      )}

      {showLeftBg && (
        <div className="absolute inset-0 bg-[#141210] border border-[#C59B43]/50 rounded-3xl flex items-center justify-end px-5 text-[#E4C67D]">
          <div className="flex items-center gap-2 font-semibold text-sm">
            <span>Otkaži</span>
            <XCircle className="w-5 h-5 shrink-0" />
          </div>
        </div>
      )}

      <div
        style={{
          transform: offsetX !== 0 ? `translateX(${offsetX}px)` : undefined,
        }}
        className={`relative z-10 ${dragging ? '' : 'transition-transform duration-200 ease-out'}`}
      >
        {children}
      </div>
    </div>
  );
};

export const TodayScreen: React.FC<TodayScreenProps> = ({
  onNewAppointment,
  onSelectAppointment,
  onNotify,
}) => {
  const {
    appointments,
    customers,
    employees,
    currentUser,
    setCurrentUserId,
    settings,
    updateSettings,
    updateAppointmentStatus,
    redeemCustomerLoyaltyReward,
    dataLoading,
    openReminderModalFor,
    seedStarterSalon,
    seedSampleRecords,
    services,
  } = useSalon();

  const isOwner = currentUser.role === 'owner';
  const todayISO = getTodayISO();
  const tomorrowISO = useMemo(() => addDaysISO(todayISO, 1), [todayISO]);
  const dayAfterISO = useMemo(() => addDaysISO(todayISO, 2), [todayISO]);
  const loyaltyCfg = settings.loyaltySettings || DEFAULT_LOYALTY_SETTINGS;
  const loyaltyThreshold = Math.max(1, loyaltyCfg.rewardThresholdPoints || 100);
  const loyaltyDiscountPct = Math.max(0, loyaltyCfg.rewardDiscountPercent || 15);

  const [employeeFilter, setEmployeeFilter] = useState<string>('all');
  const [plannerDate, setPlannerDate] = useState<string>(todayISO);
  const [logoError, setLogoError] = useState(false);
  const [nowHHMM, setNowHHMM] = useState<string>(getCurrentTimeHHMM());
  const [togglingReminder, setTogglingReminder] = useState(false);

  const [confirmAction, setConfirmAction] = useState<{
    type: 'complete' | 'cancel' | 'redeem';
    apt: Appointment;
  } | null>(null);
  const [processingAction, setProcessingAction] = useState(false);
  const [expandedAptIds, setExpandedAptIds] = useState<string[]>([]);

  const toggleAptExpanded = (id: string) => {
    setExpandedAptIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id]
    );
  };

  useEffect(() => {
    const id = window.setInterval(() => {
      setNowHHMM(getCurrentTimeHHMM());
    }, 15000);
    return () => window.clearInterval(id);
  }, []);

  const customerMap = useMemo(() => {
    const map = new Map<string, Customer>();
    for (const c of customers) map.set(c.id, c);
    return map;
  }, [customers]);

  const getLoyaltyInfo = (apt: Appointment) => {
    const cust = customerMap.get(apt.customerId);
    const points = cust?.loyaltyPoints || 0;
    const discountApplied = Boolean(
      apt.discountBam && apt.discountBam > 0 && apt.note?.includes('Popust lojalnosti')
    );
    const rewardReady =
      loyaltyCfg.enabled &&
      points >= loyaltyThreshold &&
      !discountApplied &&
      isOccupyingSlot(apt.status);
    return { points, discountApplied, rewardReady };
  };

  const activeEmployees = useMemo(() => employees.filter((e) => e.active), [employees]);
  const effectiveFilter = isOwner ? employeeFilter : currentUser.id;
  const salonOpenState = useMemo(() => isSalonOpenNow(settings), [settings, nowHHMM]);

  const plannerEmployee = useMemo(() => {
    if (effectiveFilter !== 'all') {
      return activeEmployees.find((e) => e.id === effectiveFilter) || currentUser;
    }
    return activeEmployees.find((e) => e.id === currentUser.id) || activeEmployees[0] || currentUser;
  }, [effectiveFilter, activeEmployees, currentUser]);

  const plannerSchedule = useMemo(
    () => getEffectiveSchedule(plannerDate, settings, plannerEmployee),
    [plannerDate, settings, plannerEmployee]
  );

  const plannerSlots = useMemo(() => {
    const step = settings.slotIntervalMinutes || 30;
    return getDaySlotStatuses(appointments, plannerDate, plannerEmployee, step, settings);
  }, [appointments, plannerDate, plannerEmployee, settings]);

  const plannerFreeGaps = useMemo(() => {
    const empApts = appointments.filter(
      (a) => a.date === plannerDate && a.employeeId === plannerEmployee.id
    );
    return computeFreeGapsForDay(empApts, plannerSchedule, 30);
  }, [appointments, plannerDate, plannerEmployee.id, plannerSchedule]);

  const todayFreeCount = useMemo(() => {
    const step = settings.slotIntervalMinutes || 30;
    return getDaySlotStatuses(appointments, todayISO, plannerEmployee, step, settings).filter(
      (s) => !s.conflict
    ).length;
  }, [appointments, todayISO, plannerEmployee, settings]);

  const plannerFreeCount = useMemo(
    () => plannerSlots.filter((s) => !s.conflict).length,
    [plannerSlots]
  );

  const plannerBusyCount = useMemo(
    () => plannerSlots.filter((s) => Boolean(s.conflict)).length,
    [plannerSlots]
  );

  const todaysAppointmentsAll = useMemo(() => {
    return appointments
      .filter((a) => a.date === todayISO)
      .sort((a, b) => timeToMinutes(a.startTime) - timeToMinutes(b.startTime));
  }, [appointments, todayISO]);

  const filteredAppointments = useMemo(() => {
    if (effectiveFilter === 'all') return todaysAppointmentsAll;
    return todaysAppointmentsAll.filter((a) => a.employeeId === effectiveFilter);
  }, [todaysAppointmentsAll, effectiveFilter]);

  const activeTodayCount = useMemo(
    () => filteredAppointments.filter((a) => isOccupyingSlot(a.status)).length,
    [filteredAppointments]
  );

  const nextClient = useMemo(() => {
    return findNextClientAppointment(appointments, todayISO, nowHHMM, effectiveFilter);
  }, [appointments, todayISO, nowHHMM, effectiveFilter]);

  const dueReminderAppointment = useMemo(() => {
    if (!settings.notificationsEnabled) return null;
    const nowMin = timeToMinutes(nowHHMM);
    const threshold = settings.reminderMinutesBefore || 60;
    return (
      filteredAppointments.find((apt) => {
        if (!isOccupyingSlot(apt.status)) return false;
        if (apt.reminderLog?.selectedChannel) return false;
        const diff = timeToMinutes(apt.startTime) - nowMin;
        return diff > 0 && diff <= threshold + 5;
      }) || null
    );
  }, [filteredAppointments, nowHHMM, settings.notificationsEnabled, settings.reminderMinutesBefore]);

  const nextReminderPreview = useMemo(
    () =>
      settings.notificationsEnabled
        ? getNextUpcomingReminderPreview(
            filteredAppointments,
            settings.reminderMinutesBefore || 60
          )
        : null,
    [filteredAppointments, settings.notificationsEnabled, settings.reminderMinutesBefore]
  );

  const remainingAppointments = useMemo(() => {
    return filteredAppointments
      .filter((a) => isActiveAppointment(a.status))
      .filter((a) => !nextClient || a.id !== nextClient.id);
  }, [filteredAppointments, nextClient]);

  const handleToggleHourlyReminder = async () => {
    if (togglingReminder) return;
    setTogglingReminder(true);
    const nextEnabled = !settings.notificationsEnabled;
    try {
      if (nextEnabled && isNotificationSupported() && getNotificationPermission() === 'default') {
        const perm = await requestNotificationPermission();
        if (perm === 'granted') {
          showSalonNotification(
            "D'Hair Studio – Podsjetnik uključen",
            'Obavijestit ćemo Vas 1 sat prije svakog termina da pošaljete poruku klijentici.'
          );
        }
      }
      await updateSettings({
        notificationsEnabled: nextEnabled,
        reminderMinutesBefore: 60,
      });
      onNotify(
        nextEnabled
          ? 'Obavijest 1 sat prije termina je uključena.'
          : 'Obavijest 1 sat prije termina je isključena.'
      );
    } catch {
      onNotify('Promjena postavke obavijesti nije uspjela.');
    } finally {
      setTogglingReminder(false);
    }
  };

  const handleConfirmAction = async () => {
    if (!confirmAction || processingAction) return;
    setProcessingAction(true);
    try {
      if (confirmAction.type === 'complete') {
        await updateAppointmentStatus(confirmAction.apt.id, 'zavrseno');
        onNotify(
          `Termin za ${confirmAction.apt.customerName} je završen. Satnica je sada slobodna.`
        );
      } else if (confirmAction.type === 'cancel') {
        await updateAppointmentStatus(confirmAction.apt.id, 'otkazano');
        onNotify(
          `Termin za ${confirmAction.apt.customerName} je uklonjen. Satnica je sada slobodna.`
        );
      } else {
        const res = await redeemCustomerLoyaltyReward(confirmAction.apt.id);
        onNotify(
          `Popust lojalnosti (-${res.discountPercent}%, ušteda ${formatBam(
            res.discountBam
          )}) je iskorišten! Preostalo bodova: ${res.remainingPoints}.`
        );
      }
      setConfirmAction(null);
    } catch (err) {
      onNotify(
        err instanceof Error ? err.message : 'Ažuriranje termina nije uspjelo. Pokušajte ponovo.'
      );
    } finally {
      setProcessingAction(false);
    }
  };

  const firstName = currentUser.name.split(' ')[0];

  return (
    <div className="space-y-6 pb-24 lg:pb-10">
      {/* 1. VEĆI HERO PREGLED + BRZO ZAKAZIVANJE NA VRHU */}
      <section className="rounded-3xl bg-gradient-to-br from-white via-[#FFFDFA] to-[#F7F1E4] border border-[#C59B43]/40 p-5 sm:p-7 shadow-[0_10px_32px_rgba(20,18,16,0.06)] space-y-5">
        <div className="flex flex-col lg:flex-row lg:items-center lg:justify-between gap-4">
          <div className="flex items-start sm:items-center gap-3.5 sm:gap-4 min-w-0">
            <div className="w-14 h-14 sm:w-20 sm:h-16 rounded-2xl bg-[#FAF8F4] border border-[#C59B43]/40 overflow-hidden shrink-0 flex items-center justify-center p-1.5">
              {!logoError ? (
                <img
                  src="/src/assets/images/dhair_refined_logo_1796822240493.jpg"
                  alt="D'Hair Studio logo"
                  referrerPolicy="no-referrer"
                  onError={() => setLogoError(true)}
                  className="w-full h-full object-contain"
                />
              ) : (
                <span className="font-display text-3xl font-semibold text-[#C59B43]">D</span>
              )}
            </div>
            <div className="min-w-0 flex-1">
              <p className="text-xs sm:text-sm text-[#6F675E] flex flex-wrap items-center gap-x-1.5 gap-y-0.5">
                <span className="text-[#7A5A1B] font-semibold">{formatLongDate(todayISO)}</span>
                <span aria-hidden="true">·</span>
                <span className="font-sans tabular-nums font-bold text-[#141210]">{nowHHMM}</span>
              </p>
              <h1 className="font-display text-[28px] sm:text-4xl font-semibold text-[#141210] leading-tight mt-0.5 break-words">
                Dobrodošla, {firstName}
              </h1>
              <p className="text-xs sm:text-sm text-[#6F675E] mt-1 flex flex-wrap items-center gap-x-1.5 gap-y-0.5">
                <span
                  className={
                    salonOpenState.open ? 'text-[#1F6B3D] font-semibold' : 'text-[#7A5A1B] font-semibold'
                  }
                >
                  {salonOpenState.detail}
                </span>
                <span aria-hidden="true">·</span>
                <span>{settings.salonName}</span>
              </p>
            </div>
          </div>

          <div className="flex flex-col sm:flex-row items-stretch sm:items-center gap-2.5 shrink-0">
            {employees.length > 1 && (
              <div className="flex items-center gap-2.5 bg-white rounded-2xl p-2 pr-3 border border-[#141210]/12 min-w-0 sm:max-w-[230px]">
                <img
                  src={currentUser.avatar}
                  alt={currentUser.name}
                  referrerPolicy="no-referrer"
                  className="w-9 h-9 rounded-xl object-cover shrink-0 bg-[#F7F1E4]"
                />
                <div className="min-w-0 flex-1">
                  <label htmlFor="active-staff-select" className="sr-only">
                    Aktivna frizerka
                  </label>
                  <select
                    id="active-staff-select"
                    value={currentUser.id}
                    onChange={(e) => setCurrentUserId(e.target.value)}
                    className="w-full bg-transparent text-xs sm:text-sm font-semibold text-[#141210] focus:outline-none cursor-pointer truncate"
                  >
                    {employees.map((emp) => (
                      <option key={emp.id} value={emp.id}>
                        {emp.name}
                      </option>
                    ))}
                  </select>
                  <p className="text-[11px] text-[#6F675E] truncate">{currentUser.title}</p>
                </div>
              </div>
            )}

            <button
              type="button"
              onClick={() =>
                onNewAppointment({
                  date: plannerDate,
                  employeeId: plannerEmployee?.id,
                })
              }
              className="min-h-[46px] px-5 rounded-2xl bg-[#141210] border border-[#C59B43]/55 text-[#FAF8F4] text-sm font-semibold hover:bg-[#29241F] active:scale-[0.99] transition-all flex items-center justify-center gap-2 whitespace-nowrap shrink-0 shadow-sm cursor-pointer"
            >
              <Plus className="w-4 h-4 text-[#E4C67D] shrink-0" />
              <span>Novi termin</span>
            </button>
          </div>
        </div>

        <div
          aria-label="Stanje dana"
          className="grid grid-cols-3 gap-2.5 sm:gap-4 pt-4 border-t border-[#C59B43]/25"
        >
          <div className="rounded-2xl bg-white border border-[#141210]/10 p-3 sm:p-4 text-center sm:text-left">
            <p className="text-xs font-medium text-[#6F675E]">Danas</p>
            <p className="mt-1 font-sans text-2xl sm:text-3xl font-bold tracking-tight text-[#141210] tabular-nums leading-none">
              {activeTodayCount}
            </p>
            <p className="mt-1 text-[11px] text-[#6F675E]">zakazano</p>
          </div>

          <div className="rounded-2xl bg-[#141210] border border-[#C59B43]/50 p-3 sm:p-4 text-center sm:text-left">
            <p className="text-xs font-medium text-[#E4C67D]">Sljedeći</p>
            <p className="mt-1 font-sans text-2xl sm:text-3xl font-bold tracking-tight text-white tabular-nums leading-none">
              {nextClient ? nextClient.startTime : '—'}
            </p>
            <p className="mt-1 text-[11px] text-[#DFBE6F]/85">
              {nextClient ? 'naredni' : 'nema'}
            </p>
          </div>

          <div className="rounded-2xl bg-[#F7F1E4] border border-[#DEC68E] p-3 sm:p-4 text-center sm:text-left">
            <p className="text-xs font-medium text-[#7A5A1B]">Slobodno</p>
            <p className="mt-1 font-sans text-2xl sm:text-3xl font-bold tracking-tight text-[#141210] tabular-nums leading-none">
              {todayFreeCount}
            </p>
            <p className="mt-1 text-[11px] text-[#7A5A1B]">termina</p>
          </div>
        </div>
      </section>

      {/* 2. ODMAH ISPOD HERO SEKCIJE: OVO SU SLJEDEĆI TERMINI */}
      <section aria-label="Ovo su sljedeći termini" className="space-y-3.5">
        <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-1">
          <div>
            <h2 className="font-display text-2xl sm:text-3xl font-semibold text-[#141210] leading-tight">
              Ovo su sljedeći termini
            </h2>
            <p className="text-xs sm:text-sm text-[#6F675E] mt-0.5">
              Današnji raspored · prevucite desno (Gotovo) ili lijevo (Otkaži)
            </p>
          </div>
        </div>

        {dueReminderAppointment && (
          <div className="rounded-2xl bg-[#F7F1E4] border border-[#C59B43]/45 p-3.5 flex flex-col sm:flex-row sm:items-center justify-between gap-2.5">
            <div className="min-w-0">
              <p className="text-xs font-semibold text-[#7A5A1B] tabular-nums">
                Termin za manje od 1 sat · {dueReminderAppointment.startTime}
              </p>
              <p className="text-xs sm:text-sm text-[#141210] break-words mt-0.5">
                {dueReminderAppointment.customerName} —{' '}
                {getAppointmentServicesLabel(dueReminderAppointment)}
              </p>
            </div>
            <button
              type="button"
              onClick={() => openReminderModalFor(dueReminderAppointment)}
              className="w-full sm:w-auto min-h-[44px] px-4 rounded-xl bg-[#141210] border border-[#C59B43]/50 text-[#E4C67D] text-xs sm:text-sm font-semibold hover:bg-[#29241F] flex items-center justify-center gap-1.5 whitespace-nowrap shrink-0 cursor-pointer"
            >
              <MessageCircle className="w-4 h-4 shrink-0" />
              <span>Pošalji poruku</span>
            </button>
          </div>
        )}

        {dataLoading ? (
          <div className="rounded-3xl bg-white border border-[#141210]/10 p-6 text-center">
            <p className="font-display text-xl font-semibold text-[#141210]">
              Učitavanje današnjih termina...
            </p>
          </div>
        ) : nextClient || remainingAppointments.length > 0 ? (
          <div className="space-y-3">
            {[...(nextClient ? [nextClient] : []), ...remainingAppointments].map((apt, idx) => {
              const isNext = Boolean(nextClient && idx === 0);
              const st = STATUS_META[apt.status];
              const endTime = minutesToTime(
                timeToMinutes(apt.startTime) + apt.durationMinutes
              );
              const finalAmt = getAppointmentFinalAmount(apt);
              const isFinished = apt.status === 'zavrseno';
              const loyalty = getLoyaltyInfo(apt);
              const isExpanded = expandedAptIds.includes(apt.id);

              return (
                <SwipeableAppointmentCard
                  key={apt.id}
                  enabled={!isFinished}
                  onSwipeRight={() => setConfirmAction({ type: 'complete', apt })}
                  onSwipeLeft={() => setConfirmAction({ type: 'cancel', apt })}
                >
                  <div
                    className={`rounded-3xl transition-colors ${
                      loyalty.rewardReady
                        ? 'bg-gradient-to-br from-[#FFFDF5] to-[#FAF1D6] border-2 border-[#C59B43] ring-2 ring-[#E4C67D]/30 shadow-[0_6px_20px_rgba(197,155,67,0.16)]'
                        : isNext
                        ? 'bg-white border border-[#C59B43]/45 shadow-[0_4px_18px_rgba(20,18,16,0.05)]'
                        : `border ${st.border} ${st.bg}`
                    }`}
                  >
                    {/* Always-visible Collapsed Header Row (Click to Expand / Collapse) */}
                    <button
                      type="button"
                      onClick={() => toggleAptExpanded(apt.id)}
                      aria-expanded={isExpanded}
                      className="w-full text-left p-4 sm:p-5 flex items-center justify-between gap-3 cursor-pointer"
                    >
                      <div className="min-w-0 flex-1 space-y-1">
                        <div className="flex flex-wrap items-center gap-x-2 gap-y-0.5 text-xs">
                          {isNext && (
                            <>
                              <span className="font-semibold text-[#7A5A1B]">
                                Sljedeća klijentica
                              </span>
                              <span aria-hidden="true" className="text-[#6F675E]">
                                ·
                              </span>
                            </>
                          )}
                          <span className={`font-semibold ${st.text}`}>{st.label}</span>
                          {loyalty.rewardReady && (
                            <>
                              <span aria-hidden="true" className="text-[#6F675E]">
                                ·
                              </span>
                              <span className="inline-flex items-center gap-1 font-bold text-[#7A5A1B]">
                                <Award className="w-3.5 h-3.5 shrink-0" />
                                Kvota lojalnosti (-{loyaltyDiscountPct}%)
                              </span>
                            </>
                          )}
                        </div>

                        <h3 className="font-display text-xl sm:text-2xl font-semibold text-[#141210] leading-snug break-words">
                          {apt.customerName}
                        </h3>

                        <p className="text-xs sm:text-sm text-[#4D463F] break-words leading-snug">
                          <span className="font-sans font-bold text-[#141210] tabular-nums">
                            {apt.startTime} – {endTime}
                          </span>
                          <span aria-hidden="true"> · </span>
                          <span className="font-medium text-[#141210]">
                            {getAppointmentServicesLabel(apt)}
                          </span>
                        </p>
                      </div>

                      <div className="flex items-center gap-2 shrink-0">
                        <span className="font-sans text-sm sm:text-base font-bold text-[#7A5A1B] tabular-nums">
                          {formatBam(finalAmt)}
                        </span>
                        <span className="w-9 h-9 rounded-xl bg-[#FAF8F4] border border-[#141210]/10 flex items-center justify-center text-[#4D463F]">
                          {isExpanded ? (
                            <ChevronUp className="w-4 h-4" />
                          ) : (
                            <ChevronDown className="w-4 h-4" />
                          )}
                        </span>
                      </div>
                    </button>

                    {/* Expanded Details & Actions */}
                    {isExpanded && (
                      <div
                        className="px-4 sm:px-5 pb-4 sm:pb-5 pt-3 border-t border-[#141210]/8 space-y-3.5"
                        onClick={(e) => e.stopPropagation()}
                      >
                        {loyalty.rewardReady && (
                          <div className="rounded-2xl bg-[#F5E4B3]/70 border border-[#C59B43]/60 p-3 flex flex-col sm:flex-row sm:items-center justify-between gap-2.5">
                            <div className="flex items-start gap-2.5 min-w-0">
                              <Award className="w-5 h-5 text-[#7A5A1B] shrink-0 mt-0.5" />
                              <div className="min-w-0">
                                <p className="text-xs sm:text-sm font-bold text-[#5E4410]">
                                  Ispunila kvotu lojalnosti ({loyalty.points}/{loyaltyThreshold} bod.) ·{' '}
                                  {loyaltyDiscountPct}% popusta
                                </p>
                                <p className="text-[11px] text-[#7A5A1B] mt-0.5">
                                  Iskoristite popust sada ili ostaje istaknuto i za naredne termine dok se
                                  ne iskoristi.
                                </p>
                              </div>
                            </div>
                            <button
                              type="button"
                              onClick={() => setConfirmAction({ type: 'redeem', apt })}
                              className="w-full sm:w-auto min-h-[40px] px-3.5 rounded-xl bg-[#B5892F] text-white text-xs font-semibold hover:bg-[#9A7222] whitespace-nowrap shrink-0 cursor-pointer"
                            >
                              Iskoristi popust (-{loyaltyDiscountPct}%)
                            </button>
                          </div>
                        )}

                        {loyalty.discountApplied && (
                          <div className="rounded-xl bg-[#F5E4B3]/50 border border-[#C59B43]/45 px-3 py-2 text-xs font-semibold text-[#5E4410] flex items-center gap-2">
                            <Award className="w-4 h-4 text-[#7A5A1B] shrink-0" />
                            <span>
                              Popust lojalnosti primijenjen (-{formatBam(apt.discountBam || 0)})
                            </span>
                          </div>
                        )}

                        <div className="rounded-2xl bg-[#FAF8F4] border border-[#141210]/10 p-3 text-xs sm:text-sm space-y-1.5">
                          <div className="flex items-start gap-2 min-w-0">
                            <Scissors className="w-4 h-4 text-[#B5892F] shrink-0 mt-0.5" />
                            <span className="font-medium text-[#141210] break-words">
                              {getAppointmentServicesLabel(apt)}
                            </span>
                          </div>
                          <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-[#4D463F]">
                            <span className="inline-flex items-center gap-1.5 tabular-nums">
                              <Clock className="w-3.5 h-3.5 text-[#C59B43] shrink-0" />
                              {formatDuration(apt.durationMinutes)}
                            </span>
                            <span aria-hidden="true">·</span>
                            <span className="inline-flex items-center gap-1.5">
                              <UserCheck className="w-3.5 h-3.5 text-[#6F675E] shrink-0" />
                              {apt.employeeName}
                            </span>
                          </div>
                        </div>

                        {apt.note && (
                          <p className="text-xs text-[#4D463F] bg-[#FAF8F4] rounded-xl px-3 py-2 border border-[#141210]/8 break-words">
                            <strong className="text-[#141210]">Napomena:</strong> {apt.note}
                          </p>
                        )}

                        {!isFinished && (
                          <div className="grid grid-cols-2 gap-2">
                            <button
                              type="button"
                              onClick={() => setConfirmAction({ type: 'complete', apt })}
                              className="min-h-[44px] px-3 rounded-xl bg-[#E9F5EE] border border-[#B7DFC5] text-xs sm:text-sm font-semibold text-[#1F6B3D] hover:bg-[#dcf0e4] flex items-center justify-center gap-1.5 whitespace-nowrap min-w-0 cursor-pointer"
                            >
                              <CheckCircle2 className="w-4 h-4 shrink-0" />
                              <span>Gotovo</span>
                            </button>

                            <button
                              type="button"
                              onClick={() => setConfirmAction({ type: 'cancel', apt })}
                              className="min-h-[44px] px-3 rounded-xl bg-[#F5F2ED] border border-[#141210]/20 text-xs sm:text-sm font-semibold text-[#141210] hover:bg-[#EAE5DC] flex items-center justify-center gap-1.5 whitespace-nowrap min-w-0 cursor-pointer"
                            >
                              <XCircle className="w-4 h-4 text-[#4D463F] shrink-0" />
                              <span>Otkaži</span>
                            </button>
                          </div>
                        )}

                        <div className="grid grid-cols-3 gap-2">
                          <a
                            href={`tel:${apt.customerPhone}`}
                            className="min-h-[44px] px-2 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-xs sm:text-sm font-semibold text-[#141210] hover:bg-[#F7F1E4] flex items-center justify-center gap-1.5 whitespace-nowrap min-w-0"
                          >
                            <Phone className="w-4 h-4 text-[#B5892F] shrink-0" />
                            <span>Pozovi</span>
                          </a>

                          <button
                            type="button"
                            onClick={() => openReminderModalFor(apt)}
                            className="min-h-[44px] px-2 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-xs sm:text-sm font-semibold text-[#141210] hover:bg-[#F7F1E4] flex items-center justify-center gap-1.5 whitespace-nowrap min-w-0 cursor-pointer"
                          >
                            <MessageCircle className="w-4 h-4 text-[#25D366] shrink-0" />
                            <span>Poruka</span>
                          </button>

                          <button
                            type="button"
                            onClick={() => onSelectAppointment(apt)}
                            className="min-h-[44px] px-2 rounded-xl bg-[#141210] border border-[#C59B43]/45 text-[#FAF8F4] text-xs sm:text-sm font-semibold hover:bg-[#29241F] flex items-center justify-center gap-1.5 whitespace-nowrap min-w-0 cursor-pointer"
                          >
                            <SlidersHorizontal className="w-4 h-4 text-[#E4C67D] shrink-0" />
                            <span>Detalji</span>
                          </button>
                        </div>

                        {!isFinished && (
                          <p className="text-[11px] text-center text-[#6F675E] sm:hidden">
                            Savjet: prevucite desno za Gotovo ili lijevo za Otkazivanje
                          </p>
                        )}
                      </div>
                    )}
                  </div>
                </SwipeableAppointmentCard>
              );
            })}
          </div>
        ) : (
          <div className="rounded-3xl bg-white border border-[#C59B43]/30 p-6 text-center space-y-3">
            <div className="w-11 h-11 rounded-2xl bg-[#141210] border border-[#C59B43]/45 text-[#E4C67D] flex items-center justify-center mx-auto">
              <Sparkles className="w-5 h-5" />
            </div>
            <h3 className="font-display text-xl sm:text-2xl font-semibold text-[#141210]">
              Nema više aktivnih termina za danas
            </h3>
            <p className="text-xs sm:text-sm text-[#6F675E]">
              Odaberite slobodno vrijeme u planeru ispod ili kliknite &ldquo;Novi termin&rdquo;.
            </p>
            {services.length === 0 && (
              <div className="pt-1 flex flex-col sm:flex-row items-stretch sm:items-center justify-center gap-2">
                <button
                  type="button"
                  onClick={() => void seedStarterSalon()}
                  className="min-h-[44px] px-4 rounded-xl bg-[#141210] border border-[#C59B43]/50 text-[#FAF8F4] text-xs sm:text-sm font-semibold whitespace-nowrap cursor-pointer"
                >
                  Učitaj početni cjenovnik
                </button>
                <button
                  type="button"
                  onClick={async () => {
                    await seedStarterSalon();
                    await seedSampleRecords();
                  }}
                  className="min-h-[44px] px-4 rounded-xl bg-[#F7F1E4] border border-[#DEC68E] text-[#141210] text-xs sm:text-sm font-semibold whitespace-nowrap cursor-pointer"
                >
                  Dodaj i probne termine
                </button>
              </div>
            )}
          </div>
        )}
      </section>

      {/* 3. ZAKAŽI NOVI TERMIN + ČIST PLANER SLOBODNIH TERMINA */}
      <section
        aria-label="Zakaži novi termin i planer"
        className="rounded-3xl bg-white border border-[#C59B43]/40 p-4 sm:p-6 shadow-[0_10px_28px_rgba(20,18,16,0.05)] space-y-4"
      >
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div className="min-w-0">
            <h2 className="font-display text-2xl font-semibold text-[#141210] leading-tight">
              Zakaži novi termin
            </h2>
            <p className="text-xs sm:text-sm text-[#6F675E] mt-0.5">
              Odaberite slobodno vrijeme u planeru ili kliknite dugme za unos
            </p>
          </div>

          <button
            type="button"
            onClick={() =>
              onNewAppointment({
                date: plannerDate,
                employeeId: plannerEmployee?.id,
              })
            }
            className="w-full sm:w-auto min-h-[48px] px-5 rounded-2xl bg-[#B5892F] text-white text-sm font-semibold hover:bg-[#9A7222] active:scale-[0.99] transition-all flex items-center justify-center gap-2 whitespace-nowrap shrink-0 shadow-sm cursor-pointer"
          >
            <Plus className="w-4 h-4 shrink-0" />
            <span>Zakaži novi termin</span>
          </button>
        </div>

        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2.5 pt-2 border-t border-[#141210]/8">
          <div className="grid grid-cols-3 sm:inline-flex gap-1 p-1 bg-[#FAF8F4] rounded-xl border border-[#141210]/10">
            <button
              type="button"
              onClick={() => setPlannerDate(todayISO)}
              className={`min-h-[42px] px-3 rounded-lg text-xs sm:text-sm font-semibold whitespace-nowrap transition-colors cursor-pointer ${
                plannerDate === todayISO
                  ? 'bg-[#141210] text-[#E4C67D]'
                  : 'text-[#6F675E] hover:text-[#141210]'
              }`}
            >
              Danas
            </button>
            <button
              type="button"
              onClick={() => setPlannerDate(tomorrowISO)}
              className={`min-h-[42px] px-3 rounded-lg text-xs sm:text-sm font-semibold whitespace-nowrap transition-colors cursor-pointer ${
                plannerDate === tomorrowISO
                  ? 'bg-[#141210] text-[#E4C67D]'
                  : 'text-[#6F675E] hover:text-[#141210]'
              }`}
            >
              Sutra
            </button>
            <button
              type="button"
              onClick={() => setPlannerDate(dayAfterISO)}
              className={`min-h-[42px] px-3 rounded-lg text-xs sm:text-sm font-semibold whitespace-nowrap transition-colors cursor-pointer ${
                plannerDate === dayAfterISO
                  ? 'bg-[#141210] text-[#E4C67D]'
                  : 'text-[#6F675E] hover:text-[#141210]'
              }`}
            >
              Prekosutra
            </button>
          </div>

          <div className="flex items-center gap-2 min-w-0">
            <CalendarDays className="w-4 h-4 text-[#C59B43] shrink-0" />
            <input
              type="date"
              aria-label="Odaberi datum planera"
              value={plannerDate}
              onChange={(e) => {
                if (e.target.value) setPlannerDate(e.target.value);
              }}
              className="flex-1 sm:flex-none min-h-[42px] px-3 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-xs sm:text-sm font-medium text-[#141210] tabular-nums focus:outline-none focus:border-[#C59B43]"
            />
          </div>
        </div>

        {isOwner && activeEmployees.length > 1 && (
          <div className="flex items-center gap-1.5 overflow-x-auto pb-0.5">
            <button
              type="button"
              onClick={() => setEmployeeFilter('all')}
              className={`min-h-[40px] px-3.5 rounded-xl text-xs font-semibold whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                employeeFilter === 'all'
                  ? 'bg-[#141210] text-[#E4C67D] border border-[#C59B43]/50'
                  : 'bg-[#FAF8F4] border border-[#141210]/10 text-[#6F675E]'
              }`}
            >
              Sve
            </button>
            {activeEmployees.map((emp) => (
              <button
                key={emp.id}
                type="button"
                onClick={() => setEmployeeFilter(emp.id)}
                className={`min-h-[40px] px-3.5 rounded-xl text-xs font-semibold whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                  employeeFilter === emp.id
                    ? 'bg-[#141210] text-[#E4C67D] border border-[#C59B43]/50'
                    : 'bg-[#FAF8F4] border border-[#141210]/10 text-[#6F675E]'
                }`}
              >
                {emp.name.split(' ')[0]}
              </button>
            ))}
          </div>
        )}

        {plannerSchedule.enabled && plannerFreeGaps.length > 0 && (
          <div className="space-y-1.5">
            <p className="text-xs font-medium text-[#6F675E]">Slobodni periodi za zakazivanje:</p>
            <div className="flex flex-wrap gap-1.5">
              {plannerFreeGaps.map((gap) => (
                <button
                  key={`${gap.startTime}-${gap.endTime}`}
                  type="button"
                  onClick={() =>
                    onNewAppointment({
                      date: plannerDate,
                      startTime: gap.startTime,
                      employeeId: plannerEmployee?.id,
                    })
                  }
                  className="min-h-[38px] px-3 rounded-xl bg-[#F7F1E4] border border-[#DEC68E] text-xs font-semibold text-[#7A5A1B] hover:bg-[#EFE4CC] tabular-nums transition-colors cursor-pointer"
                >
                  {gap.startTime}–{gap.endTime} ({formatDuration(gap.durationMinutes)})
                </button>
              ))}
            </div>
          </div>
        )}

        <div className="space-y-2.5">
          <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-[#6F675E]">
            <span>
              Planer: <strong className="text-[#141210]">{formatDateDMY(plannerDate)}</strong>
              {plannerSchedule.enabled && (
                <>
                  <span aria-hidden="true"> · </span>
                  <span className="tabular-nums">
                    {plannerSchedule.start}–{plannerSchedule.end}
                  </span>
                </>
              )}
              {activeEmployees.length > 1 && (
                <>
                  <span aria-hidden="true"> · </span>
                  <span>{plannerEmployee.name.split(' ')[0]}</span>
                </>
              )}
            </span>
            <span className="tabular-nums font-medium">
              {plannerSlots.length === 0
                ? 'Neradni dan'
                : `${plannerFreeCount} slobodno · ${plannerBusyCount} zauzeto`}
            </span>
          </div>

          {plannerSlots.length === 0 ? (
            <div className="rounded-2xl bg-[#FAF8F4] border border-[#141210]/10 p-4 text-center text-xs text-[#6F675E]">
              {DAY_NAMES_FULL[parseISODate(plannerDate).getDay()]} je neradni dan prema rasporedu.
              Svejedno možete zakazati ručno putem dugmeta iznad.
            </div>
          ) : (
            <div className="grid grid-cols-4 sm:grid-cols-6 lg:grid-cols-8 gap-1.5">
              {plannerSlots.map(({ time, conflict }) =>
                conflict ? (
                  <button
                    key={time}
                    type="button"
                    onClick={() => onSelectAppointment(conflict)}
                    title={`Zauzeto: ${conflict.customerName}`}
                    className="min-h-[46px] px-1 rounded-xl bg-[#141210] border border-[#C59B43]/55 text-xs font-semibold text-[#FAF8F4] hover:bg-[#29241F] tabular-nums flex flex-col items-center justify-center leading-tight cursor-pointer overflow-hidden"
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
                        date: plannerDate,
                        startTime: time,
                        employeeId: plannerEmployee?.id,
                      })
                    }
                    className="min-h-[46px] px-1 rounded-xl bg-white border border-[#141210]/12 text-xs font-semibold text-[#141210] hover:bg-[#F7F1E4] hover:border-[#C59B43] tabular-nums transition-colors flex items-center justify-center cursor-pointer"
                  >
                    {time}
                  </button>
                )
              )}
            </div>
          )}
        </div>
      </section>

      {/* 4. PODSJETNIK 1 SAT PRIJE TERMINA */}
      <section
        aria-label="Podsjetnik za slanje poruke"
        className="rounded-2xl bg-white border border-[#141210]/10 p-4"
      >
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div className="flex items-start gap-3 min-w-0">
            <div
              className={`w-10 h-10 rounded-xl flex items-center justify-center shrink-0 ${
                settings.notificationsEnabled
                  ? 'bg-[#141210] border border-[#C59B43]/50 text-[#E4C67D]'
                  : 'bg-[#FAF8F4] text-[#6F675E]'
              }`}
            >
              {settings.notificationsEnabled ? (
                <Bell className="w-5 h-5" />
              ) : (
                <BellOff className="w-5 h-5" />
              )}
            </div>
            <div className="min-w-0">
              <p className="text-sm font-semibold text-[#141210]">
                Podsjetnik 1 sat prije termina
              </p>
              <p className="text-xs text-[#6F675E] mt-0.5">
                {settings.notificationsEnabled
                  ? nextReminderPreview
                    ? `Sljedeći: ${nextReminderPreview}`
                    : 'Uključeno · Obavijestit ćemo Vas sat vremena prije termina za slanje poruke.'
                  : 'Isključeno · Uključite da Vas podsjetimo sat vremena prije dolaska klijentice.'}
              </p>
            </div>
          </div>

          <button
            type="button"
            disabled={togglingReminder}
            onClick={() => void handleToggleHourlyReminder()}
            className={`w-full sm:w-auto min-h-[44px] px-4 rounded-xl text-xs font-semibold whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
              settings.notificationsEnabled
                ? 'bg-[#F7F1E4] border border-[#DEC68E] text-[#7A5A1B] hover:bg-[#EFE4CC]'
                : 'bg-[#141210] border border-[#C59B43]/50 text-[#FAF8F4] hover:bg-[#29241F]'
            }`}
          >
            {settings.notificationsEnabled ? 'Uključeno' : 'Uključi podsjetnik'}
          </button>
        </div>
      </section>

      {/* Confirmation Dialog for Complete (Green), Cancel (Obsidian/Gold), or Redeem Loyalty (Gold) */}
      {confirmAction && (
        <div className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#141210]/55 backdrop-blur-xs p-0 sm:p-4">
          <div className="w-full sm:max-w-md bg-white rounded-t-3xl sm:rounded-3xl p-5 sm:p-6 shadow-2xl border border-[#C59B43]/35 space-y-4">
            <div className="flex items-start gap-3">
              <div
                className={`w-11 h-11 rounded-2xl flex items-center justify-center shrink-0 ${
                  confirmAction.type === 'complete'
                    ? 'bg-[#E9F5EE] text-[#1F6B3D]'
                    : confirmAction.type === 'redeem'
                    ? 'bg-[#F5E4B3] text-[#7A5A1B]'
                    : 'bg-[#141210] border border-[#C59B43]/50 text-[#E4C67D]'
                }`}
              >
                {confirmAction.type === 'complete' ? (
                  <CheckCircle2 className="w-6 h-6" />
                ) : confirmAction.type === 'redeem' ? (
                  <Award className="w-6 h-6" />
                ) : (
                  <XCircle className="w-6 h-6" />
                )}
              </div>
              <div className="min-w-0">
                <h3 className="font-display text-xl sm:text-2xl font-semibold text-[#141210] leading-tight">
                  {confirmAction.type === 'complete'
                    ? 'Da li ste završili sa terminom?'
                    : confirmAction.type === 'redeem'
                    ? `Iskoristiti popust lojalnosti (-${loyaltyDiscountPct}%)?`
                    : 'Da li želite ukloniti termin?'}
                </h3>
                <p className="mt-1.5 text-xs sm:text-sm text-[#4D463F]">
                  {confirmAction.type === 'complete'
                    ? `Klijentica ${confirmAction.apt.customerName} (${confirmAction.apt.startTime}) će biti označena kao završena i termin u planeru će se osloboditi.`
                    : confirmAction.type === 'redeem'
                    ? `Klijentici ${confirmAction.apt.customerName} će biti umanjena cijena za ${loyaltyDiscountPct}% i oduzeće se ${loyaltyThreshold} bodova lojalnosti. Ako odustanete, popust ostaje aktivan za sljedeći dolazak.`
                    : `Termin za ${confirmAction.apt.customerName} u ${confirmAction.apt.startTime} će biti otkazan i satnica će se odmah osloboditi.`}
                </p>
              </div>
            </div>

            <div className="flex items-center gap-2.5 pt-1">
              <button
                type="button"
                disabled={processingAction}
                onClick={() => setConfirmAction(null)}
                className="min-h-[46px] px-4 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm font-medium text-[#141210] hover:bg-[#F7F1E4] whitespace-nowrap shrink-0 cursor-pointer"
              >
                {confirmAction.type === 'redeem' ? 'Sačuvaj za kasnije' : 'Odustani'}
              </button>
              <button
                type="button"
                disabled={processingAction}
                onClick={() => void handleConfirmAction()}
                className={`flex-1 min-w-0 min-h-[46px] px-4 rounded-xl text-white text-sm font-semibold flex items-center justify-center gap-2 whitespace-nowrap disabled:opacity-60 cursor-pointer ${
                  confirmAction.type === 'complete'
                    ? 'bg-[#1F6B3D] hover:bg-[#185730]'
                    : confirmAction.type === 'redeem'
                    ? 'bg-[#B5892F] hover:bg-[#9A7222]'
                    : 'bg-[#141210] border border-[#C59B43]/50 text-[#FAF8F4] hover:bg-[#29241F]'
                }`}
              >
                <span className="truncate">
                  {processingAction
                    ? 'Čuvanje...'
                    : confirmAction.type === 'complete'
                    ? 'Da, završeno je'
                    : confirmAction.type === 'redeem'
                    ? 'Primijeni popust'
                    : 'Da, ukloni termin'}
                </span>
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
