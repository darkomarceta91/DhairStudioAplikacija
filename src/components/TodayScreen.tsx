import React, { useEffect, useMemo, useState } from 'react';
import {
  CheckCircle2,
  Clock,
  Edit3,
  MessageCircle,
  Phone,
  Play,
  Plus,
  Scissors,
  Sparkles,
  UserCheck,
  UserRound,
} from 'lucide-react';
import { useSalon } from '../context/SalonContext';
import { Appointment, PAYMENT_STATUS_META, STATUS_META } from '../types/salon';
import {
  computeFreeGapsForDay,
  findNextClientAppointment,
  formatBam,
  formatDuration,
  formatLongDate,
  getAppointmentFinalAmount,
  getAppointmentPaidAmount,
  getAppointmentPaymentStatus,
  getAppointmentServicesLabel,
  getCurrentTimeHHMM,
  getEffectiveSchedule,
  getTodayISO,
  isActiveAppointment,
  isSalonOpenNow,
  minutesToTime,
  timeToMinutes,
} from '../utils/formatters';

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

type TimelineItem =
  | { kind: 'appointment'; sortMin: number; apt: Appointment }
  | {
      kind: 'gap';
      sortMin: number;
      startTime: string;
      endTime: string;
      durationMinutes: number;
    };

export const TodayScreen: React.FC<TodayScreenProps> = ({
  onNewAppointment,
  onSelectAppointment,
  onEditAppointment,
  onOpenCustomer,
  onCompleteAndCheckout,
  onNotify,
}) => {
  const {
    appointments,
    employees,
    currentUser,
    setCurrentUserId,
    settings,
    dataLoading,
    startTreatment,
    openReminderModalFor,
    seedStarterSalon,
    seedSampleRecords,
    services,
  } = useSalon();

  const isOwner = currentUser.role === 'owner';
  const [employeeFilter, setEmployeeFilter] = useState<string>('all');
  const [logoError, setLogoError] = useState(false);
  const [nowHHMM, setNowHHMM] = useState<string>(getCurrentTimeHHMM());
  const [startingId, setStartingId] = useState<string | null>(null);

  // Keep live clock ticking every 15 seconds for 24h display & elapsed treatment timers
  useEffect(() => {
    const id = window.setInterval(() => {
      setNowHHMM(getCurrentTimeHHMM());
    }, 15000);
    return () => window.clearInterval(id);
  }, []);

  // Stylists see their own schedule; owner can switch between all or specific staff
  const effectiveFilter = isOwner ? employeeFilter : currentUser.id;

  const todayISO = getTodayISO();
  const activeEmployees = useMemo(() => employees.filter((e) => e.active), [employees]);
  const salonOpenState = useMemo(() => isSalonOpenNow(settings), [settings, nowHHMM]);

  const todaysAppointmentsAll = useMemo(() => {
    return appointments
      .filter((a) => a.date === todayISO)
      .sort((a, b) => timeToMinutes(a.startTime) - timeToMinutes(b.startTime));
  }, [appointments, todayISO]);

  const filteredAppointments = useMemo(() => {
    if (effectiveFilter === 'all') return todaysAppointmentsAll;
    return todaysAppointmentsAll.filter((a) => a.employeeId === effectiveFilter);
  }, [todaysAppointmentsAll, effectiveFilter]);

  const summary = useMemo(() => {
    const activeToday = filteredAppointments.filter((a) => isActiveAppointment(a.status));
    const completedToday = filteredAppointments.filter((a) => a.status === 'zavrseno');
    const inProgressToday = filteredAppointments.filter((a) => a.status === 'u_toku');
    const realizedRevenue = activeToday.reduce(
      (sum, a) => sum + getAppointmentPaidAmount(a),
      0
    );

    return {
      total: activeToday.length,
      completed: completedToday.length,
      inProgress: inProgressToday.length,
      realizedRevenue,
    };
  }, [filteredAppointments]);

  const nextClient = useMemo(() => {
    return findNextClientAppointment(appointments, todayISO, nowHHMM, effectiveFilter);
  }, [appointments, todayISO, nowHHMM, effectiveFilter]);

  const timelineItems = useMemo(() => {
    const selectedEmp =
      effectiveFilter === 'all'
        ? undefined
        : activeEmployees.find((e) => e.id === effectiveFilter);
    const schedule = getEffectiveSchedule(todayISO, settings, selectedEmp);
    const gaps = computeFreeGapsForDay(filteredAppointments, schedule, 30);

    const remainingAppointments = nextClient
      ? filteredAppointments.filter((a) => a.id !== nextClient.id)
      : filteredAppointments;

    const items: TimelineItem[] = [
      ...remainingAppointments.map((apt) => ({
        kind: 'appointment' as const,
        sortMin: timeToMinutes(apt.startTime),
        apt,
      })),
      ...gaps.map((g) => ({
        kind: 'gap' as const,
        sortMin: timeToMinutes(g.startTime),
        ...g,
      })),
    ];

    return items.sort((a, b) => a.sortMin - b.sortMin);
  }, [filteredAppointments, effectiveFilter, activeEmployees, todayISO, settings, nextClient]);

  const handleStartTreatment = async (apt: Appointment) => {
    if (startingId) return;
    setStartingId(apt.id);
    try {
      await startTreatment(apt.id);
      onNotify(`Tretman za ${apt.customerName} je započet.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Pokretanje tretmana nije uspjelo.');
    } finally {
      setStartingId(null);
    }
  };

  const firstName = currentUser.name.split(' ')[0];

  const getElapsedMinutes = (apt: Appointment): number | null => {
    if (apt.status !== 'u_toku') return null;
    if (apt.actualStartTimestamp) {
      return Math.max(0, Math.floor((Date.now() - apt.actualStartTimestamp) / 60000));
    }
    if (apt.actualStartTime) {
      return Math.max(0, timeToMinutes(nowHHMM) - timeToMinutes(apt.actualStartTime));
    }
    return null;
  };

  return (
    <div className="space-y-6 pb-24 lg:pb-10">
      {/* Luxury Salon Header Card */}
      <section className="rounded-3xl bg-white border border-[#221F1D]/8 p-5 sm:p-6 shadow-[0_4px_24px_rgba(34,31,29,0.03)]">
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
          <div className="flex items-center gap-4">
            <div className="w-20 h-16 sm:w-24 sm:h-16 rounded-2xl bg-[#FAF7F2] border border-[#B5915B]/25 overflow-hidden shrink-0 flex items-center justify-center p-1">
              {!logoError ? (
                <img
                  src="/src/assets/images/dhair_refined_logo_1796822240493.jpg"
                  alt="D'Hair Studio logo"
                  referrerPolicy="no-referrer"
                  onError={() => setLogoError(true)}
                  className="w-full h-full object-contain"
                />
              ) : (
                <span className="font-display text-2xl font-semibold text-[#B5915B]">D</span>
              )}
            </div>
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2 text-xs font-medium">
                <span className="text-[#B5915B] tracking-wide">
                  {formatLongDate(todayISO)} · <strong className="tabular-nums">{nowHHMM}</strong>
                </span>
                <span
                  className={`inline-flex items-center gap-1.5 px-2 py-0.5 rounded-lg text-[11px] font-semibold ${
                    salonOpenState.open
                      ? 'bg-[#E9F5EE] text-[#1F6B3D]'
                      : 'bg-[#FBEAEA] text-[#9E2F2F]'
                  }`}
                >
                  <span
                    className={`w-1.5 h-1.5 rounded-full ${
                      salonOpenState.open ? 'bg-[#1F6B3D]' : 'bg-[#C24B4B]'
                    }`}
                  />
                  {salonOpenState.detail}
                </span>
              </div>
              <h1 className="font-display text-2xl sm:text-3xl font-semibold text-[#221F1D] leading-tight mt-0.5">
                Dobrodošla, {firstName}
              </h1>
              <p className="text-sm text-[#6E655F] truncate">
                {settings.salonName} · {settings.city}
              </p>
            </div>
          </div>

          {/* Active User Badge / Switcher */}
          <div className="flex items-center gap-3 self-start sm:self-center bg-[#FAF7F2] rounded-2xl p-2 pr-3 border border-[#221F1D]/8">
            <img
              src={currentUser.avatar}
              alt={currentUser.name}
              referrerPolicy="no-referrer"
              className="w-10 h-10 rounded-xl object-cover shrink-0 bg-[#F3EDE3]"
            />
            <div className="min-w-0">
              {employees.length > 1 ? (
                <>
                  <label htmlFor="active-staff-select" className="sr-only">
                    Aktivna frizerka
                  </label>
                  <select
                    id="active-staff-select"
                    value={currentUser.id}
                    onChange={(e) => setCurrentUserId(e.target.value)}
                    className="bg-transparent text-sm font-semibold text-[#221F1D] focus:outline-none cursor-pointer pr-1"
                  >
                    {employees.map((emp) => (
                      <option key={emp.id} value={emp.id}>
                        {emp.name} ({emp.role === 'owner' ? 'Vlasnica' : 'Zaposlena'})
                      </option>
                    ))}
                  </select>
                </>
              ) : (
                <p className="text-sm font-semibold text-[#221F1D] truncate">
                  {currentUser.name} (Vlasnica)
                </p>
              )}
              <p className="text-xs text-[#6E655F] truncate">{currentUser.title}</p>
            </div>
          </div>
        </div>
      </section>

      {/* 4 Summary Metrics */}
      <section className="grid grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4">
        <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-4">
          <p className="text-xs text-[#6E655F] font-medium">Ukupno termina</p>
          <p className="mt-1.5 font-display text-3xl font-semibold text-[#221F1D] tabular-nums">
            {summary.total}
          </p>
          <p className="mt-1 text-xs text-[#6E655F]">Aktivnih za danas</p>
        </div>

        <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-4">
          <p className="text-xs text-[#6E655F] font-medium">Završeni termini</p>
          <p className="mt-1.5 font-display text-3xl font-semibold text-[#221F1D] tabular-nums">
            {summary.completed}
          </p>
          <p className="mt-1 text-xs text-[#6E655F]">Uspješno završeno</p>
        </div>

        <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-4">
          <p className="text-xs text-[#6E655F] font-medium">Tretmani u toku</p>
          <p className="mt-1.5 font-display text-3xl font-semibold text-[#C4797F] tabular-nums">
            {summary.inProgress}
          </p>
          <p className="mt-1 text-xs text-[#6E655F]">Trenutno u stolici</p>
        </div>

        <div className="rounded-2xl bg-[#F3EDE3] border border-[#B5915B]/20 p-4">
          <p className="text-xs text-[#6E655F] font-medium">Današnji ostvareni promet</p>
          <p className="mt-1.5 font-display text-3xl font-semibold text-[#221F1D] tabular-nums">
            {formatBam(summary.realizedRevenue)}
          </p>
          <p className="mt-1 text-xs text-[#7D5B22]">Naplaćeno danas</p>
        </div>
      </section>

      {/* Owner Staff Filter + Quick Book Button */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        {isOwner && activeEmployees.length > 1 ? (
          <div className="flex items-center gap-1.5 overflow-x-auto pb-1 sm:pb-0">
            <button
              type="button"
              onClick={() => setEmployeeFilter('all')}
              className={`min-h-[42px] px-4 rounded-xl text-sm font-medium whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                employeeFilter === 'all'
                  ? 'bg-[#221F1D] text-white'
                  : 'bg-white border border-[#221F1D]/10 text-[#6E655F] hover:text-[#221F1D]'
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
                    ? 'bg-[#221F1D] text-white'
                    : 'bg-white border border-[#221F1D]/10 text-[#6E655F] hover:text-[#221F1D]'
                }`}
              >
                {emp.name.split(' ')[0]}
              </button>
            ))}
          </div>
        ) : (
          <p className="text-xs font-medium text-[#6E655F]">
            {isOwner
              ? 'Pregled termina salona'
              : `Prikazani su Vaši termini (${currentUser.name})`}
          </p>
        )}

        <button
          type="button"
          onClick={() =>
            onNewAppointment({
              date: todayISO,
              employeeId: effectiveFilter !== 'all' ? effectiveFilter : undefined,
            })
          }
          className="min-h-[44px] px-5 rounded-xl bg-[#C4797F] text-white text-sm font-semibold hover:bg-[#b56a70] flex items-center justify-center gap-2 whitespace-nowrap shrink-0 cursor-pointer"
        >
          <Plus className="w-4 h-4" />
          Zakaži novi termin
        </button>
      </div>

      {/* HERO CARD: SLJEDEĆA KLIJENTICA */}
      <section aria-label="Sljedeća klijentica">
        {dataLoading ? (
          <div className="rounded-3xl bg-white border border-[#221F1D]/8 p-8 text-center">
            <p className="font-display text-xl font-semibold text-[#221F1D]">
              Učitavanje današnjih termina...
            </p>
          </div>
        ) : nextClient ? (
          (() => {
            const st = STATUS_META[nextClient.status];
            const endTime = minutesToTime(
              timeToMinutes(nextClient.startTime) + nextClient.durationMinutes
            );
            const elapsed = getElapsedMinutes(nextClient);
            const finalAmt = getAppointmentFinalAmount(nextClient);

            return (
              <div className="rounded-3xl bg-white border-2 border-[#C4797F]/45 p-5 sm:p-6 shadow-[0_10px_30px_rgba(196,121,127,0.10)] space-y-5">
                <div className="flex flex-col sm:flex-row sm:items-start justify-between gap-3">
                  <div className="space-y-1 min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="text-xs font-semibold uppercase tracking-wider text-[#C4797F]">
                        {nextClient.status === 'u_toku'
                          ? 'Trenutno u tretmanu'
                          : 'Sljedeća klijentica'}
                      </span>
                      <span
                        className={`inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-lg text-xs font-semibold ${st.bg} ${st.text}`}
                      >
                        <span className={`w-2 h-2 rounded-full ${st.dot}`} />
                        {st.label}
                      </span>
                      {elapsed !== null && (
                        <span className="text-xs font-semibold text-[#7D5B22] bg-[#F7F1E4] px-2.5 py-0.5 rounded-lg tabular-nums">
                          Traje {elapsed} min · planirani kraj {endTime}
                        </span>
                      )}
                      {nextClient.delayMinutes && nextClient.delayMinutes > 0 && (
                        <span className="text-xs font-semibold text-[#9C5314] bg-[#FDF1E4] px-2.5 py-0.5 rounded-lg tabular-nums">
                          Kašnjenje +{nextClient.delayMinutes} min
                        </span>
                      )}
                    </div>

                    <h2 className="font-display text-2xl sm:text-3xl font-semibold text-[#221F1D] truncate">
                      {nextClient.customerName}
                    </h2>
                  </div>

                  <div className="flex sm:flex-col items-baseline sm:items-end justify-between border-t sm:border-t-0 border-[#221F1D]/8 pt-2 sm:pt-0 shrink-0">
                    <span className="font-display text-2xl sm:text-3xl font-bold text-[#221F1D] tabular-nums">
                      {nextClient.startTime} – {endTime}
                    </span>
                    <span className="text-base sm:text-lg font-bold text-[#B5915B] tabular-nums">
                      {formatBam(finalAmt)}
                    </span>
                  </div>
                </div>

                {/* Details Grid */}
                <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5 rounded-2xl bg-[#FAF7F2] border border-[#221F1D]/8 p-3.5 text-sm">
                  <div className="flex items-center gap-2 min-w-0">
                    <Scissors className="w-4 h-4 text-[#C4797F] shrink-0" />
                    <span className="font-medium text-[#221F1D] truncate">
                      {getAppointmentServicesLabel(nextClient)}
                    </span>
                  </div>
                  <div className="flex items-center gap-2 text-[#57514C]">
                    <Clock className="w-4 h-4 text-[#B5915B] shrink-0" />
                    <span className="tabular-nums">
                      Trajanje: {formatDuration(nextClient.durationMinutes)}
                    </span>
                  </div>
                  <div className="flex items-center gap-2 text-[#57514C]">
                    <UserCheck className="w-4 h-4 text-[#6E655F] shrink-0" />
                    <span className="truncate">Zaposlena: {nextClient.employeeName}</span>
                  </div>
                </div>

                {nextClient.note && (
                  <p className="text-xs sm:text-sm text-[#57514C] bg-[#FAF7F2] rounded-xl px-3.5 py-2 border border-[#221F1D]/6">
                    <strong className="text-[#221F1D]">Napomena:</strong> {nextClient.note}
                  </p>
                )}

                {/* 6 Explicit Actions */}
                <div className="grid grid-cols-2 sm:grid-cols-3 gap-2.5 pt-1">
                  <button
                    type="button"
                    onClick={() => onOpenCustomer(nextClient.customerId)}
                    className="min-h-[44px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs sm:text-sm font-semibold text-[#221F1D] hover:bg-[#F3EDE3] flex items-center justify-center gap-1.5 cursor-pointer"
                  >
                    <UserRound className="w-4 h-4 text-[#B5915B]" />
                    Otvori karton
                  </button>

                  <a
                    href={`tel:${nextClient.customerPhone}`}
                    className="min-h-[44px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs sm:text-sm font-semibold text-[#221F1D] hover:bg-[#F3EDE3] flex items-center justify-center gap-1.5"
                  >
                    <Phone className="w-4 h-4 text-[#C4797F]" />
                    Pozovi klijenticu
                  </a>

                  <button
                    type="button"
                    onClick={() => openReminderModalFor(nextClient)}
                    className="min-h-[44px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs sm:text-sm font-semibold text-[#221F1D] hover:bg-[#F3EDE3] flex items-center justify-center gap-1.5 cursor-pointer"
                  >
                    <MessageCircle className="w-4 h-4 text-[#25D366]" />
                    Pošalji poruku
                  </button>

                  <button
                    type="button"
                    onClick={() => onEditAppointment(nextClient)}
                    className="min-h-[44px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs sm:text-sm font-semibold text-[#221F1D] hover:bg-[#F3EDE3] flex items-center justify-center gap-1.5 cursor-pointer"
                  >
                    <Edit3 className="w-4 h-4 text-[#6E655F]" />
                    Izmijeni termin
                  </button>

                  {nextClient.status !== 'u_toku' ? (
                    <button
                      type="button"
                      disabled={startingId === nextClient.id}
                      onClick={() => void handleStartTreatment(nextClient)}
                      className="min-h-[44px] px-3 rounded-xl bg-[#F3EDE3] border border-[#B5915B]/35 text-xs sm:text-sm font-semibold text-[#7D5B22] hover:bg-[#EAE1D3] disabled:opacity-60 flex items-center justify-center gap-1.5 cursor-pointer"
                    >
                      <Play className="w-4 h-4" />
                      Započni tretman
                    </button>
                  ) : (
                    <button
                      type="button"
                      onClick={() => onSelectAppointment(nextClient)}
                      className="min-h-[44px] px-3 rounded-xl bg-[#F7F1E4] border border-[#E6D7BA] text-xs sm:text-sm font-semibold text-[#7D5B22] flex items-center justify-center gap-1.5 cursor-pointer"
                    >
                      <Clock className="w-4 h-4" />
                      Detalji tretmana
                    </button>
                  )}

                  <button
                    type="button"
                    onClick={() => onCompleteAndCheckout(nextClient)}
                    className="min-h-[44px] px-3 rounded-xl bg-[#221F1D] text-white text-xs sm:text-sm font-semibold hover:bg-[#383330] flex items-center justify-center gap-1.5 cursor-pointer"
                  >
                    <CheckCircle2 className="w-4 h-4 text-[#EBCAD0]" />
                    Završi i naplati
                  </button>
                </div>
              </div>
            );
          })()
        ) : (
          <div className="rounded-3xl bg-white border border-[#221F1D]/8 p-7 text-center space-y-3">
            <div className="w-12 h-12 rounded-2xl bg-[#F9EBEC] text-[#C4797F] flex items-center justify-center mx-auto">
              <Sparkles className="w-6 h-6" />
            </div>
            <h2 className="font-display text-2xl font-semibold text-[#221F1D]">
              Nema više zakazanih termina za danas.
            </h2>
            <p className="text-sm text-[#6E655F]">
              Svi današnji aktivni termini su završeni ili raspored još nije popunjen.
            </p>
            <div className="pt-1 flex flex-wrap items-center justify-center gap-2.5">
              <button
                type="button"
                onClick={() =>
                  onNewAppointment({
                    date: todayISO,
                    employeeId: effectiveFilter !== 'all' ? effectiveFilter : undefined,
                  })
                }
                className="min-h-[44px] px-5 rounded-xl bg-[#C4797F] text-white text-sm font-semibold hover:bg-[#b56a70] transition-colors flex items-center gap-1.5 cursor-pointer"
              >
                <Plus className="w-4 h-4" />
                Zakaži novi termin
              </button>
              {services.length === 0 && (
                <>
                  <button
                    type="button"
                    onClick={() => void seedStarterSalon()}
                    className="min-h-[44px] px-4 rounded-xl bg-[#221F1D] text-white text-sm font-medium cursor-pointer"
                  >
                    Učitaj početni cjenovnik
                  </button>
                  <button
                    type="button"
                    onClick={async () => {
                      await seedStarterSalon();
                      await seedSampleRecords();
                    }}
                    className="min-h-[44px] px-4 rounded-xl bg-[#F3EDE3] border border-[#B5915B]/30 text-[#221F1D] text-sm font-medium cursor-pointer"
                  >
                    Dodaj i probne termine
                  </button>
                </>
              )}
            </div>
          </div>
        )}
      </section>

      {/* Remaining Daily Timeline */}
      <section className="space-y-3">
        <div>
          <h2 className="font-display text-2xl font-semibold text-[#221F1D]">
            Ostali današnji termini i slobodni blokovi
          </h2>
          <p className="text-sm text-[#6E655F]">
            Dodirnite termin za naplatu, pomjeranje, poruku ili unos formula bojenja
          </p>
        </div>

        {!dataLoading && timelineItems.length === 0 ? (
          <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-5 text-center text-sm text-[#6E655F]">
            Nema dodatnih termina ili slobodnih blokova za prikaz.
          </div>
        ) : (
          <div className="space-y-3">
            {timelineItems.map((item, idx) => {
              if (item.kind === 'gap') {
                return (
                  <div
                    key={`gap-${item.startTime}-${idx}`}
                    className="rounded-2xl border border-dashed border-[#B5915B]/45 bg-[#FAF7F2]/80 px-4 py-3 flex items-center justify-between gap-3"
                  >
                    <div className="flex items-center gap-3 min-w-0">
                      <span className="text-sm font-semibold text-[#7D5B22] tabular-nums whitespace-nowrap">
                        {item.startTime} – {item.endTime}
                      </span>
                      <span className="text-sm text-[#6E655F] truncate">
                        Slobodan termin · {formatDuration(item.durationMinutes)}
                      </span>
                    </div>
                    <button
                      type="button"
                      onClick={() =>
                        onNewAppointment({
                          date: todayISO,
                          startTime: item.startTime,
                          employeeId: effectiveFilter !== 'all' ? effectiveFilter : undefined,
                        })
                      }
                      className="min-h-[40px] px-3.5 rounded-xl bg-white border border-[#221F1D]/10 text-xs font-semibold text-[#221F1D] hover:bg-[#F3EDE3] transition-colors whitespace-nowrap shrink-0 flex items-center gap-1.5 cursor-pointer"
                    >
                      <Plus className="w-3.5 h-3.5 text-[#C4797F]" />
                      Zakaži
                    </button>
                  </div>
                );
              }

              const { apt } = item;
              const statusStyle = STATUS_META[apt.status];
              const payStatus = getAppointmentPaymentStatus(apt);
              const payMeta = PAYMENT_STATUS_META[payStatus];
              const endTime = minutesToTime(
                timeToMinutes(apt.startTime) + apt.durationMinutes
              );
              const finalAmt = getAppointmentFinalAmount(apt);

              return (
                <button
                  key={apt.id}
                  type="button"
                  onClick={() => onSelectAppointment(apt)}
                  className={`w-full text-left rounded-2xl border ${statusStyle.border} ${statusStyle.bg} p-4 sm:p-5 transition-transform active:scale-[0.99] hover:shadow-sm cursor-pointer`}
                >
                  <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                    <div className="flex items-start gap-4 min-w-0">
                      <div className="shrink-0 pt-0.5">
                        <p className="text-base sm:text-lg font-bold text-[#221F1D] tabular-nums leading-none">
                          {apt.startTime}
                        </p>
                        <p className="mt-1 text-xs text-[#6E655F] tabular-nums">
                          do {endTime}
                        </p>
                      </div>

                      <div className="min-w-0 flex-1">
                        <div className="flex items-center gap-2 flex-wrap">
                          <h3 className="text-base sm:text-lg font-semibold text-[#221F1D] truncate">
                            {apt.customerName}
                          </h3>
                          <span
                            className={`inline-flex items-center gap-1.5 text-xs font-semibold ${statusStyle.text}`}
                          >
                            <span className={`w-2 h-2 rounded-full ${statusStyle.dot}`} />
                            {statusStyle.label}
                          </span>
                          {apt.status === 'zavrseno' && (
                            <span
                              className={`inline-flex items-center px-2 py-0.5 rounded-lg text-[11px] font-semibold border ${payMeta.bg} ${payMeta.text} ${payMeta.border}`}
                            >
                              {payMeta.label}
                            </span>
                          )}
                        </div>

                        <div className="mt-1.5 flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-[#57514C]">
                          <span className="inline-flex items-center gap-1.5 font-medium text-[#221F1D]">
                            <Scissors className="w-3.5 h-3.5 text-[#B5915B]" />
                            {getAppointmentServicesLabel(apt)}
                          </span>
                          <span aria-hidden="true">·</span>
                          <span className="inline-flex items-center gap-1.5">
                            <UserCheck className="w-3.5 h-3.5 text-[#6E655F]" />
                            {apt.employeeName}
                          </span>
                          <span aria-hidden="true">·</span>
                          <span className="inline-flex items-center gap-1 tabular-nums">
                            <Clock className="w-3.5 h-3.5 text-[#6E655F]" />
                            {formatDuration(apt.durationMinutes)}
                          </span>
                        </div>

                        {apt.note && (
                          <p className="mt-1.5 text-xs text-[#6E655F] line-clamp-1">
                            {apt.note}
                          </p>
                        )}
                      </div>
                    </div>

                    <div className="flex sm:flex-col items-center sm:items-end justify-between border-t sm:border-t-0 border-[#221F1D]/8 pt-2.5 sm:pt-0 shrink-0">
                      <span className="text-xs text-[#6E655F] sm:hidden">Cijena</span>
                      <span className="text-lg font-bold text-[#221F1D] tabular-nums">
                        {formatBam(finalAmt)}
                      </span>
                      {(apt.treatmentFormulas?.[0]?.colorCode ||
                        apt.treatmentDetails?.colorCode) && (
                        <span className="hidden sm:inline-block mt-1 text-xs text-[#7D5B22]">
                          Formula:{' '}
                          {apt.treatmentFormulas?.[0]?.colorCode ||
                            apt.treatmentDetails?.colorCode}
                        </span>
                      )}
                    </div>
                  </div>
                </button>
              );
            })}
          </div>
        )}
      </section>
    </div>
  );
};
