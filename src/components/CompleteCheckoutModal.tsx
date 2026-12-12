import React, { useEffect, useMemo, useState } from 'react';
import { CalendarPlus, Check, Package, Plus, Sparkles, Trash2, X } from 'lucide-react';
import { useSalon } from '../context/SalonContext';
import {
  Appointment,
  AppointmentServiceItem,
  MaterialUsageEntry,
  PAYMENT_METHOD_LABELS,
  PaymentMethod,
  TreatmentDetails,
} from '../types/salon';
import {
  addDaysISO,
  formatBam,
  formatDateDMY,
  getAppointmentPaidAmount,
  getCurrentTimeHHMM,
} from '../utils/formatters';

interface CompleteCheckoutModalProps {
  appointment: Appointment | null;
  onClose: () => void;
  onCompleted: (msg: string, suggestedNextDate?: string) => void;
  onBookNextVisit: (prefill: { date: string; employeeId: string }) => void;
}

export const CompleteCheckoutModal: React.FC<CompleteCheckoutModalProps> = ({
  appointment,
  onClose,
  onCompleted,
  onBookNextVisit,
}) => {
  const { services, materials, completeTreatmentAndCheckout } = useSalon();

  const [selectedServices, setSelectedServices] = useState<AppointmentServiceItem[]>([]);
  const [extraServiceId, setExtraServiceId] = useState<string>('');
  const [discountBam, setDiscountBam] = useState<string>('0');
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>('gotovina');
  const [paidNowBam, setPaidNowBam] = useState<string>('0');
  const [paymentNote, setPaymentNote] = useState<string>('');
  const [materialUsages, setMaterialUsages] = useState<MaterialUsageEntry[]>([]);
  const [confirmMaterialDeduction, setConfirmMaterialDeduction] = useState(false);
  const [saving, setSaving] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [completedNextDate, setCompletedNextDate] = useState<string | null>(null);

  useEffect(() => {
    if (!appointment) return;
    setErrorMsg(null);
    setCompletedNextDate(null);

    const initialList: AppointmentServiceItem[] =
      appointment.services && appointment.services.length > 0
        ? appointment.services
        : [
            {
              serviceId: appointment.serviceId,
              serviceName: appointment.serviceName,
              durationMinutes: appointment.durationMinutes,
              priceBam: appointment.priceBam,
            },
          ];
    setSelectedServices(initialList);
    const activeFirst = services.find((s) => s.active);
    setExtraServiceId(activeFirst?.id || '');
    const initDiscount = appointment.discountBam || 0;
    setDiscountBam(String(initDiscount));

    const total = initialList.reduce((sum, s) => sum + s.priceBam, 0);
    const finalAmt = Math.max(0, total - initDiscount);
    const alreadyPaid = getAppointmentPaidAmount(appointment);
    const remaining = Math.max(0, finalAmt - alreadyPaid);

    setPaymentMethod(appointment.paymentMethod || 'gotovina');
    setPaidNowBam(String(remaining));
    setPaymentNote('');
    setMaterialUsages(appointment.materialUsages || []);
    setConfirmMaterialDeduction(false);
  }, [appointment, services]);

  const totalBasePrice = useMemo(
    () => selectedServices.reduce((sum, s) => sum + (Number(s.priceBam) || 0), 0),
    [selectedServices]
  );

  const numericDiscount = Math.max(0, Math.min(totalBasePrice, Number(discountBam) || 0));
  const finalAmount = Math.max(0, totalBasePrice - numericDiscount);
  const alreadyPaid = appointment ? getAppointmentPaidAmount(appointment) : 0;
  const remainingDue = Math.max(0, finalAmount - alreadyPaid);

  const suggestedNextVisitDate = useMemo(() => {
    if (!appointment) return undefined;
    let bestInterval = 0;
    for (const item of selectedServices) {
      const srv = services.find((s) => s.id === item.serviceId);
      if (srv && typeof srv.recommendedIntervalDays === 'number' && srv.recommendedIntervalDays > 0) {
        bestInterval = bestInterval === 0 ? srv.recommendedIntervalDays : Math.min(bestInterval, srv.recommendedIntervalDays);
      }
    }
    if (bestInterval <= 0) return undefined;
    return addDaysISO(appointment.date, bestInterval);
  }, [appointment, selectedServices, services]);

  useEffect(() => {
    setPaidNowBam(String(remainingDue));
  }, [remainingDue]);

  if (!appointment) return null;

  const handleAddExtraService = () => {
    const srv = services.find((s) => s.id === extraServiceId);
    if (!srv) return;
    setSelectedServices((prev) => [
      ...prev,
      {
        serviceId: srv.id,
        serviceName: srv.name,
        durationMinutes: srv.defaultDurationMinutes,
        priceBam: srv.defaultPriceBam,
      },
    ]);
  };

  const handleRemoveService = (idx: number) => {
    if (selectedServices.length <= 1) return;
    setSelectedServices((prev) => prev.filter((_, i) => i !== idx));
  };

  const handleAddMaterialRow = () => {
    if (materials.length === 0) return;
    const m = materials[0];
    setMaterialUsages((prev) => [
      ...prev,
      {
        materialId: m.id,
        materialName: `${m.brand} · ${m.name}`,
        quantityUsed: 1,
        unit: m.unit,
      },
    ]);
  };

  const handleConfirmCheckout = async (e: React.FormEvent) => {
    e.preventDefault();
    if (saving) return;
    setErrorMsg(null);
    setSaving(true);
    try {
      const formulas: TreatmentDetails[] | undefined =
        appointment.treatmentFormulas && appointment.treatmentFormulas.length > 0
          ? appointment.treatmentFormulas
          : appointment.treatmentDetails
          ? [appointment.treatmentDetails]
          : undefined;

      const res = await completeTreatmentAndCheckout({
        appointmentId: appointment.id,
        services: selectedServices,
        discountBam: numericDiscount,
        paidNowBam: Number(paidNowBam) || finalAmount,
        paymentMethod,
        paymentStatus: 'placeno',
        paymentNote,
        treatmentFormulas: formulas,
        materialUsages,
        confirmMaterialDeduction,
        nextVisitSuggestedDate: suggestedNextVisitDate,
      });

      const pointsMsg =
        res.pointsEarned > 0 ? ` (+${res.pointsEarned} bodova lojalnosti)` : '';
      onCompleted(
        `Tretman završen · Račun evidentiran${pointsMsg}.`,
        suggestedNextVisitDate
      );
      if (suggestedNextVisitDate) {
        setCompletedNextDate(suggestedNextVisitDate);
      } else {
        onClose();
      }
    } catch (err) {
      setErrorMsg(
        err instanceof Error ? err.message : 'Greška pri završavanju i naplati termina.'
      );
    } finally {
      setSaving(false);
    }
  };

  if (completedNextDate) {
    return (
      <div className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#141210]/50 backdrop-blur-xs p-0 sm:p-4">
        <div className="w-full sm:max-w-md bg-[#FAF8F4] rounded-t-3xl sm:rounded-3xl p-6 border border-[#C59B43]/30 shadow-2xl space-y-4 text-center">
          <div className="w-12 h-12 rounded-2xl bg-[#E9F5EE] text-[#1F6B3D] flex items-center justify-center mx-auto">
            <Sparkles className="w-6 h-6" />
          </div>
          <h2 className="font-display text-2xl font-semibold text-[#141210]">
            Tretman uspješno završen!
          </h2>
          <p className="text-sm text-[#4D463F]">
            Preporučeni datum naredne posjete za klijenticu{' '}
            <strong>{appointment.customerName}</strong> je{' '}
            <strong className="text-[#7A5A1B]">{formatDateDMY(completedNextDate)}.</strong>
          </p>
          <div className="flex flex-col sm:flex-row gap-2.5 pt-2">
            <button
              type="button"
              onClick={() => {
                const target = completedNextDate;
                onClose();
                onBookNextVisit({ date: target, employeeId: appointment.employeeId });
              }}
              className="flex-1 min-h-[48px] px-4 rounded-xl bg-[#B5892F] text-white text-sm font-semibold hover:bg-[#9A7222] flex items-center justify-center gap-2 cursor-pointer"
            >
              <CalendarPlus className="w-4 h-4" />
              Zakaži narednu posjetu
            </button>
            <button
              type="button"
              onClick={onClose}
              className="min-h-[48px] px-5 rounded-xl bg-white border border-[#141210]/12 text-sm font-medium text-[#141210] cursor-pointer"
            >
              Zatvori
            </button>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#141210]/50 backdrop-blur-xs p-0 sm:p-4">
      <div className="w-full sm:max-w-xl max-h-[92vh] bg-[#FAF8F4] rounded-t-3xl sm:rounded-3xl shadow-2xl border border-[#C59B43]/30 flex flex-col overflow-hidden">
        <div className="px-5 py-4 bg-white border-b border-[#C59B43]/20 flex items-center justify-between shrink-0">
          <div>
            <p className="text-xs font-semibold text-[#7A5A1B]">
              Završetak u {getCurrentTimeHHMM()} · {appointment.customerName}
            </p>
            <h2 className="font-display text-2xl font-semibold text-[#141210]">
              Završi tretman i naplati
            </h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Zatvori"
            className="min-w-[44px] min-h-[44px] rounded-xl bg-[#FAF8F4] border border-[#141210]/10 flex items-center justify-center text-[#141210] cursor-pointer"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <form onSubmit={handleConfirmCheckout} className="flex-1 overflow-y-auto p-5 space-y-4">
          {errorMsg && (
            <div className="rounded-2xl bg-[#141210] border border-[#C59B43]/60 p-3 text-xs text-[#FAF8F4]">
              {errorMsg}
            </div>
          )}

          {/* Services & Extra Service */}
          <div className="rounded-2xl bg-white border border-[#141210]/10 p-4 space-y-3">
            <h3 className="text-sm font-semibold text-[#141210]">Izvršene usluge</h3>
            <div className="space-y-2">
              {selectedServices.map((srv, idx) => (
                <div
                  key={`${srv.serviceId}-${idx}`}
                  className="flex items-center justify-between gap-2 bg-[#FAF8F4] rounded-xl px-3 py-2"
                >
                  <div className="min-w-0 flex-1">
                    <p className="text-sm font-medium text-[#141210] truncate">
                      {srv.serviceName}
                    </p>
                    <p className="text-xs text-[#6F675E] tabular-nums">
                      {srv.durationMinutes} min
                    </p>
                  </div>
                  <input
                    type="number"
                    min={0}
                    step={1}
                    value={srv.priceBam}
                    onChange={(e) => {
                      const val = Number(e.target.value) || 0;
                      setSelectedServices((prev) =>
                        prev.map((item, i) => (i === idx ? { ...item, priceBam: val } : item))
                      );
                    }}
                    className="w-24 min-h-[38px] px-2.5 rounded-lg bg-white border border-[#141210]/12 text-right text-sm font-bold tabular-nums"
                  />
                  <span className="text-xs text-[#6F675E]">KM</span>
                  {selectedServices.length > 1 && (
                    <button
                      type="button"
                      onClick={() => handleRemoveService(idx)}
                      className="p-1.5 text-[#141210] hover:bg-[#F5F2ED] rounded-lg cursor-pointer"
                      aria-label="Ukloni uslugu"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  )}
                </div>
              ))}
            </div>

            <div className="flex items-center gap-2 pt-1">
              <select
                value={extraServiceId}
                onChange={(e) => setExtraServiceId(e.target.value)}
                className="flex-1 min-w-0 min-h-[42px] px-3 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-xs sm:text-sm text-[#141210]"
              >
                {services
                  .filter((s) => s.active)
                  .map((s) => (
                    <option key={s.id} value={s.id}>
                      {s.name} ({formatBam(s.defaultPriceBam)})
                    </option>
                  ))}
              </select>
              <button
                type="button"
                onClick={handleAddExtraService}
                className="min-h-[42px] px-3 rounded-xl bg-[#F7F1E4] border border-[#DEC68E] text-xs font-semibold text-[#141210] flex items-center gap-1 whitespace-nowrap shrink-0 cursor-pointer"
              >
                <Plus className="w-4 h-4 shrink-0 text-[#B5892F]" />
                <span>Dodaj</span>
              </button>
            </div>
          </div>

          {/* Discount & Total */}
          <div className="rounded-2xl bg-white border border-[#141210]/10 p-4 space-y-3">
            <div className="flex items-center justify-between gap-4">
              <div>
                <label className="text-sm font-semibold text-[#141210]">Popust (KM)</label>
                <p className="text-xs text-[#6F675E]">Zbir usluga: {formatBam(totalBasePrice)}</p>
              </div>
              <input
                type="number"
                min={0}
                max={totalBasePrice}
                step={1}
                value={discountBam}
                onChange={(e) => setDiscountBam(e.target.value)}
                className="w-28 min-h-[42px] px-3 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-right text-sm font-bold tabular-nums"
              />
            </div>

            <div className="pt-2 border-t border-[#141210]/10 flex items-center justify-between">
              <span className="text-sm font-semibold text-[#141210]">Konačni račun</span>
              <span className="font-display text-2xl font-bold text-[#141210] tabular-nums">
                {formatBam(finalAmount)}
              </span>
            </div>
            {alreadyPaid > 0 && (
              <p className="text-xs text-[#1F6B3D] tabular-nums">
                Ranije uplaćeno: {formatBam(alreadyPaid)} · Preostalo: {formatBam(remainingDue)}
              </p>
            )}
          </div>

          {/* Payment Method (Always Paid) */}
          <div className="rounded-2xl bg-white border border-[#141210]/10 p-4 space-y-3">
            <h3 className="text-sm font-semibold text-[#141210]">Način plaćanja</h3>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-xs font-medium text-[#6F675E] mb-1">
                  Plaćeno putem
                </label>
                <select
                  value={paymentMethod}
                  onChange={(e) => setPaymentMethod(e.target.value as PaymentMethod)}
                  className="w-full min-h-[42px] px-3 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm"
                >
                  {(Object.keys(PAYMENT_METHOD_LABELS) as PaymentMethod[]).map((m) => (
                    <option key={m} value={m}>
                      {PAYMENT_METHOD_LABELS[m]}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label className="block text-xs font-medium text-[#6F675E] mb-1">
                  Napomena (opcionalno)
                </label>
                <input
                  type="text"
                  value={paymentNote}
                  onChange={(e) => setPaymentNote(e.target.value)}
                  placeholder="Napomena uz račun"
                  className="w-full min-h-[42px] px-3 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-xs"
                />
              </div>
            </div>
          </div>

          {/* Optional Material Consumption (Explicit User Confirmation Required) */}
          {materials.length > 0 && (
            <div className="rounded-2xl bg-white border border-[#141210]/10 p-4 space-y-3">
              <div className="flex items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  <Package className="w-4 h-4 text-[#B5892F]" />
                  <h3 className="text-sm font-semibold text-[#141210]">
                    Potrošeni materijal sa zaliha
                  </h3>
                </div>
                <button
                  type="button"
                  onClick={handleAddMaterialRow}
                  className="text-xs font-semibold text-[#7A5A1B] hover:underline cursor-pointer"
                >
                  + Dodaj artikal
                </button>
              </div>

              {materialUsages.length > 0 && (
                <div className="space-y-2">
                  {materialUsages.map((u, idx) => (
                    <div key={idx} className="flex items-center gap-2">
                      <select
                        value={u.materialId}
                        onChange={(e) => {
                          const mat = materials.find((m) => m.id === e.target.value);
                          if (!mat) return;
                          setMaterialUsages((prev) =>
                            prev.map((row, i) =>
                              i === idx
                                ? {
                                    ...row,
                                    materialId: mat.id,
                                    materialName: `${mat.brand} · ${mat.name}`,
                                    unit: mat.unit,
                                  }
                                : row
                            )
                          );
                        }}
                        className="flex-1 min-w-0 min-h-[38px] px-2.5 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-xs"
                      >
                        {materials.map((m) => (
                          <option key={m.id} value={m.id}>
                            {m.brand} · {m.name} ({m.quantity} {m.unit})
                          </option>
                        ))}
                      </select>
                      <input
                        type="number"
                        min={0}
                        step={0.5}
                        value={u.quantityUsed}
                        onChange={(e) => {
                          const qty = Math.max(0, Number(e.target.value) || 0);
                          setMaterialUsages((prev) =>
                            prev.map((row, i) => (i === idx ? { ...row, quantityUsed: qty } : row))
                          );
                        }}
                        className="w-20 min-h-[38px] px-2 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-xs text-right tabular-nums"
                      />
                      <span className="text-xs text-[#6F675E] w-8">{u.unit}</span>
                      <button
                        type="button"
                        onClick={() =>
                          setMaterialUsages((prev) => prev.filter((_, i) => i !== idx))
                        }
                        className="p-1.5 text-[#141210] cursor-pointer"
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    </div>
                  ))}
                  <label className="flex items-center gap-2 text-xs text-[#141210] pt-1 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={confirmMaterialDeduction}
                      onChange={(e) => setConfirmMaterialDeduction(e.target.checked)}
                      className="w-4 h-4 accent-[#B5892F]"
                    />
                    <span>Potvrđujem skidanje navedenih količina sa stanja zaliha</span>
                  </label>
                </div>
              )}
            </div>
          )}

          {suggestedNextVisitDate && (
            <div className="rounded-2xl bg-[#F7F1E4] border border-[#DEC68E] px-4 py-3 text-xs text-[#4D463F]">
              Preporuka za sljedeću posjetu:{' '}
              <strong className="text-[#141210]">{formatDateDMY(suggestedNextVisitDate)}.</strong>{' '}
              (prijedlog bez automatskog zakazivanja)
            </div>
          )}

          <div className="flex items-center gap-2.5 pt-1">
            <button
              type="button"
              onClick={onClose}
              className="min-h-[48px] px-4 rounded-xl bg-white border border-[#141210]/12 text-sm font-medium text-[#141210] whitespace-nowrap shrink-0 cursor-pointer"
            >
              Odustani
            </button>
            <button
              type="submit"
              disabled={saving}
              className="flex-1 min-w-0 min-h-[48px] px-4 rounded-xl bg-[#141210] border border-[#C59B43]/55 text-[#FAF8F4] text-sm font-semibold hover:bg-[#29241F] disabled:opacity-60 flex items-center justify-center gap-2 whitespace-nowrap cursor-pointer"
            >
              <Check className="w-4 h-4 text-[#E4C67D] shrink-0" />
              <span className="truncate">{saving ? 'Čuvanje...' : 'Završi i naplati'}</span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
