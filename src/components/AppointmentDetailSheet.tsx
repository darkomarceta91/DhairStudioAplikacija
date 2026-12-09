import React, { useEffect, useMemo, useState } from 'react';
import {
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Clock,
  Copy,
  CreditCard,
  Edit3,
  MessageCircle,
  Palette,
  Phone,
  Play,
  Plus,
  Repeat,
  RotateCcw,
  Scissors,
  Trash2,
  User,
  X,
} from 'lucide-react';
import { useSalon } from '../context/SalonContext';
import {
  Appointment,
  AppointmentStatus,
  PAYMENT_METHOD_LABELS,
  PAYMENT_STATUS_META,
  PaymentMethod,
  STATUS_META,
  TreatmentDetails,
} from '../types/salon';
import {
  addDaysISO,
  formatBam,
  formatDateDMY,
  formatDuration,
  getAppointmentDebtAmount,
  getAppointmentFinalAmount,
  getAppointmentPaidAmount,
  getAppointmentPaymentStatus,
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
  'u_toku',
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
    currentUser,
    updateAppointmentStatus,
    updateAppointment,
    startTreatment,
    recordFollowUpPayment,
    deleteAppointment,
    openReminderModalFor,
  } = useSalon();

  const isOwner = currentUser.role === 'owner';

  const [showTreatment, setShowTreatment] = useState(false);
  const [finalPrice, setFinalPrice] = useState<string>('0');
  const [formulas, setFormulas] = useState<TreatmentDetails[]>([{ ...EMPTY_TREATMENT }]);
  const [confirmDelete, setConfirmDelete] = useState(false);

  // Cancellation reason prompt
  const [showCancelPrompt, setShowCancelPrompt] = useState(false);
  const [cancelReason, setCancelReason] = useState('');

  // Follow-up payment form
  const [showFollowUpPay, setShowFollowUpPay] = useState(false);
  const [payAmount, setPayAmount] = useState('');
  const [payMethod, setPayMethod] = useState<PaymentMethod>('gotovina');
  const [payNote, setPayNote] = useState('');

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
    setConfirmDelete(false);
    setShowCancelPrompt(false);
    setCancelReason(appointment.cancellationReason || '');
    setShowFollowUpPay(false);

    const debt = getAppointmentDebtAmount(appointment);
    setPayAmount(debt > 0 ? String(debt) : '');
    setPayMethod(appointment.paymentMethod || 'gotovina');
    setPayNote('');

    const hasDetails = initialFormulas.some((f) =>
      Object.values(f).some((v) => typeof v === 'string' && v.trim().length > 0)
    );
    setShowTreatment(hasDetails);
  }, [appointment]);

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
  const payStatus = getAppointmentPaymentStatus(appointment);
  const payMeta = PAYMENT_STATUS_META[payStatus];
  const finalAmount = getAppointmentFinalAmount(appointment);
  const paidAmount = getAppointmentPaidAmount(appointment);
  const debtAmount = getAppointmentDebtAmount(appointment);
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
    if (newStatus === 'zavrseno') {
      onCompleteAndCheckout(appointment);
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
        treatmentFormulas: cleanFormulas.length > 0 ? cleanFormulas : undefined,
      });
      onNotify('Cijena i detalji tretmana su sačuvani.');
      onClose();
    } catch {
      onNotify('Greška pri čuvanju detalja termina.');
    }
  };

  const handleSaveFollowUpPayment = async (e: React.FormEvent) => {
    e.preventDefault();
    const amt = Number(payAmount);
    if (!Number.isFinite(amt) || amt <= 0) return;
    try {
      await recordFollowUpPayment(appointment.id, amt, payMethod, payNote);
      setShowFollowUpPay(false);
      onNotify(`Uplata od ${formatBam(amt)} je uspješno evidentirana.`);
    } catch {
      onNotify('Greška pri evidentiranju uplate.');
    }
  };

  const handleDelete = async () => {
    try {
      await deleteAppointment(appointment.id);
      onNotify('Termin je obrisan.');
      onClose();
    } catch {
      onNotify('Brisanje nije uspjelo (samo vlasnica može brisati termine).');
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
    <div className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#221F1D]/45 backdrop-blur-xs p-0 sm:p-4">
      <div className="w-full sm:max-w-xl max-h-[92vh] bg-[#FAF7F2] rounded-t-3xl sm:rounded-3xl shadow-2xl border border-[#221F1D]/10 flex flex-col overflow-hidden">
        {/* Top Bar */}
        <div className="px-5 py-4 bg-white border-b border-[#221F1D]/8 flex items-center justify-between shrink-0">
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <span
                className={`inline-flex items-center gap-1.5 text-xs font-semibold ${statusMeta.text}`}
              >
                <span className={`w-2 h-2 rounded-full ${statusMeta.dot}`} />
                {statusMeta.label}
              </span>
              <span className="text-xs text-[#6E655F]">·</span>
              <span className="text-xs text-[#6E655F] tabular-nums">
                {formatDateDMY(appointment.date)} · {appointment.startTime}–{plannedEnd}
              </span>
              {elapsedMinutes !== null && (
                <span className="text-[11px] font-semibold text-[#7D5B22] bg-[#F7F1E4] px-2 py-0.5 rounded-md tabular-nums">
                  U toku {elapsedMinutes} min
                </span>
              )}
            </div>
            <h2 className="font-display text-2xl font-semibold text-[#221F1D] truncate mt-0.5">
              {appointment.customerName}
            </h2>
          </div>

          <button
            type="button"
            onClick={onClose}
            aria-label="Zatvori"
            className="min-w-[44px] min-h-[44px] rounded-xl bg-[#FAF7F2] flex items-center justify-center text-[#221F1D] hover:bg-[#F3EDE3] cursor-pointer"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Body */}
        <div className="flex-1 overflow-y-auto p-5 space-y-4">
          {/* Core Appointment Summary + Live Actions */}
          <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-4 space-y-3">
            <div className="grid grid-cols-2 gap-3 text-sm">
              <div className="flex items-center gap-2 text-[#57514C]">
                <Scissors className="w-4 h-4 text-[#B5915B] shrink-0" />
                <span className="font-medium text-[#221F1D]">
                  {getAppointmentServicesLabel(appointment)}
                </span>
              </div>
              <div className="flex items-center gap-2 text-[#57514C]">
                <Clock className="w-4 h-4 text-[#6E655F] shrink-0" />
                <span className="tabular-nums">
                  {formatDuration(appointment.durationMinutes)}
                </span>
              </div>
              <div className="flex items-center gap-2 text-[#57514C]">
                <User className="w-4 h-4 text-[#6E655F] shrink-0" />
                <span>{appointment.employeeName}</span>
              </div>
              <div className="flex items-center gap-2 text-[#57514C]">
                <Phone className="w-4 h-4 text-[#6E655F] shrink-0" />
                <a
                  href={`tel:${appointment.customerPhone}`}
                  className="underline decoration-[#C4797F]"
                >
                  {appointment.customerPhone}
                </a>
              </div>
            </div>

            {appointment.note && (
              <div className="pt-2 border-t border-[#221F1D]/8 text-xs text-[#57514C]">
                <span className="font-semibold text-[#221F1D]">Napomena: </span>
                {appointment.note}
              </div>
            )}

            {appointment.cancellationReason && appointment.status === 'otkazano' && (
              <div className="pt-2 border-t border-[#221F1D]/8 text-xs text-[#9E2F2F]">
                <span className="font-semibold">Razlog otkazivanja: </span>
                {appointment.cancellationReason}
              </div>
            )}

            {/* Primary Live Workflow Buttons */}
            {appointment.status !== 'otkazano' &&
              appointment.status !== 'nije_dosao' && (
                <div className="pt-2 border-t border-[#221F1D]/8 flex flex-wrap gap-2">
                  {(appointment.status === 'zakazano' ||
                    appointment.status === 'potvrdjeno') && (
                    <button
                      type="button"
                      onClick={() => void handleStatusChange('u_toku')}
                      className="flex-1 min-h-[44px] px-4 rounded-xl bg-[#F3EDE3] border border-[#B5915B]/35 text-xs font-semibold text-[#7D5B22] hover:bg-[#EAE1D3] flex items-center justify-center gap-1.5 cursor-pointer"
                    >
                      <Play className="w-4 h-4" />
                      Započni tretman
                    </button>
                  )}
                  {appointment.status !== 'zavrseno' && (
                    <button
                      type="button"
                      onClick={() => onCompleteAndCheckout(appointment)}
                      className="flex-1 min-h-[44px] px-4 rounded-xl bg-[#221F1D] text-white text-xs font-semibold hover:bg-[#383330] flex items-center justify-center gap-1.5 cursor-pointer"
                    >
                      <CheckCircle2 className="w-4 h-4 text-[#EBCAD0]" />
                      Završi tretman i naplati
                    </button>
                  )}
                </div>
              )}

            {/* Quick Action Links */}
            <div className="pt-2 border-t border-[#221F1D]/8 flex flex-wrap gap-2">
              <button
                type="button"
                onClick={() => {
                  onClose();
                  onOpenCustomer(appointment.customerId);
                }}
                className="min-h-[38px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs font-semibold text-[#221F1D] hover:bg-[#F3EDE3] cursor-pointer"
              >
                Karton klijentice
              </button>
              <button
                type="button"
                onClick={() => openReminderModalFor(appointment)}
                className="min-h-[38px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs font-semibold text-[#221F1D] hover:bg-[#F3EDE3] flex items-center gap-1.5 cursor-pointer"
              >
                <MessageCircle className="w-3.5 h-3.5 text-[#25D366]" />
                Pošalji poruku
              </button>
              <button
                type="button"
                onClick={() => {
                  onClose();
                  onEdit(appointment);
                }}
                className="min-h-[38px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs font-semibold text-[#221F1D] hover:bg-[#F3EDE3] flex items-center gap-1.5 cursor-pointer"
              >
                <Edit3 className="w-3.5 h-3.5" />
                Pomjeri / Izmijeni
              </button>
              <button
                type="button"
                onClick={() => {
                  onClose();
                  onCopy(appointment);
                }}
                className="min-h-[38px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs font-semibold text-[#221F1D] hover:bg-[#F3EDE3] flex items-center gap-1.5 cursor-pointer"
              >
                <Copy className="w-3.5 h-3.5" />
                Kopiraj termin
              </button>
              <button
                type="button"
                onClick={() => {
                  onClose();
                  onRepeat(appointment, 28);
                }}
                className="min-h-[38px] px-3 rounded-xl bg-[#F9EBEC] border border-[#EBCAD0] text-xs font-semibold text-[#8F3F46] hover:bg-[#f4dce0] flex items-center gap-1.5 cursor-pointer"
                title={`Ponovi za 4 sedmice (${formatDateDMY(addDaysISO(appointment.date, 28))})`}
              >
                <Repeat className="w-3.5 h-3.5" />
                Ponovi (+4 sed.)
              </button>
            </div>

            {appointment.reminderLog && (
              <p className="text-[11px] text-[#6E655F]">
                Podsjetnik:{' '}
                <strong className="text-[#221F1D]">
                  {appointment.reminderLog.statusLabel}
                </strong>
                {appointment.reminderLog.selectedChannel &&
                appointment.reminderLog.selectedChannel !== 'preskoceno'
                  ? ` (${appointment.reminderLog.selectedChannel.toUpperCase()})`
                  : ''}
              </p>
            )}
          </div>

          {/* Payment & Debt Overview */}
          <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-4 space-y-3">
            <div className="flex items-center justify-between gap-3">
              <div>
                <div className="flex items-center gap-2">
                  <CreditCard className="w-4 h-4 text-[#B5915B]" />
                  <h3 className="text-sm font-semibold text-[#221F1D]">Cijena i naplata</h3>
                  {appointment.status === 'zavrseno' && (
                    <span
                      className={`px-2 py-0.5 rounded-md text-[11px] font-semibold border ${payMeta.bg} ${payMeta.text} ${payMeta.border}`}
                    >
                      {payMeta.label}
                    </span>
                  )}
                </div>
                <p className="text-xs text-[#6E655F] mt-0.5 tabular-nums">
                  Račun: <strong>{formatBam(finalAmount)}</strong>
                  {appointment.discountBam ? ` (popust ${formatBam(appointment.discountBam)})` : ''}
                  {appointment.status === 'zavrseno' &&
                    ` · Plaćeno: ${formatBam(paidAmount)}${
                      debtAmount > 0 ? ` · Dug: ${formatBam(debtAmount)}` : ''
                    }`}
                </p>
              </div>
              <input
                aria-label="Osnovna cijena u KM"
                type="number"
                min={0}
                step={1}
                value={finalPrice}
                onChange={(e) => setFinalPrice(e.target.value)}
                className="w-24 min-h-[42px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/15 text-right text-sm font-bold text-[#221F1D] tabular-nums"
              />
            </div>

            {appointment.status === 'zavrseno' && debtAmount > 0 && (
              <div className="pt-2 border-t border-[#221F1D]/8 space-y-2">
                {!showFollowUpPay ? (
                  <button
                    type="button"
                    onClick={() => setShowFollowUpPay(true)}
                    className="min-h-[40px] px-4 rounded-xl bg-[#C4797F] text-white text-xs font-semibold cursor-pointer"
                  >
                    Evidentiraj naknadnu uplatu ({formatBam(debtAmount)})
                  </button>
                ) : (
                  <form onSubmit={handleSaveFollowUpPayment} className="space-y-2">
                    <div className="grid grid-cols-2 gap-2">
                      <input
                        type="number"
                        min={0.5}
                        max={debtAmount}
                        step={0.5}
                        value={payAmount}
                        onChange={(e) => setPayAmount(e.target.value)}
                        placeholder="Iznos (KM)"
                        className="min-h-[38px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs font-bold tabular-nums"
                      />
                      <select
                        value={payMethod}
                        onChange={(e) => setPayMethod(e.target.value as PaymentMethod)}
                        className="min-h-[38px] px-2.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs"
                      >
                        {(Object.keys(PAYMENT_METHOD_LABELS) as PaymentMethod[]).map((m) => (
                          <option key={m} value={m}>
                            {PAYMENT_METHOD_LABELS[m]}
                          </option>
                        ))}
                      </select>
                    </div>
                    <div className="flex items-center gap-2">
                      <input
                        type="text"
                        value={payNote}
                        onChange={(e) => setPayNote(e.target.value)}
                        placeholder="Napomena uplate (opcionalno)"
                        className="flex-1 min-h-[36px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs"
                      />
                      <button
                        type="submit"
                        className="min-h-[36px] px-3.5 rounded-xl bg-[#221F1D] text-white text-xs font-semibold cursor-pointer"
                      >
                        Naplati
                      </button>
                    </div>
                  </form>
                )}
              </div>
            )}
          </div>

          {/* Status & Delay */}
          <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-4 space-y-3">
            <div className="flex items-center justify-between gap-2">
              <h3 className="text-sm font-semibold text-[#221F1D]">Status termina</h3>
              <div className="flex items-center gap-1.5 text-xs">
                <span className="text-[#6E655F]">Kašnjenje:</span>
                <select
                  value={appointment.delayMinutes || 0}
                  onChange={(e) => void handleDelayChange(Number(e.target.value))}
                  className="px-2 py-1 rounded-lg bg-[#FAF7F2] border border-[#221F1D]/10 text-xs font-medium tabular-nums"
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
                        ? `${meta.bg} ${meta.border} ${meta.text} ring-1 ring-[#221F1D]/20`
                        : 'bg-[#FAF7F2] border-[#221F1D]/8 text-[#57514C] hover:bg-[#F3EDE3]'
                    }`}
                  >
                    <span className={`w-2 h-2 rounded-full shrink-0 ${meta.dot}`} />
                    <span className="truncate">{meta.label}</span>
                  </button>
                );
              })}
            </div>

            {showCancelPrompt && (
              <div className="rounded-xl bg-[#FBEAEA] border border-[#F2CACA] p-3 space-y-2">
                <p className="text-xs font-semibold text-[#9E2F2F]">
                  Razlog otkazivanja (opcionalno)
                </p>
                <div className="flex flex-wrap gap-1.5">
                  {['Klijentica javila na vrijeme', 'Bolest / spriječenost', 'Promjena termina'].map(
                    (preset) => (
                      <button
                        key={preset}
                        type="button"
                        onClick={() => setCancelReason(preset)}
                        className="px-2.5 py-1 rounded-lg bg-white border border-[#F2CACA] text-[11px] text-[#9E2F2F] cursor-pointer"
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
                  className="w-full min-h-[38px] px-3 rounded-xl bg-white border border-[#F2CACA] text-xs"
                />
                <div className="flex justify-end gap-2">
                  <button
                    type="button"
                    onClick={() => setShowCancelPrompt(false)}
                    className="min-h-[36px] px-3 rounded-lg bg-white text-xs text-[#6E655F] cursor-pointer"
                  >
                    Odustani
                  </button>
                  <button
                    type="button"
                    onClick={() => void handleConfirmCancellation()}
                    className="min-h-[36px] px-3.5 rounded-lg bg-[#C24B4B] text-white text-xs font-semibold cursor-pointer"
                  >
                    Potvrdi otkazivanje
                  </button>
                </div>
              </div>
            )}
          </div>

          {/* Expandable Treatment Details (Multiple Formulas + Repeat Previous Treatment) */}
          <div className="rounded-2xl bg-white border border-[#221F1D]/8 overflow-hidden">
            <button
              type="button"
              onClick={() => setShowTreatment((v) => !v)}
              className="w-full min-h-[52px] px-4 py-3 flex items-center justify-between text-left hover:bg-[#FAF7F2]/60 transition-colors cursor-pointer"
            >
              <div className="flex items-center gap-2.5">
                <Palette className="w-4 h-4 text-[#C4797F]" />
                <div>
                  <span className="text-sm font-semibold text-[#221F1D]">
                    Detalji tretmana ({formulas.length})
                  </span>
                  <p className="text-xs text-[#6E655F]">
                    Formule boje, oksidant, gramaža, vrijeme djelovanja i materijali
                  </p>
                </div>
              </div>
              {showTreatment ? (
                <ChevronUp className="w-5 h-5 text-[#6E655F]" />
              ) : (
                <ChevronDown className="w-5 h-5 text-[#6E655F]" />
              )}
            </button>

            {showTreatment && (
              <div className="p-4 pt-2 border-t border-[#221F1D]/8 space-y-4">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  {previousFormulaVisit ? (
                    <button
                      type="button"
                      onClick={handleRepeatPreviousFormula}
                      className="min-h-[38px] px-3 rounded-xl bg-[#F3EDE3] border border-[#B5915B]/30 text-xs font-semibold text-[#7D5B22] hover:bg-[#EAE1D3] flex items-center gap-1.5 cursor-pointer"
                    >
                      <RotateCcw className="w-3.5 h-3.5" />
                      Ponovi prethodni tretman ({formatDateDMY(previousFormulaVisit.date)})
                    </button>
                  ) : (
                    <span className="text-xs text-[#6E655F]">
                      Nema ranijih formula za kopiranje
                    </span>
                  )}

                  {formulas.length < 6 && (
                    <button
                      type="button"
                      onClick={() =>
                        setFormulas((prev) => [...prev, { ...EMPTY_TREATMENT }])
                      }
                      className="min-h-[38px] px-3 rounded-xl bg-[#F9EBEC] border border-[#EBCAD0] text-xs font-semibold text-[#8F3F46] flex items-center gap-1 cursor-pointer"
                    >
                      <Plus className="w-3.5 h-3.5" />
                      Dodaj još jednu formulu
                    </button>
                  )}
                </div>

                {formulas.map((t, idx) => (
                  <div
                    key={idx}
                    className="rounded-2xl bg-[#FAF7F2] border border-[#221F1D]/8 p-3.5 space-y-3"
                  >
                    <div className="flex items-center justify-between">
                      <span className="text-xs font-semibold text-[#8F3F46]">
                        Formula #{idx + 1}
                      </span>
                      {formulas.length > 1 && (
                        <button
                          type="button"
                          onClick={() =>
                            setFormulas((prev) => prev.filter((_, i) => i !== idx))
                          }
                          className="text-xs font-semibold text-[#9E2F2F] hover:underline cursor-pointer"
                        >
                          Ukloni
                        </button>
                      )}
                    </div>

                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                      <div>
                        <label className="block text-[11px] font-medium text-[#6E655F] mb-1">
                          Vrsta tretmana
                        </label>
                        <input
                          type="text"
                          value={t.treatmentType || ''}
                          onChange={(e) =>
                            updateFormulaField(idx, 'treatmentType', e.target.value)
                          }
                          placeholder="npr. Preliv / Izrast / Balayage"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#221F1D]/10 text-xs sm:text-sm"
                        />
                      </div>
                      <div>
                        <label className="block text-[11px] font-medium text-[#6E655F] mb-1">
                          Proizvođač / brend
                        </label>
                        <input
                          type="text"
                          value={t.dyeBrand}
                          onChange={(e) =>
                            updateFormulaField(idx, 'dyeBrand', e.target.value)
                          }
                          placeholder="npr. Keune / Alfaparf / L'Oréal"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#221F1D]/10 text-xs sm:text-sm"
                        />
                      </div>
                      <div>
                        <label className="block text-[11px] font-medium text-[#6E655F] mb-1">
                          Linija proizvoda
                        </label>
                        <input
                          type="text"
                          value={t.productLine || ''}
                          onChange={(e) =>
                            updateFormulaField(idx, 'productLine', e.target.value)
                          }
                          placeholder="npr. Tinta Color / So Pure"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#221F1D]/10 text-xs sm:text-sm"
                        />
                      </div>
                      <div>
                        <label className="block text-[11px] font-medium text-[#6E655F] mb-1">
                          Šifra nijanse
                        </label>
                        <input
                          type="text"
                          value={t.colorCode}
                          onChange={(e) =>
                            updateFormulaField(idx, 'colorCode', e.target.value)
                          }
                          placeholder="npr. 8.1 + 9.0"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#221F1D]/10 text-xs sm:text-sm"
                        />
                      </div>
                    </div>

                    <div>
                      <label className="block text-[11px] font-medium text-[#6E655F] mb-1">
                        Formula boje
                      </label>
                      <input
                        type="text"
                        value={t.colorFormula}
                        onChange={(e) =>
                          updateFormulaField(idx, 'colorFormula', e.target.value)
                        }
                        placeholder="npr. 30g 8.1 + 20g 9.0 + 2g korektor"
                        className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#221F1D]/10 text-xs sm:text-sm"
                      />
                    </div>

                    <div className="grid grid-cols-2 sm:grid-cols-3 gap-2.5">
                      <div>
                        <label className="block text-[11px] font-medium text-[#6E655F] mb-1">
                          Količina farbe (g)
                        </label>
                        <input
                          type="text"
                          value={t.dyeAmountGrams}
                          onChange={(e) =>
                            updateFormulaField(idx, 'dyeAmountGrams', e.target.value)
                          }
                          placeholder="50 g"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#221F1D]/10 text-xs sm:text-sm"
                        />
                      </div>
                      <div>
                        <label className="block text-[11px] font-medium text-[#6E655F] mb-1">
                          Jačina oksidanta
                        </label>
                        <input
                          type="text"
                          value={t.developerStrength}
                          onChange={(e) =>
                            updateFormulaField(idx, 'developerStrength', e.target.value)
                          }
                          placeholder="6% (20 vol)"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#221F1D]/10 text-xs sm:text-sm"
                        />
                      </div>
                      <div>
                        <label className="block text-[11px] font-medium text-[#6E655F] mb-1">
                          Količina oksidanta
                        </label>
                        <input
                          type="text"
                          value={t.developerAmountGrams}
                          onChange={(e) =>
                            updateFormulaField(idx, 'developerAmountGrams', e.target.value)
                          }
                          placeholder="75 ml"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#221F1D]/10 text-xs sm:text-sm"
                        />
                      </div>
                      <div>
                        <label className="block text-[11px] font-medium text-[#6E655F] mb-1">
                          Omjer miješanja
                        </label>
                        <input
                          type="text"
                          value={t.mixingRatio}
                          onChange={(e) =>
                            updateFormulaField(idx, 'mixingRatio', e.target.value)
                          }
                          placeholder="1:1.5"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#221F1D]/10 text-xs sm:text-sm"
                        />
                      </div>
                      <div className="col-span-2 sm:col-span-2">
                        <label className="block text-[11px] font-medium text-[#6E655F] mb-1">
                          Vrijeme djelovanja
                        </label>
                        <input
                          type="text"
                          value={t.processingTimeMinutes || ''}
                          onChange={(e) =>
                            updateFormulaField(idx, 'processingTimeMinutes', e.target.value)
                          }
                          placeholder="npr. 35 minuta"
                          className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#221F1D]/10 text-xs sm:text-sm"
                        />
                      </div>
                    </div>

                    <div>
                      <label className="block text-[11px] font-medium text-[#6E655F] mb-1">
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
                        className="w-full min-h-[40px] px-3 rounded-xl bg-white border border-[#221F1D]/10 text-xs sm:text-sm"
                      />
                    </div>

                    <div>
                      <label className="block text-[11px] font-medium text-[#6E655F] mb-1">
                        Napomena tretmana
                      </label>
                      <textarea
                        rows={2}
                        value={t.additionalNotes}
                        onChange={(e) =>
                          updateFormulaField(idx, 'additionalNotes', e.target.value)
                        }
                        placeholder="npr. Odličan hladan ton bez žutih odsjaja"
                        className="w-full px-3 py-2 rounded-xl bg-white border border-[#221F1D]/10 text-xs sm:text-sm"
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
              !confirmDelete ? (
                <button
                  type="button"
                  onClick={() => setConfirmDelete(true)}
                  className="min-h-[44px] px-4 rounded-xl border border-[#F2CACA] text-xs font-semibold text-[#9E2F2F] hover:bg-[#FBEAEA] flex items-center justify-center gap-1.5 cursor-pointer"
                >
                  <Trash2 className="w-4 h-4" />
                  Obriši termin
                </button>
              ) : (
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={() => void handleDelete()}
                    className="min-h-[44px] px-4 rounded-xl bg-[#C24B4B] text-white text-xs font-semibold cursor-pointer"
                  >
                    Potvrdi brisanje
                  </button>
                  <button
                    type="button"
                    onClick={() => setConfirmDelete(false)}
                    className="min-h-[44px] px-3 rounded-xl bg-white border border-[#221F1D]/10 text-xs text-[#6E655F] cursor-pointer"
                  >
                    Odustani
                  </button>
                </div>
              )
            ) : (
              <div />
            )}

            <button
              type="button"
              onClick={() => void handleSaveDetails()}
              className="min-h-[48px] px-6 rounded-xl bg-[#221F1D] text-white text-sm font-semibold hover:bg-[#383330] cursor-pointer"
            >
              Sačuvaj detalje
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
