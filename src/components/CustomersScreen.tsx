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
  Trash2,
  UserPlus,
  X,
} from 'lucide-react';
import { useSalon } from '../context/SalonContext';
import { DEFAULT_LOYALTY_SETTINGS } from '../data/seedData';
import { Customer, STATUS_META, TreatmentDetails } from '../types/salon';
import {
  addDaysISO,
  formatBam,
  formatDateDMY,
  getAppointmentFinalAmount,
  getAppointmentServicesLabel,
  getTodayISO,
  isActiveAppointment,
} from '../utils/formatters';
import { PasswordConfirmModal } from './PasswordConfirmModal';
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
    deleteCustomer,
    adjustCustomerLoyaltyPoints,
    findCustomerByPhone,
  } = useSalon();

  const isOwner = currentUser.role === 'owner';
  const loyaltyCfg = settings.loyaltySettings || DEFAULT_LOYALTY_SETTINGS;
  const loyaltyThreshold = Math.max(1, loyaltyCfg.rewardThresholdPoints || 100);
  const loyaltyDiscountPct = Math.max(0, loyaltyCfg.rewardDiscountPercent || 15);

  const [search, setSearch] = useState('');
  const [directoryFilter, setDirectoryFilter] = useState<'sve' | 'stalne'>('sve');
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
  const [showDeleteCustomerModal, setShowDeleteCustomerModal] = useState(false);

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
        cur.totalSpent += getAppointmentFinalAmount(apt);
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
        if (directoryFilter === 'stalne') {
          const stats = customerStatsMap.get(c.id);
          if (!stats || stats.visits < 3) return false;
        }
        if (!q) return true;
        return (
          `${c.firstName} ${c.lastName}`.toLowerCase().includes(q) ||
          c.phone.toLowerCase().includes(q) ||
          c.notes.toLowerCase().includes(q) ||
          (c.preferences || '').toLowerCase().includes(q)
        );
      })
      .sort((a, b) => a.firstName.localeCompare(b.firstName));
  }, [customers, search, directoryFilter, customerStatsMap]);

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
      loyaltyCfg.enabled && points >= loyaltyThreshold;

    const todayMD = getTodayISO().slice(5);
    const isBirthdayToday =
      Boolean(activeCustomer.birthDate) && activeCustomer.birthDate?.slice(5) === todayMD;

    return (
      <div className="space-y-5 pb-24 lg:pb-10">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <button
            type="button"
            onClick={() => {
              setEditingProfile(false);
              onSelectCustomer(null);
            }}
            className="min-h-[44px] px-3.5 rounded-xl bg-white border border-[#141210]/12 text-xs sm:text-sm font-medium text-[#141210] hover:bg-[#F7F1E4] flex items-center gap-1.5 whitespace-nowrap shrink-0 cursor-pointer"
          >
            <ArrowLeft className="w-4 h-4 shrink-0" />
            <span>Klijentice</span>
          </button>

          <div className="flex items-center gap-2 min-w-0">
            <button
              type="button"
              onClick={() => setMessagingCustomer(activeCustomer)}
              className="min-h-[44px] px-3.5 rounded-xl bg-white border border-[#141210]/12 text-xs sm:text-sm font-medium text-[#141210] hover:bg-[#F7F1E4] flex items-center gap-1.5 whitespace-nowrap shrink-0 cursor-pointer"
            >
              <MessageCircle className="w-4 h-4 text-[#25D366] shrink-0" />
              <span>Poruka</span>
            </button>
            <button
              type="button"
              onClick={() =>
                onNewAppointmentForCustomer(activeCustomer, suggestedNextDateForActive)
              }
              className="min-h-[44px] px-3.5 rounded-xl bg-[#141210] border border-[#C59B43]/55 text-[#FAF8F4] text-xs sm:text-sm font-medium hover:bg-[#29241F] flex items-center gap-1.5 whitespace-nowrap min-w-0 cursor-pointer"
            >
              <Plus className="w-4 h-4 text-[#E4C67D] shrink-0" />
              <span className="truncate">
                {suggestedNextDateForActive
                  ? `Zakaži (${formatDateDMY(suggestedNextDateForActive)})`
                  : 'Zakaži termin'}
              </span>
            </button>
          </div>
        </div>

        {/* Profile Summary Card */}
        <div
          className={`rounded-3xl p-5 sm:p-6 space-y-5 ${
            rewardEligible
              ? 'bg-gradient-to-br from-[#FFFDF7] to-[#F7F1E4] border-2 border-[#C59B43]'
              : 'bg-white border border-[#141210]/10'
          }`}
        >
          {!editingProfile ? (
            <>
              <div className="flex flex-col sm:flex-row sm:items-start justify-between gap-4">
                <div>
                  <p className="text-xs font-medium text-[#7A5A1B]">Karton klijentice</p>
                  <div className="flex flex-wrap items-center gap-2 mt-0.5">
                    <h1 className="font-display text-3xl font-semibold text-[#141210]">
                      {activeCustomer.firstName} {activeCustomer.lastName}
                    </h1>
                    {isBirthdayToday && (
                      <span className="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-lg bg-[#F7F1E4] border border-[#DEC68E] text-xs font-semibold text-[#7A5A1B]">
                        <Cake className="w-3.5 h-3.5 text-[#B5892F]" />
                        Rođendan danas ({loyaltyCfg.birthdayDiscountPercent}% popusta)
                      </span>
                    )}
                  </div>
                  <div className="mt-2 flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-[#4D463F]">
                    <a
                      href={`tel:${activeCustomer.phone}`}
                      className="inline-flex items-center gap-1.5 font-medium text-[#141210] underline decoration-[#C59B43] tabular-nums"
                    >
                      <Phone className="w-4 h-4 text-[#B5892F]" />
                      {activeCustomer.phone}
                    </a>
                    <span aria-hidden="true">·</span>
                    <span className="tabular-nums">
                      Prva posjeta: {formatDateDMY(activeCustomer.firstVisitDate)}
                    </span>
                    {stats.lastVisitDate && (
                      <>
                        <span aria-hidden="true">·</span>
                        <span className="tabular-nums">
                          Posljednja: {formatDateDMY(stats.lastVisitDate)}
                        </span>
                      </>
                    )}
                    {activeCustomer.birthDate && (
                      <>
                        <span aria-hidden="true">·</span>
                        <span className="tabular-nums">
                          Rođendan: {formatDateDMY(activeCustomer.birthDate)}
                        </span>
                      </>
                    )}
                  </div>
                </div>

                <div className="flex flex-wrap items-center gap-2 self-start">
                  <button
                    type="button"
                    onClick={() => startEditCustomer(activeCustomer)}
                    className="min-h-[44px] px-4 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-xs font-semibold text-[#141210] hover:bg-[#F7F1E4] flex items-center gap-1.5 whitespace-nowrap cursor-pointer"
                  >
                    <Edit3 className="w-3.5 h-3.5 shrink-0" />
                    <span>Uredi podatke</span>
                  </button>
                  {isOwner && (
                    <button
                      type="button"
                      onClick={() => setShowDeleteCustomerModal(true)}
                      className="min-h-[44px] px-3.5 rounded-xl bg-[#F5F2ED] border border-[#141210]/20 text-xs font-semibold text-[#141210] hover:bg-[#EAE4DC] flex items-center gap-1.5 whitespace-nowrap cursor-pointer"
                    >
                      <Trash2 className="w-3.5 h-3.5 shrink-0" />
                      <span>Obriši</span>
                    </button>
                  )}
                </div>
              </div>

              {(activeCustomer.preferences || activeCustomer.notes) && (
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  {activeCustomer.preferences && (
                    <div className="rounded-2xl bg-[#F7F1E4]/70 border border-[#DEC68E] p-4">
                      <p className="text-xs font-semibold text-[#7A5A1B]">Posebne želje</p>
                      <p className="mt-1 text-sm text-[#141210]">
                        {activeCustomer.preferences}
                      </p>
                    </div>
                  )}
                  {activeCustomer.notes && (
                    <div className="rounded-2xl bg-[#FAF8F4] border border-[#141210]/10 p-4">
                      <p className="text-xs font-semibold text-[#6F675E]">
                        Napomene o klijentici
                      </p>
                      <p className="mt-1 text-sm text-[#141210]">{activeCustomer.notes}</p>
                    </div>
                  )}
                </div>
              )}

              <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 pt-1">
                <div className="rounded-2xl bg-[#FAF8F4] border border-[#141210]/8 p-3.5">
                  <p className="text-xs text-[#6F675E]">Posjete</p>
                  <p className="mt-1 font-sans text-2xl font-bold tracking-tight text-[#141210] tabular-nums">
                    {stats.visits}
                  </p>
                </div>
                <div className="rounded-2xl bg-[#FAF8F4] border border-[#141210]/8 p-3.5">
                  <p className="text-xs text-[#6F675E]">Ukupno</p>
                  <p className="mt-1 font-sans text-2xl font-bold tracking-tight text-[#141210] tabular-nums">
                    {formatBam(stats.totalSpent)}
                  </p>
                </div>
                <div className="rounded-2xl bg-[#141210] border border-[#C59B43]/50 p-3.5">
                  <p className="text-xs text-[#E4C67D]">Formule boja</p>
                  <p className="mt-1 font-sans text-2xl font-bold tracking-tight text-[#FAF8F4] tabular-nums">
                    {colorFormulasCount}
                  </p>
                </div>
                <div className="rounded-2xl bg-[#F7F1E4] border border-[#DEC68E] p-3.5">
                  <div className="flex items-center justify-between gap-1">
                    <p className="text-xs text-[#7A5A1B]">Lojalnost</p>
                    <Award className="w-3.5 h-3.5 text-[#B5892F]" />
                  </div>
                  <p className="mt-1 font-sans text-2xl font-bold tracking-tight text-[#141210] tabular-nums">
                    {points} <span className="text-xs font-normal">bod.</span>
                  </p>
                </div>
              </div>

              {/* Loyalty Status & Owner Adjustment */}
              {loyaltyCfg.enabled && (
                <div
                  className={`rounded-2xl p-4 space-y-2.5 ${
                    rewardEligible
                      ? 'bg-[#F7F1E4] border-2 border-[#C59B43]'
                      : 'bg-[#FAF8F4] border border-[#141210]/10'
                  }`}
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="text-xs text-[#4D463F]">
                      {rewardEligible ? (
                        <span className="font-bold text-[#7A5A1B]">
                          Ispunila kvotu lojalnosti ({points}/{loyaltyThreshold} bod.) · Pravo na{' '}
                          {loyaltyDiscountPct}% popusta! Istaknuto na terminima dok se ne iskoristi.
                        </span>
                      ) : (
                        <span>
                          Do nagrade ({loyaltyDiscountPct}% popusta): još{' '}
                          <strong className="text-[#141210] tabular-nums">
                            {Math.max(0, loyaltyThreshold - points)}
                          </strong>{' '}
                          bodova
                        </span>
                      )}
                    </div>
                    {isOwner && (
                      <button
                        type="button"
                        onClick={() => setShowLoyaltyAdjust((v) => !v)}
                        className="text-xs font-semibold text-[#7A5A1B] hover:underline cursor-pointer"
                      >
                        {showLoyaltyAdjust ? 'Zatvori korekciju' : 'Koriguj bodove (vlasnica)'}
                      </button>
                    )}
                  </div>

                  {showLoyaltyAdjust && isOwner && (
                    <form
                      onSubmit={handleSaveLoyaltyAdjust}
                      className="pt-2 border-t border-[#141210]/10 flex flex-wrap items-center gap-2"
                    >
                      <input
                        type="number"
                        value={loyaltyDelta}
                        onChange={(e) => setLoyaltyDelta(e.target.value)}
                        placeholder="+10 ili -5"
                        className="w-24 min-h-[40px] px-2.5 rounded-xl bg-white border border-[#141210]/12 text-xs font-bold tabular-nums"
                      />
                      <input
                        type="text"
                        value={loyaltyReason}
                        onChange={(e) => setLoyaltyReason(e.target.value)}
                        placeholder="Razlog korekcije (npr. Iskorištena nagrada)"
                        className="flex-1 min-w-[180px] min-h-[40px] px-3 rounded-xl bg-white border border-[#141210]/12 text-xs"
                      />
                      <button
                        type="submit"
                        className="min-h-[40px] px-4 rounded-xl bg-[#141210] text-[#FAF8F4] text-xs font-semibold cursor-pointer"
                      >
                        Sačuvaj
                      </button>
                    </form>
                  )}

                  {activeCustomer.loyaltyAdjustments &&
                    activeCustomer.loyaltyAdjustments.length > 0 && (
                      <div className="pt-1 space-y-1">
                        {activeCustomer.loyaltyAdjustments.slice(0, 3).map((adj, i) => (
                          <p key={i} className="text-[11px] text-[#6F675E]">
                            {formatDateDMY(adj.date)} ·{' '}
                            <strong className="text-[#141210]">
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
                <h2 className="font-display text-2xl font-semibold text-[#141210]">
                  Izmjena podataka klijentice
                </h2>
                <button
                  type="button"
                  onClick={() => setEditingProfile(false)}
                  className="min-w-[40px] min-h-[40px] rounded-xl bg-[#FAF8F4] flex items-center justify-center cursor-pointer"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-[#6F675E] mb-1">Ime</label>
                  <input
                    type="text"
                    required
                    value={editFirst}
                    onChange={(e) => setEditFirst(e.target.value)}
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-[#6F675E] mb-1">Prezime</label>
                  <input
                    type="text"
                    value={editLast}
                    onChange={(e) => setEditLast(e.target.value)}
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-[#6F675E] mb-1">Telefon</label>
                  <input
                    type="tel"
                    required
                    value={editPhone}
                    onChange={(e) => setEditPhone(e.target.value)}
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-[#6F675E] mb-1">
                    Datum rođenja (opcionalno)
                  </label>
                  <input
                    type="date"
                    value={editBirthDate}
                    onChange={(e) => setEditBirthDate(e.target.value)}
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm"
                  />
                </div>
              </div>
              <div>
                <label className="block text-xs font-medium text-[#6F675E] mb-1">
                  Posebne želje (opcionalno)
                </label>
                <input
                  type="text"
                  value={editPreferences}
                  onChange={(e) => setEditPreferences(e.target.value)}
                  placeholder="npr. Preferira hladne pepeljaste tonove, tiha jutarnja posjeta"
                  className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-[#6F675E] mb-1">Napomene</label>
                <textarea
                  rows={3}
                  value={editNotes}
                  onChange={(e) => setEditNotes(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm"
                />
              </div>
              <div className="flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setEditingProfile(false)}
                  className="min-h-[44px] px-4 rounded-xl bg-[#FAF8F4] text-sm font-medium cursor-pointer"
                >
                  Odustani
                </button>
                <button
                  type="submit"
                  className="min-h-[44px] px-5 rounded-xl bg-[#141210] text-[#FAF8F4] text-sm font-semibold cursor-pointer"
                >
                  Sačuvaj
                </button>
              </div>
            </form>
          )}
        </div>

        {/* Complete Visit History + Color Formulas */}
        <section className="space-y-3">
          <h2 className="font-display text-2xl font-semibold text-[#141210]">
            Istorija posjeta i formule bojenja
          </h2>

          {customerHistory.length === 0 ? (
            <div className="rounded-2xl bg-white border border-[#141210]/10 p-6 text-center text-sm text-[#6F675E]">
              Još uvijek nema evidentiranih posjeta za ovu klijenticu.
            </div>
          ) : (
            <div className="space-y-3">
              {customerHistory.map((visit) => {
                const st = STATUS_META[visit.status];
                const formulas = getVisitFormulas(visit);
                const finalAmt = getAppointmentFinalAmount(visit);

                return (
                  <div
                    key={visit.id}
                    className="rounded-2xl bg-white border border-[#141210]/10 p-4 sm:p-5 space-y-3"
                  >
                    <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                      <div>
                        <div className="flex items-center gap-2 flex-wrap">
                          <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-[#141210] tabular-nums">
                            <Calendar className="w-3.5 h-3.5 text-[#B5892F]" />
                            {formatDateDMY(visit.date)} u {visit.startTime}
                          </span>
                          <span aria-hidden="true" className="text-[#6F675E] text-xs">
                            ·
                          </span>
                          <span className={`text-xs font-semibold ${st.text}`}>{st.label}</span>
                        </div>
                        <h3 className="mt-1 text-base font-semibold text-[#141210]">
                          {getAppointmentServicesLabel(visit)}
                        </h3>
                        <p className="text-xs text-[#6F675E]">
                          Zaposlena: {visit.employeeName}
                        </p>
                      </div>
                      <span className="font-sans text-lg font-bold text-[#141210] tabular-nums">
                        {formatBam(finalAmt)}
                      </span>
                    </div>

                    {visit.note && (
                      <p className="text-xs text-[#4D463F] bg-[#FAF8F4] rounded-xl px-3 py-2">
                        {visit.note}
                      </p>
                    )}

                    {formulas.map((td, fIdx) => (
                      <div
                        key={fIdx}
                        className="rounded-2xl bg-[#F7F1E4]/75 border border-[#DEC68E] p-3.5 space-y-1.5"
                      >
                        <div className="flex items-center gap-1.5 text-xs font-semibold text-[#7A5A1B]">
                          <Palette className="w-3.5 h-3.5" />
                          <span>
                            Formula boje i materijali
                            {formulas.length > 1 ? ` #${fIdx + 1}` : ''}
                            {td.treatmentType ? ` · ${td.treatmentType}` : ''}
                          </span>
                        </div>
                        <div className="grid grid-cols-1 sm:grid-cols-2 gap-x-4 gap-y-1 text-xs text-[#141210]">
                          {td.dyeBrand && (
                            <p>
                              <span className="text-[#6F675E]">Proizvođač: </span>
                              {td.dyeBrand}
                              {td.productLine ? ` (${td.productLine})` : ''}
                            </p>
                          )}
                          {td.colorCode && (
                            <p>
                              <span className="text-[#6F675E]">Šifra nijanse: </span>
                              <span className="font-semibold">{td.colorCode}</span>
                            </p>
                          )}
                          {td.colorFormula && (
                            <p className="sm:col-span-2">
                              <span className="text-[#6F675E]">Formula: </span>
                              {td.colorFormula}
                            </p>
                          )}
                          {td.mixingRatio && (
                            <p>
                              <span className="text-[#6F675E]">Omjer: </span>
                              {td.mixingRatio}
                            </p>
                          )}
                          {td.developerStrength && (
                            <p>
                              <span className="text-[#6F675E]">Oksidant: </span>
                              {td.developerStrength}
                            </p>
                          )}
                          {(td.dyeAmountGrams || td.developerAmountGrams) && (
                            <p>
                              <span className="text-[#6F675E]">Količina: </span>
                              {td.dyeAmountGrams || '—'} boje ·{' '}
                              {td.developerAmountGrams || '—'} oksidanta
                            </p>
                          )}
                          {td.processingTimeMinutes && (
                            <p>
                              <span className="text-[#6F675E]">Djelovanje: </span>
                              {td.processingTimeMinutes}
                            </p>
                          )}
                          {(td.usedMaterials || td.otherProducts) && (
                            <p className="sm:col-span-2">
                              <span className="text-[#6F675E]">Preparati: </span>
                              {td.usedMaterials || td.otherProducts}
                            </p>
                          )}
                          {td.additionalNotes && (
                            <p className="sm:col-span-2 text-[#4D463F]">
                              <span className="text-[#6F675E]">Napomena: </span>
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

        <PasswordConfirmModal
          isOpen={showDeleteCustomerModal}
          title="Trajno obriši klijenticu?"
          description={`Klijentica ${activeCustomer.firstName} ${activeCustomer.lastName} će biti trajno uklonjena iz baze.`}
          confirmLabel="Potvrdi i obriši"
          extraCheckboxLabel={
            customerHistory.length > 0
              ? `Obriši i sve njene termine (${customerHistory.length})`
              : undefined
          }
          onClose={() => setShowDeleteCustomerModal(false)}
          onConfirmed={async ({ extraChecked }) => {
            await deleteCustomer(activeCustomer.id, extraChecked);
            onSelectCustomer(null);
            onNotify('Klijentica je trajno obrisana.');
          }}
        />
      </div>
    );
  }

  // CUSTOMER DIRECTORY LIST
  return (
    <div className="space-y-5 pb-24 lg:pb-10">
      <div className="rounded-3xl bg-white border border-[#141210]/10 p-5 space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h1 className="font-display text-2xl sm:text-3xl font-semibold text-[#141210]">
              Baza klijentica
            </h1>
            <p className="text-sm text-[#6F675E]">
              {customers.length} evidentiranih klijentica sa istorijom posjeta i formulama
            </p>
          </div>
          <button
            type="button"
            onClick={() => setShowNewModal(true)}
            className="min-h-[44px] px-4 rounded-xl bg-[#141210] border border-[#C59B43]/55 text-[#FAF8F4] text-sm font-medium hover:bg-[#29241F] flex items-center gap-2 self-start sm:self-center whitespace-nowrap cursor-pointer"
          >
            <UserPlus className="w-4 h-4 text-[#E4C67D] shrink-0" />
            <span>Nova klijentica</span>
          </button>
        </div>

        <div className="flex flex-col sm:flex-row gap-2.5">
          <div className="relative flex-1">
            <Search className="w-4 h-4 text-[#6F675E] absolute left-4 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Pretraži po imenu, prezimenu, telefonu ili želji..."
              className="w-full min-h-[46px] pl-11 pr-4 rounded-2xl bg-[#FAF8F4] border border-[#141210]/12 text-sm text-[#141210] placeholder:text-[#6F675E] focus:outline-none focus:border-[#C59B43]"
            />
          </div>

          <div className="inline-flex items-center p-1 bg-[#FAF8F4] rounded-xl border border-[#141210]/10 self-start sm:self-auto">
            <button
              type="button"
              onClick={() => setDirectoryFilter('sve')}
              className={`min-h-[38px] px-3.5 rounded-lg text-xs font-semibold whitespace-nowrap transition-colors cursor-pointer ${
                directoryFilter === 'sve'
                  ? 'bg-[#141210] text-[#E4C67D]'
                  : 'text-[#6F675E] hover:text-[#141210]'
              }`}
            >
              Sve ({customers.length})
            </button>
            <button
              type="button"
              onClick={() => setDirectoryFilter('stalne')}
              className={`min-h-[38px] px-3.5 rounded-lg text-xs font-semibold whitespace-nowrap transition-colors cursor-pointer ${
                directoryFilter === 'stalne'
                  ? 'bg-[#141210] text-[#E4C67D]'
                  : 'text-[#6F675E] hover:text-[#141210]'
              }`}
            >
              Stalne (3+)
            </button>
          </div>
        </div>
      </div>

      {/* Customer Cards Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
        {filteredCustomers.length === 0 ? (
          <div className="md:col-span-2 rounded-2xl bg-white border border-[#141210]/10 p-8 text-center text-sm text-[#6F675E]">
            {search
              ? `Nema pronađenih klijentica za upit "${search}".`
              : 'Nema klijentica u ovoj kategoriji.'}
          </div>
        ) : (
          filteredCustomers.map((c) => {
            const st = customerStatsMap.get(c.id) || {
              visits: 0,
              totalSpent: 0,
              lastVisitDate: null,
            };
            const pts = c.loyaltyPoints || 0;
            const hasLoyaltyQuota = loyaltyCfg.enabled && pts >= loyaltyThreshold;
            return (
              <div
                key={c.id}
                className={`rounded-2xl p-4 transition-colors flex items-center justify-between gap-2.5 ${
                  hasLoyaltyQuota
                    ? 'bg-gradient-to-br from-[#FFFDF7] to-[#F7F1E4] border-2 border-[#C59B43] hover:border-[#9A7222]'
                    : 'bg-white border border-[#141210]/10 hover:border-[#C59B43]'
                }`}
              >
                <button
                  type="button"
                  onClick={() => onSelectCustomer(c.id)}
                  className="min-w-0 flex-1 text-left space-y-1 cursor-pointer"
                >
                  <div className="flex items-center gap-2 flex-wrap">
                    <h2 className="text-base font-semibold text-[#141210] truncate">
                      {c.firstName} {c.lastName}
                    </h2>
                    {loyaltyCfg.enabled && pts > 0 && (
                      <span
                        className={`inline-flex items-center gap-1 text-[11px] font-semibold px-2 py-0.5 rounded-md tabular-nums ${
                          hasLoyaltyQuota
                            ? 'text-[#7A5A1B] bg-[#EFE4CC] border border-[#C59B43]/60 font-bold'
                            : 'text-[#7A5A1B] bg-[#F7F1E4]'
                        }`}
                      >
                        {hasLoyaltyQuota && <Award className="w-3 h-3 shrink-0" />}
                        {pts} bod.{hasLoyaltyQuota ? ` · -${loyaltyDiscountPct}%` : ''}
                      </span>
                    )}
                  </div>
                  <p className="text-xs text-[#6F675E] tabular-nums">{c.phone}</p>
                  <div className="flex flex-wrap items-center gap-x-2 gap-y-0.5 text-xs text-[#4D463F] pt-0.5">
                    <span className="tabular-nums">
                      {st.lastVisitDate
                        ? `Posljednja ${formatDateDMY(st.lastVisitDate)}`
                        : `Od ${formatDateDMY(c.firstVisitDate)}`}
                    </span>
                    <span aria-hidden="true">·</span>
                    <span className="tabular-nums">{st.visits} posjeta</span>
                    <span aria-hidden="true">·</span>
                    <span className="font-sans font-bold text-[#141210] tabular-nums">
                      {formatBam(st.totalSpent)}
                    </span>
                  </div>
                </button>

                <div className="flex items-center gap-1.5 shrink-0">
                  <a
                    href={`tel:${c.phone}`}
                    aria-label={`Pozovi ${c.firstName}`}
                    className="min-w-[44px] min-h-[44px] rounded-xl bg-[#FAF8F4] border border-[#141210]/10 text-[#B5892F] hover:bg-[#F7F1E4] flex items-center justify-center"
                  >
                    <Phone className="w-4 h-4" />
                  </a>
                  <button
                    type="button"
                    onClick={() => onSelectCustomer(c.id)}
                    aria-label={`Otvori karton ${c.firstName}`}
                    className="min-w-[44px] min-h-[44px] rounded-xl bg-[#FAF8F4] border border-[#141210]/10 text-[#6F675E] hover:text-[#141210] flex items-center justify-center cursor-pointer"
                  >
                    <ChevronRight className="w-5 h-5" />
                  </button>
                </div>
              </div>
            );
          })
        )}
      </div>

      {/* New Customer Modal */}
      {showNewModal && (
        <div className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#141210]/50 backdrop-blur-xs p-0 sm:p-4">
          <div className="w-full sm:max-w-md bg-[#FAF8F4] rounded-t-3xl sm:rounded-3xl p-5 border border-[#C59B43]/30 shadow-2xl space-y-4 max-h-[90vh] overflow-y-auto">
            <div className="flex items-center justify-between">
              <h2 className="font-display text-2xl font-semibold text-[#141210]">
                Nova klijentica
              </h2>
              <button
                type="button"
                onClick={() => setShowNewModal(false)}
                className="min-w-[40px] min-h-[40px] rounded-xl bg-white border border-[#141210]/10 flex items-center justify-center cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <form onSubmit={handleCreateCustomer} className="space-y-3">
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-[#6F675E] mb-1">Ime</label>
                  <input
                    type="text"
                    required
                    value={newFirst}
                    onChange={(e) => setNewFirst(e.target.value)}
                    placeholder="npr. Jelena"
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-white border border-[#141210]/12 text-sm focus:outline-none focus:border-[#C59B43]"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-[#6F675E] mb-1">Prezime</label>
                  <input
                    type="text"
                    value={newLast}
                    onChange={(e) => setNewLast(e.target.value)}
                    placeholder="npr. Ilić"
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-white border border-[#141210]/12 text-sm focus:outline-none focus:border-[#C59B43]"
                  />
                </div>
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-[#6F675E] mb-1">Telefon</label>
                  <input
                    type="tel"
                    required
                    value={newPhone}
                    onChange={(e) => setNewPhone(e.target.value)}
                    placeholder="npr. 065 222 333"
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-white border border-[#141210]/12 text-sm focus:outline-none focus:border-[#C59B43]"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-[#6F675E] mb-1">
                    Datum rođenja (opc.)
                  </label>
                  <input
                    type="date"
                    value={newBirthDate}
                    onChange={(e) => setNewBirthDate(e.target.value)}
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-white border border-[#141210]/12 text-sm focus:outline-none focus:border-[#C59B43]"
                  />
                </div>
              </div>
              {duplicateByNewPhone && (
                <div className="rounded-xl bg-[#F7F1E4] border border-[#DEC68E] p-3 text-xs text-[#7A5A1B]">
                  Klijentica sa ovim brojem već postoji:{' '}
                  <strong className="text-[#141210]">
                    {duplicateByNewPhone.firstName} {duplicateByNewPhone.lastName}
                  </strong>
                </div>
              )}
              <div>
                <label className="block text-xs font-medium text-[#6F675E] mb-1">
                  Posebne želje (opcionalno)
                </label>
                <input
                  type="text"
                  value={newPreferences}
                  onChange={(e) => setNewPreferences(e.target.value)}
                  placeholder="npr. Bez amonijaka, preferira talase"
                  className="w-full min-h-[44px] px-3.5 rounded-xl bg-white border border-[#141210]/12 text-sm focus:outline-none focus:border-[#C59B43]"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-[#6F675E] mb-1">
                  Napomena (opcionalno)
                </label>
                <textarea
                  rows={2}
                  value={newNotes}
                  onChange={(e) => setNewNotes(e.target.value)}
                  placeholder="Tip kose, alergije..."
                  className="w-full px-3.5 py-2.5 rounded-xl bg-white border border-[#141210]/12 text-sm focus:outline-none focus:border-[#C59B43]"
                />
              </div>
              <button
                type="submit"
                className="w-full min-h-[48px] rounded-xl bg-[#141210] border border-[#C59B43]/55 text-[#FAF8F4] text-sm font-semibold hover:bg-[#29241F] cursor-pointer"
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
