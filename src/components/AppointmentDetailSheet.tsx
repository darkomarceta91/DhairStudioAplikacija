import React, { useEffect, useMemo, useState } from 'react';
import {
  Award,
  ChevronDown,
  ChevronUp,
  Clock,
  Copy,
  CreditCard,
  Edit3,
  MessageCircle,
  Palette,
  Phone,
  Plus,
  Repeat,
  RotateCcw,
  Scissors,
  Trash2,
  User,
  X,
} from 'lucide-react';
import { useSalon } from '../context/SalonContext';
import { DEFAULT_LOYALTY_SETTINGS } from '../data/seedData';
import {
  Appointment,
  AppointmentStatus,
  STATUS_META,
  TreatmentDetails,
} from '../types/salon';
import { PasswordConfirmModal } from './PasswordConfirmModal';
import {
  addDaysISO,
  formatBam,
  formatDateDMY,
  formatDuration,
  getAppointmentFinalAmount,
  getAppointmentServicesLabel,
  getCurrentTimeHHMM,
  minutesToTime,
  timeToMinutes,
} from '../utils/formatters';

interface AppointmentDetailSheetProps {
  appointment: Appointment | null;
  onClose: () => void;
  onEdit: (apt: Appointment) => void;
  onCopy: (apt: Appointment) => void;
  onRepeat: (apt: Appointment, daysAhead: number) => void;
  onCompleteAndCheckout: (apt: Appointment) => void;
  onOpenCustomer: (customerId: string) => void;
  onNotify: (msg: string) => void;
}

const EMPTY_TREATMENT: TreatmentDetails = {
  treatmentType: '',
  dyeBrand: '',
  productLine: '',
  colorCode: '',
  colorFormula: '',
  mixingRatio: '',
  developerStrength: '',
  dyeAmountGrams: '',
  developerAmountGrams: '',
  otherProducts: '',
  usedMaterials: '',
  processingTimeMinutes: '',
  additionalNotes: '',
};

const ALL_STATUSES: AppointmentStatus[] = [
  'zakazano',
  'potvrdjeno',
  'zavrseno',
  'otkazano',
  'nije_dosao',
];

export const AppointmentDetailSheet: React.FC<AppointmentDetailSheetProps> = ({
  appointment,
  onClose,
  onEdit,
  onCopy,
  onRepeat,
  onCompleteAndCheckout,
  onOpenCustomer,
  onNotify,
}) => {
  const {
    appointments,
    customers,
    settings,
    currentUser,
    updateAppointmentStatus,
    updateAppointment,
    startTreatment,
    deleteAppointment,
    redeemCustomerLoyaltyReward,
    openReminderModalFor,
  } = useSalon();

  const isOwner = currentUser.role === 'owner';
  const loyaltyCfg = settings.loyaltySettings || DEFAULT_LOYALTY_SETTINGS;
  const loyaltyThreshold = Math.max(1, loyaltyCfg.rewardThresholdPoints || 100);
  const loyaltyDiscountPct = Math.max(0, loyaltyCfg.rewardDiscountPercent || 15);

  const [showTreatment, setShowTreatment] = useState(false);
  const [finalPrice, setFinalPrice] = useState<string>('0');
  const [formulas, setFormulas] = useState<TreatmentDetails[]>([{ ...EMPTY_TREATMENT }]);
  const [showPasswordDeleteModal, setShowPasswordDeleteModal] = useState(false);
  const [redeemingReward, setRedeemingReward] = useState(false);

  // Cancellation reason prompt
  const [showCancelPrompt, setShowCancelPrompt] = useState(false);
  const [cancelReason, setCancelReason] = useState('');

  // Live timer tick for treatments in progress
  const [nowTick, setNowTick] = useState(() => Date.now());
  useEffect(() => {
    if (!appointment || appointment.status !== 'u_toku') return;
    const id = window.setInterval(() => setNowTick(Date.now()), 15000);
    return () => window.clearInterval(id);
  }, [appointment]);

  useEffect(() => {
    if (!appointment) return;
    setFinalPrice(String(appointment.priceBam));
    const initialFormulas: TreatmentDetails[] =
      appointment.treatmentFormulas && appointment.treatmentFormulas.length > 0
        ? appointment.treatmentFormulas.map((f) => ({ ...EMPTY_TREATMENT, ...f }))
        : appointment.treatmentDetails
        ? [{ ...EMPTY_TREATMENT, ...appointment.treatmentDetails }]
        : [{ ...EMPTY_TREATMENT }];
    setFormulas(initialFormulas);
    setShowPasswordDeleteModal(false);
    setShowCancelPrompt(false);
    setCancelReason(appointment.cancellationReason || '');

    const hasDetails = initialFormulas.some((f) =>
      Object.values(f).some((v) => typeof v === 'string' && v.trim().length > 0)
    );
    setShowTreatment(hasDetails);
  }, [appointment]);

  const appointmentCustomer = useMemo(
    () =>
      appointment ? customers.find((c) => c.id === appointment.customerId) || null : null,
    [customers, appointment]
  );

  const previousFormulaVisit = useMemo(() => {
    if (!appointment) return null;
    const prev = appointments
      .filter((a) => a.customerId === appointment.customerId && a.id !== appointment.id)
      .filter((a) => {
        if (a.treatmentFormulas && a.treatmentFormulas.length > 0) return true;
        if (
          a.treatmentDetails &&
          Object.values(a.treatmentDetails).some(
            (v) => typeof v === 'string' && v.trim().length > 0
          )
        ) {
          return true;
        }
        return false;
      })
      .sort((a, b) => b.date.localeCompare(a.date));
    return prev[0] || null;
  }, [appointments, appointment]);

  if (!appointment) return null;

  const statusMeta = STATUS_META[appointment.status];
  const finalAmount = getAppointmentFinalAmount(appointment);
  const plannedEnd = minutesToTime(
    timeToMinutes(appointment.startTime) + appointment.durationMinutes
  );

  const elapsedMinutes =
    appointment.status === 'u_toku'
      ? appointment.actualStartTimestamp
        ? Math.max(0, Math.floor((nowTick - appointment.actualStartTimestamp) / 60000))
        : appointment.actualStartTime
        ? Math.max(0, timeToMinutes(getCurrentTimeHHMM()) - timeToMinutes(appointment.actualStartTime))
        : 0
      : null;

  const hasFormulaContent = (list: TreatmentDetails[]) =>
    list.some((t) =>
      Object.values(t).some((val) => typeof val === 'string' && val.trim().length > 0)
    );

  const handleStatusChange = async (newStatus: AppointmentStatus) => {
    if (newStatus === 'otkazano') {
      setShowCancelPrompt(true);
      return;
    }
    if (newStatus === 'u_toku') {
      try {
        await startTreatment(appointment.id);
        onNotify('Tretman je započet.');
      } catch (err) {
        onNotify(err instanceof Error ? err.message : 'Pokretanje tretmana nije uspjelo.');
      }
      return;
    }

    const parsedPrice = Number(finalPrice);
    try {
      await updateAppointmentStatus(
        appointment.id,
        newStatus,
        Number.isFinite(parsedPrice) ? parsedPrice : appointment.priceBam,
        hasFormulaContent(formulas) ? formulas[0] : undefined
      );
      onNotify(`Status promijenjen u: ${STATUS_META[newStatus].label}`);
    } catch {
      onNotify('Greška pri promjeni statusa.');
    }
  };

  const handleConfirmCancellation = async () => {
    try {
      await updateAppointment(appointment.id, {
        status: 'otkazano',
        cancellationReason: cancelReason.trim(),
      });
      setShowCancelPrompt(false);
      onNotify('Termin je označen kao otkazan.');
    } catch {
      onNotify('Greška pri otkazivanju termina.');
    }
  };

  const handleDelayChange = async (minutes: number) => {
    try {
      await updateAppointment(appointment.id, { delayMinutes: minutes });
      onNotify(
        minutes > 0 ? `Evidentirano kašnjenje: +${minutes} min.` : 'Kašnjenje uklonjeno.'
      );
    } catch {
      onNotify('Greška pri izmjeni kašnjenja.');
    }
  };

  const handleRepeatPreviousFormula = () => {
    if (!previousFormulaVisit) {
      onNotify('Nema sačuvanih formula iz ranijih posjeta ove klijentice.');
      return;
    }
    const sourceFormulas =
      previousFormulaVisit.treatmentFormulas &&
      previousFormulaVisit.treatmentFormulas.length > 0
        ? previousFormulaVisit.treatmentFormulas
        : previousFormulaVisit.treatmentDetails
        ? [previousFormulaVisit.treatmentDetails]
        : [];
    if (sourceFormulas.length === 0) return;

    setFormulas(sourceFormulas.map((f) => ({ ...EMPTY_TREATMENT, ...f })));
    setShowTreatment(true);
    onNotify(
      `Preuzeta formula od ${formatDateDMY(previousFormulaVisit.date)} u nacrt ovog termina.`
    );
  };

  const handleSaveDetails = async () => {
    const parsedPrice = Number(finalPrice);
    const cleanFormulas = formulas.filter((t) =>
      Object.values(t).some((val) => typeof val === 'string' && val.trim().length > 0)
    );
    try {
      await updateAppointment(appointment.id, {
        priceBam: Number.isFinite(parsedPrice) ? parsedPrice : appointment.priceBam,
        finalAmountBam: Number.isFinite(parsedPrice) ? parsedPrice : appointment.priceBam,
        treatmentFormulas: cleanFormulas.length > 0 ? cleanFormulas : undefined,
      });
      onNotify('Cijena i detalji tretmana su sačuvani.');
      onClose();
    } catch {
      onNotify('Greška pri čuvanju detalja termina.');
    }
  };

  const handleRedeemLoyaltyReward = async () => {
    if (redeemingReward) return;
    setRedeemingReward(true);
    try {
      const res = await redeemCustomerLoyaltyReward(appointment.id);
      setFinalPrice(String(Math.max(0, appointment.priceBam - res.discountBam)));
      onNotify(
        `Popust lojalnosti (-${res.discountPercent}%, ušteda ${formatBam(
          res.discountBam
        )}) je iskorišten! Preostalo bodova: ${res.remainingPoints}.`
      );
    } catch (err) {
      onNotify(
        err instanceof Error ? err.message : 'Primjena popusta lojalnosti nije uspjela.'
      );
    } finally {
      setRedeemingReward(false);
    }
  };

  const updateFormulaField = (
    idx: number,
    key: keyof TreatmentDetails,
    value: string
  ) => {
    setFormulas((prev) =>
      prev.map((item, i) => (i === idx ? { ...item, [key]: value } : item))
    );
  };

  return (
    <div className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#141210]/50 backdrop-blur-xs p-0 sm:p-4">
      <div className="w-full sm:max-w-xl max-h-[92vh] bg-[#FAF8F4] rounded-t-3xl sm:rounded-3xl shadow-2xl border border-[#C59B43]/30 flex flex-col overflow-hidden">
        {/* Top Bar */}
        <div className="px-5 py-4 bg-white border-b border-[#C59B43]/20 flex items-center justify-between shrink-0">
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <span
                className={`inline-flex items-center gap-1.5 text-xs font-semibold ${statusMeta.text}`}
              >
                <span className={`w-2 h-2 rounded-full ${statusMeta.dot}`} />
                {statusMeta.label}
              </span>
              <span className="text-xs text-[#6F675E]">·</span>
              <span className="text-xs text-[#6F675E] tabular-nums">
                {formatDateDMY(appointment.date)} · {appointment.startTime}–{plannedEnd}
              </span>
              {elapsedMinutes !== null && (
                <span className="text-[11px] font-semibold text-[#7A5A1B] bg-[#F7F1E4] px-2 py-0.5 rounded-md tabular-nums">
                  U toku {elapsedMinutes} min
                </span>
              )}
            </div>
            <h2 className="font-display text-2xl font-semibold text-[#141210] truncate mt-0.5">
              {appointment.customerName}
            </h2>
          </div>

          <button
            type="button"
            onClick={onClose}
            aria-label="Zatvori"
            className="min-w-[44px] min-h-[44px] rounded-xl bg-[#FAF8F4] border border-[#141210]/10 flex items-center justify-center text-[#141210] hover:bg-[#F7F1E4] cursor-pointer"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Body */}
        <div className="flex-1 overflow-y-auto p-5 space-y-4">
          {/* Core Appointment Summary + Live Actions */}
          <div className="rounded-2xl bg-white border border-[#141210]/10 p-4 space-y-3">
            <div className="grid grid-cols-2 gap-3 text-sm">
              <div className="flex items-center gap-2 text-[#4D463F]">
                <Scissors className="w-4 h-4 text-[#B5892F] shrink-0" />
                <span className="font-medium text-[#141210]">
                  {getAppointmentServicesLabel(appointment)}
                </span>
              </div>
              <div className="flex items-center gap-2 text-[#4D463F]">
                <Clock className="w-4 h-4 text-[#6F675E] shrink-0" />
                <span className="tabular-nums">
                  {formatDuration(appointment.durationMinutes)}
                </span>
              </div>
              <div className="flex items-center gap-2 text-[#4D463F]">
                <User className="w-4 h-4 text-[#6F675E] shrink-0" />
                <span>{appointment.employeeName}</span>
              </div>
              <div className="flex items-center gap-2 text-[#4D463F]">
                <Phone className="w-4 h-4 text-[#6F675E] shrink-0" />
                <a
                  href={`tel:${appointment.customerPhone}`}
                  className="underline decoration-[#C59B43]"
                >
                  {appointment.customerPhone}
                </a>
              </div>
            </div>

            {appointment.note && (
              <div className="pt-2 border-t border-[#141210]/10 text-xs text-[#4D463F]">
                <span className="font-semibold text-[#141210]">Napomena: </span>
                {appointment.note}
              </div>
            )}

            {appointment.cancellationReason && appointment.status === 'otkazano' && (
              <div className="pt-2 border-t border-[#141210]/10 text-xs text-[#141210] bg-[#F5F2ED] px-3 py-2 rounded-xl">
                <span className="font-semibold">Razlog otkazivanja: </span>
                {appointment.cancellationReason}
              </div>
            )}

            {/* Quick Action Links */}
            <div className="pt-2 border-t border-[#141210]/10 grid grid-cols-2 sm:flex sm:flex-wrap gap-2">
              <a
                href={`tel:${appointment.customerPhone}`}
                className="min-h-[42px] px-3 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-xs font-semibold text-[#141210] hover:bg-[#F7F1E4] flex items-center justify-center gap-1.5 whitespace-nowrap min-w-0"
              >
                <Phone className="w-3.5 h-3.5 text-[#B5892F] shrink-0" />
                <span className="truncate">Pozovi</span>
              </a>
              <button
                type="button"
                onClick={() => openReminderModalFor(appointment)}
                className="min-h-[42px] px-3 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-xs font-semibold text-[#141210] hover:bg-[#F7F1E4] flex items-center justify-center gap-1.5 whitespace-nowrap min-w-0 cursor-pointer"
              >
                <MessageCircle className="w-3.5 h-3.5 text-[#25D366] shrink-0" />
                <span className="truncate">Poruka</span>
              </button>
              <button
                type="button"
                onClick={() => {
                  onClose();
                  onOpenCustomer(appointment.customerId);
                }}
                className="min-h-[42px] px-3 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-xs font-semibold text-[#141210] hover:bg-[#F7F1E4] flex items-center justify-center whitespace-nowrap min-w-0 cursor-pointer"
              >
                <span className="truncate">Karton klijentice</span>
              </button>
              <button
                type="button"
                onClick={() => {
                  onClose();
                  onEdit(appointment);
                }}
                className="min-h-[42px] px-3 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-xs font-semibold text-[#141210] hover:bg-[#F7F1E4] flex items-center justify-center gap-1.5 whitespace-nowrap min-w-0 cursor-pointer"
              >
                <Edit3 className="w-3.5 h-3.5 shrink-0" />
                <span className="truncate">Izmijeni</span>
              </button>
              <button
                type="button"
                onClick={() => {
                  onClose();
                  onCopy(appointment);
                }}
                className="min-h-[42px] px-3 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-xs font-semibold text-[#141210] hover:bg-[#F7F1E4] flex items-center justify-center gap-1.5 whitespace-nowrap min-w-0 cursor-pointer"
              >
                <Copy className="w-3.5 h-3.5 shrink-0" />
                <span className="truncate">Kopiraj</span>
              </button>
              <button
                type="button"
                onClick={() => {
                  onClose();
                  onRepeat(appointment, 28);
                }}
                className="min-h-[42px] px-3 rounded-xl bg-[#F7F1E4] border border-[#DEC68E] text-xs font-semibold text-[#7A5A1B] hover:bg-[#EFE4CC] flex items-center justify-center gap-1.5 whitespace-nowrap min-w-0 cursor-pointer"
                title={`Ponovi za 4 sedmice (${formatDateDMY(addDaysISO(appointment.date, 28))})`}
              >
                <Repeat className="w-3.5 h-3.5 shrink-0" />
                <span className="truncate">Ponovi (+4 sed.)</span>
              </button>
            </div>

            {appointment.reminderLog && (
              <p className="text-[11px] text-[#6F675E]">
                Podsjetnik:{' '}
                <strong className="text-[#141210]">
                  {appointment.reminderLog.statusLabel}
                </strong>
                {appointment.reminderLog.selectedChannel &&
                appointment.reminderLog.selectedChannel !== 'preskoceno'
                  ? ` (${appointment.reminderLog.selectedChannel.toUpperCase()})`
                  : ''}
              </p>
            )}
          </div>

          {/* Golden Loyalty Quota Banner */}
          {(() => {
            const pts = appointmentCustomer?.loyaltyPoints || 0;
            const discountApplied = Boolean(
              appointment.discountBam &&
                appointment.discountBam > 0 &&
                appointment.note?.includes('Popust lojalnosti')
            );
            const isReady =
              loyaltyCfg.enabled && pts >= loyaltyThreshold && !discountApplied;
            if (!isReady && !discountApplied) return null;

            const previewDiscount = Math.min(
              appointment.priceBam,
              Math.round((appointment.priceBam * loyaltyDiscountPct) / 100)
            );

            return (
              <div className="rounded-2xl bg-gradient-to-br from-[#FFFDF7] to-[#F7F1E4] border-2 border-[#C59B43] p-4 space-y-2.5">
                <div className="flex items-start justify-between gap-3">
                  <div className="flex items-start gap-2.5 min-w-0">
                    <Award className="w-5 h-5 text-[#B5892F] shrink-0 mt-0.5" />
                    <div className="min-w-0">
                      <p className="text-sm font-bold text-[#141210]">
                        {discountApplied
                          ? `Popust lojalnosti primijenjen (-${formatBam(
                              appointment.discountBam || 0
                            )})`
                          : `Ispunila kvotu lojalnosti (${pts}/${loyaltyThreshold} bod.)`}
                      </p>
                      <p className="text-xs text-[#7A5A1B] mt-0.5">
                        {discountApplied
                          ? 'Popust je uračunat u konačnu cijenu ovog termina.'
                          : `Pravo na ${loyaltyDiscountPct}% popusta (${formatBam(
                              previewDiscount
                            )}). Ako ne iskoristite sada, ostaće aktivno za sljedeći termin.`}
                      </p>
                    </div>
                  </div>
                </div>
                {isReady && (
                  <button
                    type="button"
                    disabled={redeemingReward}
                    onClick={() => void handleRedeemLoyaltyReward()}
                    className="w-full min-h-[42px] px-4 rounded-xl bg-[#B5892F] text-white text-xs sm:text-sm font-semibold hover:bg-[#9A7222] disabled:opacity-60 cursor-pointer"
                  >
                    {redeemingReward
                      ? 'Primjena popusta...'
                      : `Iskoristi popust sada (-${loyaltyDiscountPct}%)`}
                  </button>
                )}
              </div>
            );
          })()}

          {/* Clean Service Price Overview (Always Paid) */}
          <div className="rounded-2xl bg-white border border-[#141210]/10 p-4">
            <div className="flex items-center justify-between gap-3">
              <div>
                <div className="flex items-center gap-2">
                  <CreditCard className="w-4 h-4 text-[#B5892F]" />
                  <h3 className="text-sm font-semibold text-[#141210]">Cijena usluge (KM)</h3>
                </div>
                <p className="text-xs text-[#6F675E] mt-0.5 tabular-nums">
                  Iznos: <strong>{formatBam(finalAmount)}</strong>
                  {appointment.discountBam ? ` (popust ${formatBam(appointment.discountBam)})` : ''}
                </p>
              </div>
              <input
                aria-label="Cijena u KM"
                type="number"
                min={0}
                step={1}
                value={finalPrice}
                onChange={(e) => setFinalPrice(e.target.value)}
                className="w-24 min-h-[42px] px-3 rounded-xl bg-[#FAF8F4] border border-[#141210]/15 text-right text-sm font-bold text-[#141210] tabular-nums focus:outline-none focus:border-[#C59B43]"
              />
            </div>
          </div>

          {/* Status & Delay */}
          <div className="rounded-2xl bg-white border border-[#141210]/10 p-4 space-y-3">
            <div className="flex items-center justify-between gap-2">
              <h3 className="text-sm font-semibold text-[#141210]">Status termina</h3>
              <div className="flex items-center gap-1.5 text-xs">
                <span className="text-[#6F675E]">Kašnjenje:</span>
                <select
                  value={appointment.delayMinutes || 0}
                  onChange={(e) => void handleDelayChange(Number(e.target.value))}
                  className="px-2 py-1 rounded-lg bg-[#FAF8F4] border border-[#141210]/12 text-xs font-medium tabular-nums"
                >
                  <option value={0}>Bez kašnjenja</option>
                  <option value={10}>+10 min</option>
                  <option value={15}>+15 min</option>
                  <option value={20}>+20 min</option>
                  <option value={30}>+30 min</option>
                </select>
              </div>
            </div>

            <div className="grid grid-cols-2 sm:grid-cols-3 gap-2">
              {ALL_STATUSES.map((st) => {
                const meta = STATUS_META[st];
                const active = appointment.status === st;
                return (
                  <button
                    key={st}
                    type="button"
                    onClick={() => void handleStatusChange(st)}
                    className={`min-h-[42px] px-3 rounded-xl text-xs font-semibold border flex items-center gap-2 transition-all cursor-pointer ${
                      active
                        ? `${meta.bg} ${meta.border} ${meta.text} ring-1 ring-[#C59B43]/50`
                        : 'bg-[#FAF8F4] border-[#141210]/10 text-[#4D463F] hover:bg-[#F7F1E4]'
                    }`}
                  >
                    <span className={`w-2 h-2 rounded-full shrink-0 ${meta.dot}`} />
                    <span className="truncate">{meta.label}</span>
                  </button>
                );
              })}
            </div>

            {showCancelPrompt && (
              <div className="rounded-xl bg-[#F5F2ED] border border-[#141210]/20 p-3 space-y-2">
                <p className="text-xs font-semibold text-[#141210]">
                  Razlog otkazivanja (opcionalno)
                </p>
                <div className="flex flex-wrap gap-1.5">
                  {['Klijentica javila na vrijeme', 'Bolest / spriječenost', 'Promjena termina'].map(
                    (preset) => (
                      <button
                        key={preset}
                        type="button"
                        onClick={() => setCancelReason(preset)}
                        className="px-2.5 py-1 rounded-lg bg-white border border-[#141210]/15 text-[11px] text-[#141210] hover:bg-[#F7F1E4] cursor-pointer"
                      >
                        {preset}
                      </button>
                    )
                  )}
                </div>
                <input
                  type="text"
                  value={cancelReason}
                  onChange={(e) => setCancelReason(e.target.value)}
                  placeholder="Upišite razlog..."
                  className="w-full min-h-[38px] px-3 rounded-xl bg-white border border-[#141210]/15 text-xs focus:outline-none focus:border-[#C59B43]"
                />
                <div className="flex justify-end gap-2">
                  <button
                    type="button"
                    onClick={() => setShowCancelPrompt(false)}
                    className="min-h-[36px] px-3 rounded-lg bg-white border border-[#141210]/12 text-xs text-[#4D463F] cursor-pointer"
                  >
                    Odustani
                  </button>
                  <button
                    type="button"
                    onClick={() => void handleConfirmCancellation()}
                    className="min-h-[36px] px-3.5 rounded-lg bg-[#141210] text-[#FAF8F4] text-xs font-semibold cursor-pointer"
                  >
                    Potvrdi otkazivanje
                  </button>
                </div>
              </div>
            )}
          </div>

          {/* Expandable Treatment Details (Multiple Formulas + Repeat Previous Treatment) */}
          <div className="rounded-2xl bg-white border border-[#141210]/10 overflow-hidden">
            <button
              type="button"
              onClick={() => setShowTreatment((v) => !v)}
              className="w-full min-h-[52px] px-4 py-3 flex items-center justify-between text-left hover:bg-[#FAF8F4]/80 transition-colors cursor-pointer"
            >
              <div className="flex items-center gap-2.5">
                <Palette className="w-4 h-4 text-[#B5892F]" />
                <div>
                  <span className="text-sm font-semibold text-[#141210]">
                    Detalji tretmana ({formulas.length})
                  </span>
                  <p className="text-xs text-[#6F675E]">
                    Formule boje, oksidant, gramaža, vrijeme djelovanja i materijali
                  </p>
                </div>
              </div>
              {showTreatment ? (
                <ChevronUp className="w-5 h-5 text-[#6F675E]" />
              ) : (
                <ChevronDown className="w-5 h-5 text-[#6F675E]" />
              )}
            </button>

            {showTreatment && (
              <div className="p-4 pt-2 border-t border-[#141210]/10 space-y-4">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  {previousFormulaVisit ? (
                    <button
                      type="button"
                      onClick={handleRepeatPreviousFormula}
                      className="min-h-[40px] max-w-full px-3 rounded-xl bg-[#F7F1E4] border border-[#DEC68E] text-xs font-semibold text-[#7A5A1B] hover:bg-[#EFE4CC] flex items-center gap-1.5 min-w-0 cursor-pointer"
                    >
                      <RotateCcw className="w-3.5 h-3.5 shrink-0" />
                      <span className="truncate">
                        Preuzmi prošlu ({formatDateDMY(previousFormulaVisit.date)})
                      </span>
                    </button>
                  ) : (
                    <span className="text-xs text-[#6F675E]">
                      Nema ranijih formula za kopiranje
                    </span>
                  )}

                  {formulas.length < 6 && (
                    <button
                      type="button"
                      onClick={() =>
                        setFormulas((prev) => [...prev, { ...EMPTY_TREATMENT }])
                      }
                      className="min-h-[40px] px-3 rounded-xl bg-[#141210] border border-[#C59B43]/50 text-xs font-semibold text-[#E4C67D] flex items-center gap-1 whitespace-nowrap shrink-0 cursor-pointer"
                    >
                      <Plus className="w-3.5 h-3.5 shrink-0" />
                      <span>Dodaj formulu</span>
                    </button>
                  )}
                </div>

                {formulas.map((t, idx) => (
                  <div
                    key={idx}
                    className="rounded-2xl bg-[#FAF8F4] border border-[#141210]/10 p-3.5 space-y-3"
                  >
                    <div className="flex items-center justify-between">
                      <span className="text-xs font-semibold text-[#7A5A1B]">
                        Formula #{idx + 1}
                      </span>
                      {formulas.length > 1 && (
                        <button
                          type="button"
                          onClick={() =>
                            setFormulas((prev) => prev.filter((_, i) => i !== idx))
                          }
                          className="text-xs font-semibold text-[#141210] hover:underline cursor-pointer"
                        >
                          Ukloni
                        </button>
                      )}
                    </div>

                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                      <div>
                        <label className="block text-[11px] font-medium text-[#6F675E] mb-1">
                          Vrsta tretmana
                        </label>
                        <input
                          type="text"
                          value={t.treatmentType || ''}
                          onChange={(e) =>
                            updateFormulaField(idx, 'treatmentType', e.target.value)
                          }
                          placeholder="npr. Preliv / Izrast / Balayage"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#141210]/12 text-xs sm:text-sm"
                        />
                      </div>
                      <div>
                        <label className="block text-[11px] font-medium text-[#6F675E] mb-1">
                          Proizvođač / brend
                        </label>
                        <input
                          type="text"
                          value={t.dyeBrand}
                          onChange={(e) =>
                            updateFormulaField(idx, 'dyeBrand', e.target.value)
                          }
                          placeholder="npr. Keune / Alfaparf / L'Oréal"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#141210]/12 text-xs sm:text-sm"
                        />
                      </div>
                      <div>
                        <label className="block text-[11px] font-medium text-[#6F675E] mb-1">
                          Linija proizvoda
                        </label>
                        <input
                          type="text"
                          value={t.productLine || ''}
                          onChange={(e) =>
                            updateFormulaField(idx, 'productLine', e.target.value)
                          }
                          placeholder="npr. Tinta Color / So Pure"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#141210]/12 text-xs sm:text-sm"
                        />
                      </div>
                      <div>
                        <label className="block text-[11px] font-medium text-[#6F675E] mb-1">
                          Šifra nijanse
                        </label>
                        <input
                          type="text"
                          value={t.colorCode}
                          onChange={(e) =>
                            updateFormulaField(idx, 'colorCode', e.target.value)
                          }
                          placeholder="npr. 8.1 + 9.0"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#141210]/12 text-xs sm:text-sm"
                        />
                      </div>
                    </div>

                    <div>
                      <label className="block text-[11px] font-medium text-[#6F675E] mb-1">
                        Formula boje
                      </label>
                      <input
                        type="text"
                        value={t.colorFormula}
                        onChange={(e) =>
                          updateFormulaField(idx, 'colorFormula', e.target.value)
                        }
                        placeholder="npr. 30g 8.1 + 20g 9.0 + 2g korektor"
                        className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#141210]/12 text-xs sm:text-sm"
                      />
                    </div>

                    <div className="grid grid-cols-2 sm:grid-cols-3 gap-2.5">
                      <div>
                        <label className="block text-[11px] font-medium text-[#6F675E] mb-1">
                          Količina farbe (g)
                        </label>
                        <input
                          type="text"
                          value={t.dyeAmountGrams}
                          onChange={(e) =>
                            updateFormulaField(idx, 'dyeAmountGrams', e.target.value)
                          }
                          placeholder="50 g"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#141210]/12 text-xs sm:text-sm"
                        />
                      </div>
                      <div>
                        <label className="block text-[11px] font-medium text-[#6F675E] mb-1">
                          Jačina oksidanta
                        </label>
                        <input
                          type="text"
                          value={t.developerStrength}
                          onChange={(e) =>
                            updateFormulaField(idx, 'developerStrength', e.target.value)
                          }
                          placeholder="6% (20 vol)"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#141210]/12 text-xs sm:text-sm"
                        />
                      </div>
                      <div>
                        <label className="block text-[11px] font-medium text-[#6F675E] mb-1">
                          Količina oksidanta
                        </label>
                        <input
                          type="text"
                          value={t.developerAmountGrams}
                          onChange={(e) =>
                            updateFormulaField(idx, 'developerAmountGrams', e.target.value)
                          }
                          placeholder="75 ml"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#141210]/12 text-xs sm:text-sm"
                        />
                      </div>
                      <div>
                        <label className="block text-[11px] font-medium text-[#6F675E] mb-1">
                          Omjer miješanja
                        </label>
                        <input
                          type="text"
                          value={t.mixingRatio}
                          onChange={(e) =>
                            updateFormulaField(idx, 'mixingRatio', e.target.value)
                          }
                          placeholder="1:1.5"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#141210]/12 text-xs sm:text-sm"
                        />
                      </div>
                      <div className="col-span-2 sm:col-span-2">
                        <label className="block text-[11px] font-medium text-[#6F675E] mb-1">
                          Vrijeme djelovanja
                        </label>
                        <input
                          type="text"
                          value={t.processingTimeMinutes || ''}
                          onChange={(e) =>
                            updateFormulaField(idx, 'processingTimeMinutes', e.target.value)
                          }
                          placeholder="npr. 35 minuta"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#141210]/12 text-xs sm:text-sm"
                        />
                      </div>
                    </div>

                    <div>
                      <label className="block text-[11px] font-medium text-[#6F675E] mb-1">
                        Korišteni preparati i materijali
                      </label>
                      <input
                        type="text"
                        value={t.usedMaterials || t.otherProducts}
                        onChange={(e) => {
                          updateFormulaField(idx, 'usedMaterials', e.target.value);
                          updateFormulaField(idx, 'otherProducts', e.target.value);
                        }}
                        placeholder="npr. Olaplex No.1, zaštita tjemena, keratin maska"
                        className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#141210]/12 text-xs sm:text-sm"
                      />
                    </div>

                    <div>
                      <label className="block text-[11px] font-medium text-[#6F675E] mb-1">
                        Napomena tretmana
                      </label>
                      <textarea
                        rows={2}
                        value={t.additionalNotes}
                        onChange={(e) =>
                          updateFormulaField(idx, 'additionalNotes', e.target.value)
                        }
                        placeholder="npr. Odličan hladan ton bez žutih odsjaja"
                        className="w-full px-3 py-2 rounded-xl bg-white border border-[#141210]/12 text-xs sm:text-sm"
                      />
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Footer Actions */}
          <div className="flex flex-col sm:flex-row items-stretch sm:items-center justify-between gap-2.5 pt-1">
            {isOwner ? (
              <button
                type="button"
                onClick={() => setShowPasswordDeleteModal(true)}
                className="min-h-[44px] px-4 rounded-xl bg-[#F5F2ED] border border-[#141210]/20 text-xs font-semibold text-[#141210] hover:bg-[#EAE4DC] flex items-center justify-center gap-1.5 cursor-pointer"
              >
                <Trash2 className="w-4 h-4" />
                Trajno obriši termin
              </button>
            ) : (
              <div />
            )}

            <button
              type="button"
              onClick={() => void handleSaveDetails()}
              className="min-h-[48px] px-6 rounded-xl bg-[#141210] border border-[#C59B43]/55 text-[#FAF8F4] text-sm font-semibold hover:bg-[#29241F] cursor-pointer"
            >
              Sačuvaj detalje
            </button>
          </div>
        </div>
      </div>

      <PasswordConfirmModal
        isOpen={showPasswordDeleteModal}
        title="Trajno brisanje termina"
        description={`Unesite lozinku da biste trajno obrisali termin za ${appointment.customerName} (${formatDateDMY(
          appointment.date
        )} u ${appointment.startTime}).`}
        confirmLabel="Obriši termin"
        onClose={() => setShowPasswordDeleteModal(false)}
        onConfirmed={async () => {
          await deleteAppointment(appointment.id);
          onNotify('Termin je trajno obrisan.');
          onClose();
        }}
      />
    </div>
  );
};
