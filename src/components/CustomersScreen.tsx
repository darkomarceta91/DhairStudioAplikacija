import React, { useMemo, useState } from 'react';
import {
  ArrowLeft,
  Award,
  Cake,
  Calendar,
  ChevronRight,
  Edit3,
  MessageCircle,
  Palette,
  Phone,
  Plus,
  Search,
  UserPlus,
  X,
} from 'lucide-react';
import { useSalon } from '../context/SalonContext';
import { DEFAULT_LOYALTY_SETTINGS } from '../data/seedData';
import { Customer, PAYMENT_STATUS_META, STATUS_META, TreatmentDetails } from '../types/salon';
import {
  addDaysISO,
  formatBam,
  formatDateDMY,
  getAppointmentFinalAmount,
  getAppointmentPaidAmount,
  getAppointmentPaymentStatus,
  getAppointmentServicesLabel,
  getTodayISO,
  isActiveAppointment,
} from '../utils/formatters';
import { ReminderSendModal } from './ReminderSendModal';

interface CustomersScreenProps {
  selectedCustomerId: string | null;
  onSelectCustomer: (id: string | null) => void;
  onNewAppointmentForCustomer: (customer: Customer, suggestedDate?: string) => void;
  onNotify: (msg: string) => void;
}

export const CustomersScreen: React.FC<CustomersScreenProps> = ({
  selectedCustomerId,
  onSelectCustomer,
  onNewAppointmentForCustomer,
  onNotify,
}) => {
  const {
    customers,
    appointments,
    services,
    settings,
    currentUser,
    addCustomer,
    updateCustomer,
    adjustCustomerLoyaltyPoints,
    findCustomerByPhone,
  } = useSalon();

  const isOwner = currentUser.role === 'owner';
  const loyaltyCfg = settings.loyaltySettings || DEFAULT_LOYALTY_SETTINGS;

  const [search, setSearch] = useState('');
  const [showNewModal, setShowNewModal] = useState(false);
  const [newFirst, setNewFirst] = useState('');
  const [newLast, setNewLast] = useState('');
  const [newPhone, setNewPhone] = useState('');
  const [newPreferences, setNewPreferences] = useState('');
  const [newBirthDate, setNewBirthDate] = useState('');
  const [newNotes, setNewNotes] = useState('');

  const [editingProfile, setEditingProfile] = useState(false);
  const [editFirst, setEditFirst] = useState('');
  const [editLast, setEditLast] = useState('');
  const [editPhone, setEditPhone] = useState('');
  const [editPreferences, setEditPreferences] = useState('');
  const [editBirthDate, setEditBirthDate] = useState('');
  const [editNotes, setEditNotes] = useState('');

  // Loyalty manual adjustment state (owner only)
  const [showLoyaltyAdjust, setShowLoyaltyAdjust] = useState(false);
  const [loyaltyDelta, setLoyaltyDelta] = useState('10');
  const [loyaltyReason, setLoyaltyReason] = useState('');

  // Messaging modal state for customer card
  const [messagingCustomer, setMessagingCustomer] = useState<Customer | null>(null);

  const customerStatsMap = useMemo(() => {
    const map = new Map<
      string,
      { visits: number; totalSpent: number; lastVisitDate: string | null }
    >();
    for (const apt of appointments) {
      if (!isActiveAppointment(apt.status)) continue;
      const cur = map.get(apt.customerId) || {
        visits: 0,
        totalSpent: 0,
        lastVisitDate: null,
      };
      if (
        apt.status === 'zavrseno' ||
        apt.status === 'potvrdjeno' ||
        apt.status === 'u_toku'
      ) {
        cur.visits += 1;
      }
      if (apt.status === 'zavrseno') {
        cur.totalSpent += getAppointmentPaidAmount(apt);
        if (!cur.lastVisitDate || apt.date > cur.lastVisitDate) {
          cur.lastVisitDate = apt.date;
        }
      }
      map.set(apt.customerId, cur);
    }
    return map;
  }, [appointments]);

  const filteredCustomers = useMemo(() => {
    const q = search.trim().toLowerCase();
    return customers
      .filter((c) => {
        if (!q) return true;
        return (
          `${c.firstName} ${c.lastName}`.toLowerCase().includes(q) ||
          c.phone.toLowerCase().includes(q) ||
          c.notes.toLowerCase().includes(q) ||
          (c.preferences || '').toLowerCase().includes(q)
        );
      })
      .sort((a, b) => a.firstName.localeCompare(b.firstName));
  }, [customers, search]);

  const activeCustomer = useMemo(
    () => customers.find((c) => c.id === selectedCustomerId) || null,
    [customers, selectedCustomerId]
  );

  const customerHistory = useMemo(() => {
    if (!activeCustomer) return [];
    return appointments
      .filter((a) => a.customerId === activeCustomer.id)
      .sort((a, b) => {
        if (a.date !== b.date) return b.date.localeCompare(a.date);
        return b.startTime.localeCompare(a.startTime);
      });
  }, [appointments, activeCustomer]);

  const suggestedNextDateForActive = useMemo(() => {
    const latestCompleted = customerHistory.find((h) => h.status === 'zavrseno');
    if (!latestCompleted) return undefined;
    if (latestCompleted.nextVisitSuggestedDate) {
      return latestCompleted.nextVisitSuggestedDate;
    }
    const srv = services.find((s) => s.id === latestCompleted.serviceId);
    if (srv?.recommendedIntervalDays) {
      return addDaysISO(latestCompleted.date, srv.recommendedIntervalDays);
    }
    return undefined;
  }, [customerHistory, services]);

  const duplicateByNewPhone = useMemo(() => {
    if (!showNewModal) return undefined;
    return findCustomerByPhone(newPhone);
  }, [showNewModal, newPhone, findCustomerByPhone]);

  const handleCreateCustomer = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newFirst.trim() || !newPhone.trim()) return;
    if (duplicateByNewPhone) {
      onNotify(
        `Klijentica sa tim brojem već postoji (${duplicateByNewPhone.firstName} ${duplicateByNewPhone.lastName}).`
      );
      setShowNewModal(false);
      onSelectCustomer(duplicateByNewPhone.id);
      return;
    }
    try {
      const created = await addCustomer({
        firstName: newFirst.trim(),
        lastName: newLast.trim(),
        phone: newPhone.trim(),
        preferences: newPreferences.trim(),
        birthDate: newBirthDate.trim(),
        notes: newNotes.trim(),
      });
      setShowNewModal(false);
      setNewFirst('');
      setNewLast('');
      setNewPhone('');
      setNewPreferences('');
      setNewBirthDate('');
      setNewNotes('');
      onSelectCustomer(created.id);
      onNotify('Nova klijentica je uspješno dodana.');
    } catch {
      onNotify('Greška pri čuvanju klijentice.');
    }
  };

  const startEditCustomer = (c: Customer) => {
    setEditFirst(c.firstName);
    setEditLast(c.lastName);
    setEditPhone(c.phone);
    setEditPreferences(c.preferences || '');
    setEditBirthDate(c.birthDate || '');
    setEditNotes(c.notes);
    setEditingProfile(true);
  };

  const handleSaveEdit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!activeCustomer || !editFirst.trim()) return;
    try {
      await updateCustomer(activeCustomer.id, {
        firstName: editFirst.trim(),
        lastName: editLast.trim(),
        phone: editPhone.trim(),
        preferences: editPreferences.trim(),
        birthDate: editBirthDate.trim(),
        notes: editNotes.trim(),
      });
      setEditingProfile(false);
      onNotify('Podaci klijentice su ažurirani.');
    } catch {
      onNotify('Greška pri ažuriranju podataka klijentice.');
    }
  };

  const handleSaveLoyaltyAdjust = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!activeCustomer) return;
    const delta = Number(loyaltyDelta);
    if (!Number.isFinite(delta) || delta === 0) return;
    try {
      await adjustCustomerLoyaltyPoints(
        activeCustomer.id,
        delta,
        loyaltyReason.trim() || 'Ručna korekcija vlasnice'
      );
      setShowLoyaltyAdjust(false);
      setLoyaltyReason('');
      onNotify('Bodovi lojalnosti su ažurirani.');
    } catch {
      onNotify('Korekcija bodova nije uspjela (samo vlasnica može mijenjati bodove).');
    }
  };

  // CUSTOMER PROFILE VIEW
  if (activeCustomer) {
    const stats = customerStatsMap.get(activeCustomer.id) || {
      visits: 0,
      totalSpent: 0,
      lastVisitDate: null,
    };

    const getVisitFormulas = (h: (typeof customerHistory)[number]): TreatmentDetails[] => {
      if (h.treatmentFormulas && h.treatmentFormulas.length > 0) {
        return h.treatmentFormulas;
      }
      if (
        h.treatmentDetails &&
        Object.values(h.treatmentDetails).some(
          (v) => typeof v === 'string' && v.trim().length > 0
        )
      ) {
        return [h.treatmentDetails];
      }
      return [];
    };

    const colorFormulasCount = customerHistory.reduce(
      (sum, h) => sum + getVisitFormulas(h).length,
      0
    );

    const points = activeCustomer.loyaltyPoints || 0;
    const rewardEligible =
      loyaltyCfg.enabled && points >= loyaltyCfg.rewardThresholdPoints;

    const todayMD = getTodayISO().slice(5);
    const isBirthdayToday =
      Boolean(activeCustomer.birthDate) && activeCustomer.birthDate?.slice(5) === todayMD;

    return (
      <div className="space-y-5 pb-24 lg:pb-10">
        <div className="flex flex-wrap items-center justify-between gap-2.5">
          <button
            type="button"
            onClick={() => {
              setEditingProfile(false);
              onSelectCustomer(null);
            }}
            className="min-h-[44px] px-4 rounded-xl bg-white border border-[#221F1D]/10 text-sm font-medium text-[#221F1D] hover:bg-[#F3EDE3] flex items-center gap-2 cursor-pointer"
          >
            <ArrowLeft className="w-4 h-4" />
            Sve klijentice
          </button>

          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => setMessagingCustomer(activeCustomer)}
              className="min-h-[44px] px-4 rounded-xl bg-white border border-[#221F1D]/10 text-sm font-medium text-[#221F1D] hover:bg-[#F3EDE3] flex items-center gap-1.5 cursor-pointer"
            >
              <MessageCircle className="w-4 h-4 text-[#25D366]" />
              Pošalji poruku
            </button>
            <button
              type="button"
              onClick={() =>
                onNewAppointmentForCustomer(activeCustomer, suggestedNextDateForActive)
              }
              className="min-h-[44px] px-4 rounded-xl bg-[#221F1D] text-white text-sm font-medium hover:bg-[#383330] flex items-center gap-1.5 cursor-pointer"
            >
              <Plus className="w-4 h-4" />
              {suggestedNextDateForActive
                ? `Zakaži (${formatDateDMY(suggestedNextDateForActive)})`
                : 'Zakaži termin'}
            </button>
          </div>
        </div>

        {/* Profile Summary Card */}
        <div className="rounded-3xl bg-white border border-[#221F1D]/8 p-5 sm:p-6 space-y-5">
          {!editingProfile ? (
            <>
              <div className="flex flex-col sm:flex-row sm:items-start justify-between gap-4">
                <div>
                  <p className="text-xs font-medium text-[#B5915B]">Karton klijentice</p>
                  <div className="flex flex-wrap items-center gap-2 mt-0.5">
                    <h1 className="font-display text-3xl font-semibold text-[#221F1D]">
                      {activeCustomer.firstName} {activeCustomer.lastName}
                    </h1>
                    {isBirthdayToday && (
                      <span className="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-lg bg-[#F9EBEC] text-xs font-semibold text-[#8F3F46]">
                        <Cake className="w-3.5 h-3.5" />
                        Rođendan danas ({loyaltyCfg.birthdayDiscountPercent}% popusta)
                      </span>
                    )}
                  </div>
                  <div className="mt-2 flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-[#57514C]">
                    <a
                      href={`tel:${activeCustomer.phone}`}
                      className="inline-flex items-center gap-1.5 font-medium text-[#221F1D] underline decoration-[#C4797F]"
                    >
                      <Phone className="w-4 h-4 text-[#C4797F]" />
                      {activeCustomer.phone}
                    </a>
                    <span aria-hidden="true">·</span>
                    <span>Prva posjeta: {formatDateDMY(activeCustomer.firstVisitDate)}</span>
                    {stats.lastVisitDate && (
                      <>
                        <span aria-hidden="true">·</span>
                        <span>Posljednja: {formatDateDMY(stats.lastVisitDate)}</span>
                      </>
                    )}
                    {activeCustomer.birthDate && (
                      <>
                        <span aria-hidden="true">·</span>
                        <span>Rođendan: {formatDateDMY(activeCustomer.birthDate)}</span>
                      </>
                    )}
                  </div>
                </div>

                <button
                  type="button"
                  onClick={() => startEditCustomer(activeCustomer)}
                  className="min-h-[42px] px-4 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs font-semibold text-[#221F1D] hover:bg-[#F3EDE3] flex items-center gap-1.5 self-start cursor-pointer"
                >
                  <Edit3 className="w-3.5 h-3.5" />
                  Uredi podatke
                </button>
              </div>

              {(activeCustomer.preferences || activeCustomer.notes) && (
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  {activeCustomer.preferences && (
                    <div className="rounded-2xl bg-[#F9EBEC]/50 border border-[#EBCAD0] p-4">
                      <p className="text-xs font-semibold text-[#8F3F46]">Posebne želje</p>
                      <p className="mt-1 text-sm text-[#221F1D]">
                        {activeCustomer.preferences}
                      </p>
                    </div>
                  )}
                  {activeCustomer.notes && (
                    <div className="rounded-2xl bg-[#FAF7F2] border border-[#221F1D]/8 p-4">
                      <p className="text-xs font-semibold text-[#6E655F]">
                        Napomene o klijentici
                      </p>
                      <p className="mt-1 text-sm text-[#221F1D]">{activeCustomer.notes}</p>
                    </div>
                  )}
                </div>
              )}

              <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 pt-1">
                <div className="rounded-2xl bg-[#FAF7F2] p-3.5">
                  <p className="text-xs text-[#6E655F]">Posjete</p>
                  <p className="mt-1 font-display text-2xl font-semibold text-[#221F1D] tabular-nums">
                    {stats.visits}
                  </p>
                </div>
                <div className="rounded-2xl bg-[#FAF7F2] p-3.5">
                  <p className="text-xs text-[#6E655F]">Ukupno plaćeno</p>
                  <p className="mt-1 font-display text-2xl font-semibold text-[#221F1D] tabular-nums">
                    {formatBam(stats.totalSpent)}
                  </p>
                </div>
                <div className="rounded-2xl bg-[#F9EBEC] p-3.5">
                  <p className="text-xs text-[#8F3F46]">Formule boja</p>
                  <p className="mt-1 font-display text-2xl font-semibold text-[#8F3F46] tabular-nums">
                    {colorFormulasCount}
                  </p>
                </div>
                <div className="rounded-2xl bg-[#F3EDE3] border border-[#B5915B]/25 p-3.5">
                  <div className="flex items-center justify-between gap-1">
                    <p className="text-xs text-[#7D5B22]">Lojalnost</p>
                    <Award className="w-3.5 h-3.5 text-[#B5915B]" />
                  </div>
                  <p className="mt-1 font-display text-2xl font-semibold text-[#221F1D] tabular-nums">
                    {points} <span className="text-xs font-normal">bod.</span>
                  </p>
                </div>
              </div>

              {/* Loyalty Status & Owner Adjustment */}
              {loyaltyCfg.enabled && (
                <div className="rounded-2xl bg-[#FAF7F2] border border-[#221F1D]/8 p-4 space-y-2.5">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="text-xs text-[#57514C]">
                      {rewardEligible ? (
                        <span className="font-semibold text-[#1F6B3D]">
                          Pravo na nagradu: {loyaltyCfg.rewardDiscountPercent}% popusta (dostignut
                          prag od {loyaltyCfg.rewardThresholdPoints} bodova)
                        </span>
                      ) : (
                        <span>
                          Do nagrade ({loyaltyCfg.rewardDiscountPercent}% popusta): još{' '}
                          <strong className="text-[#221F1D] tabular-nums">
                            {Math.max(0, loyaltyCfg.rewardThresholdPoints - points)}
                          </strong>{' '}
                          bodova
                        </span>
                      )}
                    </div>
                    {isOwner && (
                      <button
                        type="button"
                        onClick={() => setShowLoyaltyAdjust((v) => !v)}
                        className="text-xs font-semibold text-[#C4797F] hover:underline cursor-pointer"
                      >
                        {showLoyaltyAdjust ? 'Zatvori korekciju' : 'Koriguj bodove (vlasnica)'}
                      </button>
                    )}
                  </div>

                  {showLoyaltyAdjust && isOwner && (
                    <form
                      onSubmit={handleSaveLoyaltyAdjust}
                      className="pt-2 border-t border-[#221F1D]/8 flex flex-wrap items-center gap-2"
                    >
                      <input
                        type="number"
                        value={loyaltyDelta}
                        onChange={(e) => setLoyaltyDelta(e.target.value)}
                        placeholder="+10 ili -5"
                        className="w-24 min-h-[38px] px-2.5 rounded-xl bg-white border border-[#221F1D]/10 text-xs font-bold tabular-nums"
                      />
                      <input
                        type="text"
                        value={loyaltyReason}
                        onChange={(e) => setLoyaltyReason(e.target.value)}
                        placeholder="Razlog korekcije (npr. Iskorištena nagrada)"
                        className="flex-1 min-w-[180px] min-h-[38px] px-3 rounded-xl bg-white border border-[#221F1D]/10 text-xs"
                      />
                      <button
                        type="submit"
                        className="min-h-[38px] px-4 rounded-xl bg-[#221F1D] text-white text-xs font-semibold cursor-pointer"
                      >
                        Sačuvaj
                      </button>
                    </form>
                  )}

                  {activeCustomer.loyaltyAdjustments &&
                    activeCustomer.loyaltyAdjustments.length > 0 && (
                      <div className="pt-1 space-y-1">
                        {activeCustomer.loyaltyAdjustments.slice(0, 3).map((adj, i) => (
                          <p key={i} className="text-[11px] text-[#6E655F]">
                            {formatDateDMY(adj.date)} ·{' '}
                            <strong className="text-[#221F1D]">
                              {adj.delta > 0 ? `+${adj.delta}` : adj.delta} bodova
                            </strong>{' '}
                            — {adj.reason}
                          </p>
                        ))}
                      </div>
                    )}
                </div>
              )}
            </>
          ) : (
            <form onSubmit={handleSaveEdit} className="space-y-4">
              <div className="flex items-center justify-between">
                <h2 className="font-display text-2xl font-semibold text-[#221F1D]">
                  Izmjena podataka klijentice
                </h2>
                <button
                  type="button"
                  onClick={() => setEditingProfile(false)}
                  className="min-w-[40px] min-h-[40px] rounded-xl bg-[#FAF7F2] flex items-center justify-center cursor-pointer"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-[#6E655F] mb-1">Ime</label>
                  <input
                    type="text"
                    required
                    value={editFirst}
                    onChange={(e) => setEditFirst(e.target.value)}
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-[#6E655F] mb-1">Prezime</label>
                  <input
                    type="text"
                    value={editLast}
                    onChange={(e) => setEditLast(e.target.value)}
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-[#6E655F] mb-1">Telefon</label>
                  <input
                    type="tel"
                    required
                    value={editPhone}
                    onChange={(e) => setEditPhone(e.target.value)}
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-[#6E655F] mb-1">
                    Datum rođenja (opcionalno)
                  </label>
                  <input
                    type="date"
                    value={editBirthDate}
                    onChange={(e) => setEditBirthDate(e.target.value)}
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm"
                  />
                </div>
              </div>
              <div>
                <label className="block text-xs font-medium text-[#6E655F] mb-1">
                  Posebne želje (opcionalno)
                </label>
                <input
                  type="text"
                  value={editPreferences}
                  onChange={(e) => setEditPreferences(e.target.value)}
                  placeholder="npr. Preferira hladne pepeljaste tonove, tiha jutarnja posjeta"
                  className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-[#6E655F] mb-1">Napomene</label>
                <textarea
                  rows={3}
                  value={editNotes}
                  onChange={(e) => setEditNotes(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm"
                />
              </div>
              <div className="flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setEditingProfile(false)}
                  className="min-h-[44px] px-4 rounded-xl bg-[#FAF7F2] text-sm font-medium cursor-pointer"
                >
                  Odustani
                </button>
                <button
                  type="submit"
                  className="min-h-[44px] px-5 rounded-xl bg-[#221F1D] text-white text-sm font-semibold cursor-pointer"
                >
                  Sačuvaj
                </button>
              </div>
            </form>
          )}
        </div>

        {/* Complete Visit History + Color Formulas */}
        <section className="space-y-3">
          <h2 className="font-display text-2xl font-semibold text-[#221F1D]">
            Istorija posjeta i formule bojenja
          </h2>

          {customerHistory.length === 0 ? (
            <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-6 text-center text-sm text-[#6E655F]">
              Još uvijek nema evidentiranih posjeta za ovu klijenticu.
            </div>
          ) : (
            <div className="space-y-3">
              {customerHistory.map((visit) => {
                const st = STATUS_META[visit.status];
                const payStatus = getAppointmentPaymentStatus(visit);
                const payMeta = PAYMENT_STATUS_META[payStatus];
                const formulas = getVisitFormulas(visit);
                const finalAmt = getAppointmentFinalAmount(visit);

                return (
                  <div
                    key={visit.id}
                    className="rounded-2xl bg-white border border-[#221F1D]/8 p-4 sm:p-5 space-y-3"
                  >
                    <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                      <div>
                        <div className="flex items-center gap-2 flex-wrap">
                          <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-[#221F1D] tabular-nums">
                            <Calendar className="w-3.5 h-3.5 text-[#B5915B]" />
                            {formatDateDMY(visit.date)} u {visit.startTime}
                          </span>
                          <span
                            className={`inline-flex items-center gap-1 text-xs font-semibold ${st.text}`}
                          >
                            <span className={`w-1.5 h-1.5 rounded-full ${st.dot}`} />
                            {st.label}
                          </span>
                          {visit.status === 'zavrseno' && (
                            <span
                              className={`inline-flex px-2 py-0.5 rounded-md text-[10px] font-semibold border ${payMeta.bg} ${payMeta.text} ${payMeta.border}`}
                            >
                              {payMeta.label}
                            </span>
                          )}
                        </div>
                        <h3 className="mt-1 text-base font-semibold text-[#221F1D]">
                          {getAppointmentServicesLabel(visit)}
                        </h3>
                        <p className="text-xs text-[#6E655F]">
                          Zaposlena: {visit.employeeName}
                        </p>
                      </div>
                      <span className="text-lg font-bold text-[#221F1D] tabular-nums">
                        {formatBam(finalAmt)}
                      </span>
                    </div>

                    {visit.note && (
                      <p className="text-xs text-[#57514C] bg-[#FAF7F2] rounded-xl px-3 py-2">
                        {visit.note}
                      </p>
                    )}

                    {formulas.map((td, fIdx) => (
                      <div
                        key={fIdx}
                        className="rounded-2xl bg-[#F9EBEC]/55 border border-[#EBCAD0] p-3.5 space-y-1.5"
                      >
                        <div className="flex items-center gap-1.5 text-xs font-semibold text-[#8F3F46]">
                          <Palette className="w-3.5 h-3.5" />
                          <span>
                            Formula boje i materijali
                            {formulas.length > 1 ? ` #${fIdx + 1}` : ''}
                            {td.treatmentType ? ` · ${td.treatmentType}` : ''}
                          </span>
                        </div>
                        <div className="grid grid-cols-1 sm:grid-cols-2 gap-x-4 gap-y-1 text-xs text-[#221F1D]">
                          {td.dyeBrand && (
                            <p>
                              <span className="text-[#6E655F]">Proizvođač: </span>
                              {td.dyeBrand}
                              {td.productLine ? ` (${td.productLine})` : ''}
                            </p>
                          )}
                          {td.colorCode && (
                            <p>
                              <span className="text-[#6E655F]">Šifra nijanse: </span>
                              <span className="font-semibold">{td.colorCode}</span>
                            </p>
                          )}
                          {td.colorFormula && (
                            <p className="sm:col-span-2">
                              <span className="text-[#6E655F]">Formula: </span>
                              {td.colorFormula}
                            </p>
                          )}
                          {td.mixingRatio && (
                            <p>
                              <span className="text-[#6E655F]">Omjer: </span>
                              {td.mixingRatio}
                            </p>
                          )}
                          {td.developerStrength && (
                            <p>
                              <span className="text-[#6E655F]">Oksidant: </span>
                              {td.developerStrength}
                            </p>
                          )}
                          {(td.dyeAmountGrams || td.developerAmountGrams) && (
                            <p>
                              <span className="text-[#6E655F]">Količina: </span>
                              {td.dyeAmountGrams || '—'} boje ·{' '}
                              {td.developerAmountGrams || '—'} oksidanta
                            </p>
                          )}
                          {td.processingTimeMinutes && (
                            <p>
                              <span className="text-[#6E655F]">Djelovanje: </span>
                              {td.processingTimeMinutes}
                            </p>
                          )}
                          {(td.usedMaterials || td.otherProducts) && (
                            <p className="sm:col-span-2">
                              <span className="text-[#6E655F]">Preparati: </span>
                              {td.usedMaterials || td.otherProducts}
                            </p>
                          )}
                          {td.additionalNotes && (
                            <p className="sm:col-span-2 text-[#57514C]">
                              <span className="text-[#6E655F]">Napomena: </span>
                              {td.additionalNotes}
                            </p>
                          )}
                        </div>
                      </div>
                    ))}
                  </div>
                );
              })}
            </div>
          )}
        </section>

        <ReminderSendModal
          isOpen={Boolean(messagingCustomer)}
          customerFallback={
            messagingCustomer
              ? {
                  name: `${messagingCustomer.firstName} ${messagingCustomer.lastName}`.trim(),
                  phone: messagingCustomer.phone,
                }
              : null
          }
          initialTemplate="naredna_posjeta"
          onClose={() => setMessagingCustomer(null)}
          onNotify={onNotify}
        />
      </div>
    );
  }

  // CUSTOMER DIRECTORY LIST
  return (
    <div className="space-y-5 pb-24 lg:pb-10">
      <div className="rounded-3xl bg-white border border-[#221F1D]/8 p-5 space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h1 className="font-display text-2xl sm:text-3xl font-semibold text-[#221F1D]">
              Baza klijentica
            </h1>
            <p className="text-sm text-[#6E655F]">
              {customers.length} evidentiranih klijentica sa istorijom posjeta, formulama i bodovima
            </p>
          </div>
          <button
            type="button"
            onClick={() => setShowNewModal(true)}
            className="min-h-[44px] px-4 rounded-xl bg-[#221F1D] text-white text-sm font-medium hover:bg-[#383330] flex items-center gap-2 self-start sm:self-center cursor-pointer"
          >
            <UserPlus className="w-4 h-4" />
            Nova klijentica
          </button>
        </div>

        <div className="relative">
          <Search className="w-4 h-4 text-[#6E655F] absolute left-4 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Pretraži po imenu, prezimenu, telefonu ili želji..."
            className="w-full min-h-[46px] pl-11 pr-4 rounded-2xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm text-[#221F1D] placeholder:text-[#6E655F] focus:outline-none focus:border-[#C4797F]"
          />
        </div>
      </div>

      {/* Customer Cards Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
        {filteredCustomers.length === 0 ? (
          <div className="md:col-span-2 rounded-2xl bg-white border border-[#221F1D]/8 p-8 text-center text-sm text-[#6E655F]">
            Nema pronađenih klijentica za upit &ldquo;{search}&rdquo;.
          </div>
        ) : (
          filteredCustomers.map((c) => {
            const st = customerStatsMap.get(c.id) || {
              visits: 0,
              totalSpent: 0,
              lastVisitDate: null,
            };
            const pts = c.loyaltyPoints || 0;
            return (
              <button
                key={c.id}
                type="button"
                onClick={() => onSelectCustomer(c.id)}
                className="w-full text-left rounded-2xl bg-white border border-[#221F1D]/8 p-4 hover:border-[#C4797F]/60 transition-colors flex items-center justify-between gap-3 cursor-pointer"
              >
                <div className="min-w-0 space-y-1">
                  <div className="flex items-center gap-2 flex-wrap">
                    <h2 className="text-base font-semibold text-[#221F1D] truncate">
                      {c.firstName} {c.lastName}
                    </h2>
                    {loyaltyCfg.enabled && pts > 0 && (
                      <span className="text-[11px] font-semibold text-[#7D5B22] bg-[#F3EDE3] px-2 py-0.5 rounded-md tabular-nums">
                        {pts} bod.
                      </span>
                    )}
                  </div>
                  <p className="text-xs text-[#6E655F]">{c.phone}</p>
                  <div className="flex flex-wrap items-center gap-x-2 gap-y-0.5 text-xs text-[#57514C] pt-0.5">
                    <span>
                      {st.lastVisitDate
                        ? `Posljednja ${formatDateDMY(st.lastVisitDate)}`
                        : `Od ${formatDateDMY(c.firstVisitDate)}`}
                    </span>
                    <span aria-hidden="true">·</span>
                    <span className="tabular-nums">{st.visits} posjeta</span>
                    <span aria-hidden="true">·</span>
                    <span className="font-semibold text-[#221F1D] tabular-nums">
                      {formatBam(st.totalSpent)}
                    </span>
                  </div>
                </div>
                <ChevronRight className="w-5 h-5 text-[#6E655F] shrink-0" />
              </button>
            );
          })
        )}
      </div>

      {/* New Customer Modal */}
      {showNewModal && (
        <div className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#221F1D]/45 backdrop-blur-xs p-0 sm:p-4">
          <div className="w-full sm:max-w-md bg-[#FAF7F2] rounded-t-3xl sm:rounded-3xl p-5 border border-[#221F1D]/10 shadow-2xl space-y-4 max-h-[90vh] overflow-y-auto">
            <div className="flex items-center justify-between">
              <h2 className="font-display text-2xl font-semibold text-[#221F1D]">
                Nova klijentica
              </h2>
              <button
                type="button"
                onClick={() => setShowNewModal(false)}
                className="min-w-[40px] min-h-[40px] rounded-xl bg-white flex items-center justify-center cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <form onSubmit={handleCreateCustomer} className="space-y-3">
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-[#6E655F] mb-1">Ime</label>
                  <input
                    type="text"
                    required
                    value={newFirst}
                    onChange={(e) => setNewFirst(e.target.value)}
                    placeholder="npr. Jelena"
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-white border border-[#221F1D]/10 text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-[#6E655F] mb-1">Prezime</label>
                  <input
                    type="text"
                    value={newLast}
                    onChange={(e) => setNewLast(e.target.value)}
                    placeholder="npr. Ilić"
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-white border border-[#221F1D]/10 text-sm"
                  />
                </div>
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-[#6E655F] mb-1">Telefon</label>
                  <input
                    type="tel"
                    required
                    value={newPhone}
                    onChange={(e) => setNewPhone(e.target.value)}
                    placeholder="npr. 065 222 333"
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-white border border-[#221F1D]/10 text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-[#6E655F] mb-1">
                    Datum rođenja (opc.)
                  </label>
                  <input
                    type="date"
                    value={newBirthDate}
                    onChange={(e) => setNewBirthDate(e.target.value)}
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-white border border-[#221F1D]/10 text-sm"
                  />
                </div>
              </div>
              {duplicateByNewPhone && (
                <div className="rounded-xl bg-[#FDF1E4] border border-[#F4D8B8] p-3 text-xs text-[#9C5314]">
                  Klijentica sa ovim brojem već postoji:{' '}
                  <strong>
                    {duplicateByNewPhone.firstName} {duplicateByNewPhone.lastName}
                  </strong>
                </div>
              )}
              <div>
                <label className="block text-xs font-medium text-[#6E655F] mb-1">
                  Posebne želje (opcionalno)
                </label>
                <input
                  type="text"
                  value={newPreferences}
                  onChange={(e) => setNewPreferences(e.target.value)}
                  placeholder="npr. Bez amonijaka, preferira talase"
                  className="w-full min-h-[44px] px-3.5 rounded-xl bg-white border border-[#221F1D]/10 text-sm"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-[#6E655F] mb-1">
                  Napomena (opcionalno)
                </label>
                <textarea
                  rows={2}
                  value={newNotes}
                  onChange={(e) => setNewNotes(e.target.value)}
                  placeholder="Tip kose, alergije..."
                  className="w-full px-3.5 py-2.5 rounded-xl bg-white border border-[#221F1D]/10 text-sm"
                />
              </div>
              <button
                type="submit"
                className="w-full min-h-[48px] rounded-xl bg-[#221F1D] text-white text-sm font-semibold cursor-pointer"
              >
                Sačuvaj klijenticu
              </button>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
