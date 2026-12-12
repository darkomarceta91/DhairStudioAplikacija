import React, { useEffect, useMemo, useState } from 'react';
import {
  AlertCircle,
  Award,
  Check,
  ChevronDown,
  ChevronUp,
  Edit3,
  Sparkles,
  Trash2,
  UserCheck,
  X,
} from 'lucide-react';
import { useSalon } from '../context/SalonContext';
import { DEFAULT_LOYALTY_SETTINGS } from '../data/seedData';
import {
  Appointment,
  AppointmentServiceItem,
  AppointmentStatus,
  TreatmentDetails,
} from '../types/salon';
import {
  addDaysISO,
  formatBam,
  formatDateDMY,
  getAvailableStartSlots,
  getDaySlotStatuses,
  getTodayISO,
  hasAppointmentConflict,
  minutesToTime,
  timeToMinutes,
} from '../utils/formatters';

export interface AppointmentModalPrefill {
  date?: string;
  startTime?: string;
  employeeId?: string;
  customerId?: string;
  customerName?: string;
  customerPhone?: string;
  services?: AppointmentServiceItem[];
  note?: string;
  treatmentFormulas?: TreatmentDetails[];
}

interface AddAppointmentModalProps {
  isOpen: boolean;
  editingAppointment?: Appointment | null;
  prefill?: AppointmentModalPrefill;
  onClose: () => void;
  onSaved: (message: string) => void;
}

export const AddAppointmentModal: React.FC<AddAppointmentModalProps> = ({
  isOpen,
  editingAppointment,
  prefill,
  onClose,
  onSaved,
}) => {
  const {
    customers,
    services,
    employees,
    appointments,
    settings,
    addAppointment,
    updateAppointment,
    addCustomer,
    addService,
    currentUser,
    findCustomerByPhone,
    seedStarterSalon,
  } = useSalon();

  const activeEmployees = useMemo(() => employees.filter((e) => e.active), [employees]);
  const activeServices = useMemo(() => services.filter((s) => s.active), [services]);
  const loyaltyCfg = settings.loyaltySettings || DEFAULT_LOYALTY_SETTINGS;
  const loyaltyThreshold = Math.max(1, loyaltyCfg.rewardThresholdPoints || 100);
  const loyaltyDiscountPct = Math.max(0, loyaltyCfg.rewardDiscountPercent || 15);
  const todayISO = getTodayISO();
  const tomorrowISO = useMemo(() => addDaysISO(todayISO, 1), [todayISO]);
  const dayAfterISO = useMemo(() => addDaysISO(todayISO, 2), [todayISO]);

  const [loadingServices, setLoadingServices] = useState(false);
  const [selectedCustomerId, setSelectedCustomerId] = useState('');
  const [customerName, setCustomerName] = useState('');
  const [customerPhone, setCustomerPhone] = useState('');
  const [nameFocused, setNameFocused] = useState(false);

  const [date, setDate] = useState(todayISO);
  const [startTime, setStartTime] = useState('10:00');
  const [selectedServices, setSelectedServices] = useState<AppointmentServiceItem[]>([]);
  const [pickerServiceId, setPickerServiceId] = useState(activeServices[0]?.id || '');
  const [durationMinutes, setDurationMinutes] = useState(45);
  const [priceInput, setPriceInput] = useState('30');
  const [employeeId, setEmployeeId] = useState(activeEmployees[0]?.id || '');
  const [status, setStatus] = useState<AppointmentStatus>('potvrdjeno');
  const [note, setNote] = useState('');
  const [showExtras, setShowExtras] = useState(false);

  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [infoMsg, setInfoMsg] = useState<string | null>(null);
  const [serviceInfoMsg, setServiceInfoMsg] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  // Inline service price editor ("Izmijeni")
  const [isEditingServicePrice, setIsEditingServicePrice] = useState(false);
  const [editServicePriceInput, setEditServicePriceInput] = useState('');
  const [savingServiceVariant, setSavingServiceVariant] = useState(false);

  useEffect(() => {
    if (!isOpen) return;
    const prevBodyOverflow = document.body.style.overflow;
    const prevHtmlOverflow = document.documentElement.style.overflow;
    const prevOverscroll = document.body.style.overscrollBehavior;
    document.body.style.overflow = 'hidden';
    document.documentElement.style.overflow = 'hidden';
    document.body.style.overscrollBehavior = 'none';
    return () => {
      document.body.style.overflow = prevBodyOverflow;
      document.documentElement.style.overflow = prevHtmlOverflow;
      document.body.style.overscrollBehavior = prevOverscroll;
    };
  }, [isOpen]);

  useEffect(() => {
    if (!isOpen) return;
    setErrorMsg(null);
    setInfoMsg(null);
    setServiceInfoMsg(null);
    setNameFocused(false);
    setIsEditingServicePrice(false);
    setEditServicePriceInput('');

    if (editingAppointment) {
      const initList: AppointmentServiceItem[] =
        editingAppointment.services && editingAppointment.services.length > 0
          ? editingAppointment.services
          : [
              {
                serviceId: editingAppointment.serviceId,
                serviceName: editingAppointment.serviceName,
                durationMinutes: editingAppointment.durationMinutes,
                priceBam: editingAppointment.priceBam,
              },
            ];
      setSelectedCustomerId(editingAppointment.customerId);
      setCustomerName(editingAppointment.customerName);
      setCustomerPhone(
        editingAppointment.customerPhone === 'Bez broja' ? '' : editingAppointment.customerPhone
      );
      setDate(editingAppointment.date);
      setStartTime(editingAppointment.startTime);
      setSelectedServices(initList);
      setPickerServiceId(initList[0]?.serviceId || activeServices[0]?.id || '');
      setDurationMinutes(editingAppointment.durationMinutes);
      setPriceInput(String(editingAppointment.priceBam));
      setEmployeeId(editingAppointment.employeeId);
      setStatus(editingAppointment.status);
      setNote(editingAppointment.note);
      setShowExtras(Boolean(editingAppointment.note));
    } else {
      const defSrv = activeServices[0];
      const preServices: AppointmentServiceItem[] =
        prefill?.services && prefill.services.length > 0
          ? prefill.services
          : defSrv
          ? [
              {
                serviceId: defSrv.id,
                serviceName: defSrv.name,
                durationMinutes: defSrv.defaultDurationMinutes,
                priceBam: defSrv.defaultPriceBam,
              },
            ]
          : [];
      const sumDuration =
        preServices.reduce((s, item) => s + item.durationMinutes, 0) || 45;
      const sumPrice = preServices.reduce((s, item) => s + item.priceBam, 0) || 30;
      const defEmpId = prefill?.employeeId || activeEmployees[0]?.id || 'emp-dragana';

      setSelectedCustomerId(prefill?.customerId || '');
      setCustomerName(prefill?.customerName || '');
      setCustomerPhone(
        prefill?.customerPhone && prefill.customerPhone !== 'Bez broja'
          ? prefill.customerPhone
          : ''
      );
      setDate(prefill?.date || getTodayISO());
      setStartTime(prefill?.startTime || '10:00');
      setSelectedServices(preServices);
      setPickerServiceId(preServices[0]?.serviceId || defSrv?.id || 'custom-service');
      setDurationMinutes(sumDuration);
      setPriceInput(String(sumPrice));
      setEmployeeId(defEmpId);
      setStatus('potvrdjeno');
      setNote(prefill?.note || '');
      setShowExtras(Boolean(prefill?.note));
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [
    isOpen,
    editingAppointment?.id,
    prefill?.date,
    prefill?.startTime,
    prefill?.employeeId,
    prefill?.customerId,
    prefill?.customerName,
  ]);

  useEffect(() => {
    if (!isOpen || editingAppointment) return;
    if (selectedServices.length === 0 && activeServices.length > 0) {
      const first = activeServices[0];
      setSelectedServices([
        {
          serviceId: first.id,
          serviceName: first.name,
          durationMinutes: first.defaultDurationMinutes,
          priceBam: first.defaultPriceBam,
        },
      ]);
      setPickerServiceId(first.id);
      setDurationMinutes(first.defaultDurationMinutes);
      setPriceInput(String(first.defaultPriceBam));
    }
  }, [isOpen, editingAppointment, selectedServices.length, activeServices]);

  const groupedServices = useMemo(() => {
    const groups = new Map<string, typeof activeServices>();
    for (const srv of activeServices) {
      const arr = groups.get(srv.category) || [];
      arr.push(srv);
      groups.set(srv.category, arr);
    }
    return Array.from(groups.entries());
  }, [activeServices]);

  // Live suggestions while typing customer name or phone
  const suggestedCustomers = useMemo(() => {
    if (editingAppointment || selectedCustomerId) return [];
    const qName = customerName.trim().toLowerCase();
    const qPhone = customerPhone.trim().toLowerCase();
    if (!qName && !qPhone) {
      return nameFocused ? customers.slice(0, 6) : [];
    }
    return customers
      .filter((c) => {
        const fullName = `${c.firstName} ${c.lastName}`.toLowerCase();
        const nameMatch = qName ? fullName.includes(qName) || c.phone.toLowerCase().includes(qName) : false;
        const phoneMatch = qPhone ? c.phone.toLowerCase().includes(qPhone) : false;
        return nameMatch || phoneMatch;
      })
      .slice(0, 6);
  }, [customers, customerName, customerPhone, editingAppointment, selectedCustomerId, nameFocused]);

  const duplicatePhoneCustomer = useMemo(() => {
    if (editingAppointment || selectedCustomerId) return undefined;
    return findCustomerByPhone(customerPhone);
  }, [editingAppointment, selectedCustomerId, customerPhone, findCustomerByPhone]);

  const selectedCustomerObj = useMemo(
    () => customers.find((c) => c.id === selectedCustomerId),
    [customers, selectedCustomerId]
  );

  const selectedHasLoyaltyQuota = Boolean(
    selectedCustomerObj &&
      loyaltyCfg.enabled &&
      (selectedCustomerObj.loyaltyPoints || 0) >= loyaltyThreshold
  );

  const selectedEmployee = useMemo(
    () => employees.find((e) => e.id === employeeId),
    [employees, employeeId]
  );

  const slotStatuses = useMemo(() => {
    return getDaySlotStatuses(
      appointments,
      date,
      selectedEmployee,
      Math.max(15, durationMinutes),
      settings,
      editingAppointment?.id
    );
  }, [appointments, date, selectedEmployee, durationMinutes, settings, editingAppointment]);

  const freeSlotsCount = useMemo(
    () => slotStatuses.filter((s) => !s.conflict).length,
    [slotStatuses]
  );

  const conflictApt = useMemo(() => {
    if (!employeeId || !date || !startTime) return null;
    return hasAppointmentConflict(appointments, {
      id: editingAppointment?.id,
      date,
      startTime,
      durationMinutes: Math.max(15, durationMinutes),
      employeeId,
    });
  }, [appointments, editingAppointment, date, startTime, durationMinutes, employeeId]);

  const estimatedEndTime = useMemo(
    () => minutesToTime(timeToMinutes(startTime) + Math.max(15, durationMinutes)),
    [startTime, durationMinutes]
  );

  if (!isOpen) return null;

  const numericPrice = Math.max(0, Number(priceInput) || 0);

  const recalcFromServices = (list: AppointmentServiceItem[]) => {
    const totalDur = list.reduce((s, item) => s + item.durationMinutes, 0);
    const totalPrice = list.reduce((s, item) => s + item.priceBam, 0);
    if (totalDur > 0) setDurationMinutes(totalDur);
    setPriceInput(String(totalPrice));
  };

  const handleSelectExistingCustomer = (id: string) => {
    const c = customers.find((item) => item.id === id);
    if (!c) return;
    setSelectedCustomerId(c.id);
    setCustomerName(`${c.firstName} ${c.lastName}`.trim());
    setCustomerPhone(c.phone === 'Bez broja' ? '' : c.phone);
    setNameFocused(false);
  };

  const handlePrimaryServiceChange = (newServiceId: string) => {
    setPickerServiceId(newServiceId);
    setIsEditingServicePrice(false);
    const srv = services.find((s) => s.id === newServiceId);
    if (!srv) return;
    const item: AppointmentServiceItem = {
      serviceId: srv.id,
      serviceName: srv.name,
      durationMinutes: srv.defaultDurationMinutes,
      priceBam: srv.defaultPriceBam,
    };
    const nextList =
      selectedServices.length <= 1
        ? [item]
        : [item, ...selectedServices.slice(1)];
    setSelectedServices(nextList);
    recalcFromServices(nextList);
  };

  const handleOpenServicePriceEdit = () => {
    if (isEditingServicePrice) {
      setIsEditingServicePrice(false);
      return;
    }
    const basePrice =
      selectedServices[0]?.priceBam ??
      services.find((s) => s.id === pickerServiceId)?.defaultPriceBam ??
      numericPrice;
    setEditServicePriceInput(String(basePrice));
    setIsEditingServicePrice(true);
  };

  const applyEditedServicePrice = async (rawPrice: string) => {
    const newPrice = Math.max(0, Number(rawPrice));
    if (!Number.isFinite(newPrice)) return null;

    const currentSrv = services.find((s) => s.id === pickerServiceId);
    const baseName = selectedServices[0]?.serviceName || currentSrv?.name || 'Usluga salona';
    const baseDuration =
      selectedServices[0]?.durationMinutes ||
      currentSrv?.defaultDurationMinutes ||
      Math.max(15, Number(durationMinutes) || 30);
    const baseCategory = currentSrv?.category || 'Šišanje';

    // Check if an identical service name + price already exists in catalog
    const existingMatch = services.find(
      (s) =>
        s.name.trim().toLowerCase() === baseName.trim().toLowerCase() &&
        Math.abs(s.defaultPriceBam - newPrice) < 0.01
    );

    let resolvedServiceId = existingMatch?.id || selectedServices[0]?.serviceId || pickerServiceId || 'custom-service';
    let savedToCatalog = false;

    if (!existingMatch && currentUser.role === 'owner') {
      try {
        const created = await addService({
          name: baseName,
          category: baseCategory,
          defaultDurationMinutes: baseDuration,
          defaultPriceBam: newPrice,
          active: true,
        });
        resolvedServiceId = created.id;
        savedToCatalog = true;
      } catch {
        // Still apply price to this appointment even if catalog write fails
      }
    }

    const updatedItem: AppointmentServiceItem = {
      serviceId: resolvedServiceId,
      serviceName: baseName,
      durationMinutes: baseDuration,
      priceBam: newPrice,
    };
    const nextList =
      selectedServices.length <= 1
        ? [updatedItem]
        : [updatedItem, ...selectedServices.slice(1)];

    setPickerServiceId(resolvedServiceId);
    setSelectedServices(nextList);
    recalcFromServices(nextList);
    setIsEditingServicePrice(false);

    if (savedToCatalog) {
      setServiceInfoMsg(
        `Nova cijena (${formatBam(newPrice)}) za "${baseName}" je zapamćena kao nova usluga za naredni put.`
      );
    } else if (existingMatch) {
      setServiceInfoMsg(`Odabrana je usluga "${baseName}" (${formatBam(newPrice)}).`);
    }
    return nextList;
  };

  const handleConfirmServicePriceEdit = async () => {
    if (savingServiceVariant) return;
    setSavingServiceVariant(true);
    try {
      await applyEditedServicePrice(editServicePriceInput);
    } finally {
      setSavingServiceVariant(false);
    }
  };

  const handleRemoveServiceItem = (idx: number) => {
    if (selectedServices.length <= 1) return;
    const nextList = selectedServices.filter((_, i) => i !== idx);
    setSelectedServices(nextList);
    recalcFromServices(nextList);
  };

  const handleSuggestFirstFree = () => {
    setErrorMsg(null);
    const available = getAvailableStartSlots(
      appointments,
      date,
      selectedEmployee,
      Math.max(15, durationMinutes),
      settings,
      editingAppointment?.id
    );
    if (available.length === 0) {
      setInfoMsg(
        `Nema slobodnih termina trajanja ${durationMinutes} min za ${formatDateDMY(date)}.`
      );
      return;
    }
    const today = getTodayISO();
    const nowMin = timeToMinutes(
      `${String(new Date().getHours()).padStart(2, '0')}:${String(
        new Date().getMinutes()
      ).padStart(2, '0')}`
    );
    const preferred =
      date === today
        ? available.find((slot) => timeToMinutes(slot) >= nowMin) || available[0]
        : available[0];
    setStartTime(preferred);
    setInfoMsg(
      `Predložen prvi slobodan termin: ${preferred} (do ${minutesToTime(
        timeToMinutes(preferred) + Math.max(15, durationMinutes)
      )}).`
    );
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (saving) return;
    setErrorMsg(null);

    const trimmedName = customerName.trim();
    const trimmedPhone = customerPhone.trim() || 'Bez broja';

    if (!trimmedName) {
      setErrorMsg('Upišite ime klijentice ili odaberite iz prijedloga.');
      return;
    }
    if (!employeeId) {
      setErrorMsg('Odaberite zaposlenu za ovaj termin.');
      return;
    }
    const cleanTime = startTime.trim().slice(0, 5);
    if (!/^\d{2}:\d{2}$/.test(cleanTime)) {
      setErrorMsg('Unesite ispravno vrijeme početka (npr. 10:00).');
      return;
    }
    if (conflictApt) {
      setErrorMsg(
        `Termin u ${conflictApt.startTime} je već zauzet (${conflictApt.customerName}). Odaberite drugo vrijeme.`
      );
      return;
    }

    setSaving(true);
    try {
      let finalCustomerId = selectedCustomerId;
      let finalCustomerName = trimmedName;
      let finalCustomerPhone = trimmedPhone;

      if (!finalCustomerId) {
        const existingByPhone =
          trimmedPhone !== 'Bez broja' ? findCustomerByPhone(trimmedPhone) : undefined;
        if (existingByPhone) {
          finalCustomerId = existingByPhone.id;
          finalCustomerName = `${existingByPhone.firstName} ${existingByPhone.lastName}`.trim();
          finalCustomerPhone = existingByPhone.phone;
        } else {
          const parts = trimmedName.split(/\s+/);
          const firstName = parts[0] || trimmedName;
          const lastName = parts.slice(1).join(' ');
          const created = await addCustomer({
            firstName,
            lastName,
            phone: trimmedPhone,
            notes: '',
            firstVisitDate: date,
          });
          finalCustomerId = created.id;
        }
      }

      let activeServicesList = selectedServices;
      let effectivePrice = numericPrice;
      if (isEditingServicePrice && editServicePriceInput.trim() !== '') {
        const applied = await applyEditedServicePrice(editServicePriceInput);
        if (applied && applied.length > 0) {
          activeServicesList = applied;
          effectivePrice = applied.reduce((s, item) => s + item.priceBam, 0);
        }
      }

      const finalServicesList: AppointmentServiceItem[] =
        activeServicesList.length > 0
          ? activeServicesList
          : [
              {
                serviceId: pickerServiceId || 'custom-service',
                serviceName:
                  services.find((s) => s.id === pickerServiceId)?.name || 'Usluga salona',
                durationMinutes: Number(durationMinutes) || 30,
                priceBam: effectivePrice,
              },
            ];

      const emp = employees.find((item) => item.id === employeeId);
      const joinedNames = finalServicesList.map((s) => s.serviceName).join(' + ');

      const payload = {
        customerId: finalCustomerId,
        customerName: finalCustomerName,
        customerPhone: finalCustomerPhone,
        date,
        startTime: cleanTime,
        durationMinutes: Math.max(15, Number(durationMinutes) || 30),
        serviceId: finalServicesList[0].serviceId,
        serviceName: joinedNames,
        services: finalServicesList,
        priceBam: effectivePrice,
        employeeId,
        employeeName: emp?.name || 'Dragana',
        status,
        note: note.trim(),
        treatmentDetails:
          editingAppointment?.treatmentDetails || prefill?.treatmentFormulas?.[0],
        treatmentFormulas:
          editingAppointment?.treatmentFormulas || prefill?.treatmentFormulas,
      };

      if (editingAppointment) {
        await updateAppointment(editingAppointment.id, payload);
        onSaved(`Termin za ${formatDateDMY(date)} u ${cleanTime} je ažuriran.`);
      } else {
        await addAppointment(payload);
        onSaved(`Termin za ${formatDateDMY(date)} u ${cleanTime} je sačuvan.`);
      }
      onClose();
    } catch (err) {
      let msg = 'Čuvanje nije uspjelo. Provjerite internet konekciju i pokušajte ponovo.';
      if (err instanceof Error) {
        try {
          const parsed = JSON.parse(err.message);
          if (parsed?.error) msg = `Greška pri čuvanju: ${parsed.error}`;
        } catch {
          msg = err.message || msg;
        }
      }
      setErrorMsg(msg);
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="fixed inset-0 z-[70] w-full h-[100dvh] bg-[#FAF8F4] flex flex-col overflow-hidden">
      {/* Static Pinned Top Header */}
      <div className="px-4 sm:px-6 py-3.5 bg-white border-b border-[#C59B43]/25 shrink-0">
        <div className="max-w-2xl mx-auto flex items-center justify-between gap-3">
          <div className="min-w-0">
            <h2 className="font-display text-2xl font-semibold text-[#141210] leading-tight">
              {editingAppointment ? 'Uredi termin' : 'Zakaži termin'}
            </h2>
            <p className="text-xs text-[#6F675E]">
              Upišite klijenticu, datum, vrijeme i uslugu
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Zatvori"
            className="min-w-[44px] min-h-[44px] rounded-xl bg-[#FAF8F4] border border-[#141210]/12 flex items-center justify-center text-[#141210] hover:bg-[#F7F1E4] shrink-0 cursor-pointer"
          >
            <X className="w-5 h-5" />
          </button>
        </div>
      </div>

      {/* Static Full-Screen Form with Internal Scroll & Sticky Bottom Bar */}
      <form onSubmit={handleSubmit} className="flex-1 min-h-0 flex flex-col overflow-hidden">
        <div className="flex-1 overflow-y-auto overscroll-contain p-4 sm:p-6">
          <div className="max-w-2xl mx-auto space-y-4">
            {errorMsg && (
              <div className="rounded-2xl bg-[#141210] border border-[#C59B43]/60 p-3.5 flex items-start gap-2.5 text-xs sm:text-sm text-[#FAF8F4]">
                <AlertCircle className="w-5 h-5 text-[#E4C67D] shrink-0 mt-0.5" />
                <span className="break-words">{errorMsg}</span>
              </div>
            )}

          {/* 1. KLIJENTICA — Unified Smart Type + Live Suggestions */}
          <div className="rounded-2xl bg-white border border-[#141210]/10 p-4 space-y-3">
            <div className="flex items-center justify-between gap-2">
              <span className="text-sm font-semibold text-[#141210]">1. Klijentica</span>
              {selectedCustomerId && !editingAppointment && (
                <button
                  type="button"
                  onClick={() => {
                    setSelectedCustomerId('');
                    setCustomerName('');
                    setCustomerPhone('');
                  }}
                  className="text-xs font-semibold text-[#7A5A1B] hover:underline whitespace-nowrap shrink-0 cursor-pointer"
                >
                  Promijeni klijenticu
                </button>
              )}
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div className="min-w-0">
                <label className="block text-xs font-medium text-[#6F675E] mb-1">
                  Ime i prezime
                </label>
                <input
                  type="text"
                  value={customerName}
                  onFocus={() => setNameFocused(true)}
                  onChange={(e) => {
                    setCustomerName(e.target.value);
                    if (selectedCustomerId) {
                      setSelectedCustomerId('');
                    }
                  }}
                  placeholder="Počnite kucati ime..."
                  className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm text-[#141210] placeholder:text-[#6F675E] focus:outline-none focus:border-[#C59B43]"
                />
              </div>

              <div className="min-w-0">
                <label className="block text-xs font-medium text-[#6F675E] mb-1">
                  Telefon (opcionalno)
                </label>
                <input
                  type="tel"
                  value={customerPhone}
                  onChange={(e) => {
                    setCustomerPhone(e.target.value);
                    if (selectedCustomerId) {
                      setSelectedCustomerId('');
                    }
                  }}
                  placeholder="npr. 065 123 456"
                  className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm text-[#141210] placeholder:text-[#6F675E] focus:outline-none focus:border-[#C59B43]"
                />
              </div>
            </div>

            {/* Live matching existing customers while typing */}
            {suggestedCustomers.length > 0 && (
              <div className="space-y-1.5 pt-1">
                <p className="text-[11px] font-medium text-[#6F675E]">
                  Postojeće klijentice (dodirnite za brz odabir):
                </p>
                <div className="flex flex-col gap-1.5 max-h-36 overflow-y-auto">
                  {suggestedCustomers.map((c) => {
                    const cPts = c.loyaltyPoints || 0;
                    const cQuota = loyaltyCfg.enabled && cPts >= loyaltyThreshold;
                    return (
                      <button
                        key={c.id}
                        type="button"
                        onClick={() => handleSelectExistingCustomer(c.id)}
                        className={`w-full min-h-[40px] px-3 py-2 rounded-xl text-left flex items-center justify-between gap-2 transition-colors cursor-pointer ${
                          cQuota
                            ? 'bg-[#F7F1E4] border-2 border-[#C59B43] hover:bg-[#EFE4CC]'
                            : 'bg-[#FAF8F4] border border-[#141210]/10 hover:bg-[#F7F1E4] hover:border-[#C59B43]'
                        }`}
                      >
                        <span className="text-xs sm:text-sm font-semibold text-[#141210] truncate flex items-center gap-1.5">
                          <span className="truncate">
                            {c.firstName} {c.lastName}
                          </span>
                          {cQuota && (
                            <span className="inline-flex items-center gap-0.5 text-[10px] font-bold text-[#7A5A1B] bg-[#EFE4CC] px-1.5 py-0.5 rounded shrink-0 tabular-nums">
                              <Award className="w-3 h-3 shrink-0" />
                              {cPts}
                            </span>
                          )}
                        </span>
                        <span className="text-xs text-[#6F675E] tabular-nums shrink-0">
                          {c.phone === 'Bez broja' ? 'Bez broja' : c.phone}
                        </span>
                      </button>
                    );
                  })}
                </div>
              </div>
            )}

            {selectedCustomerId && (
              <p className="text-xs font-medium text-[#1F6B3D] flex items-center gap-1.5">
                <UserCheck className="w-3.5 h-3.5 shrink-0" />
                <span>Odabrana postojeća klijentica iz baze</span>
              </p>
            )}

            {selectedHasLoyaltyQuota && selectedCustomerObj && (
              <div className="rounded-xl bg-[#F7F1E4] border-2 border-[#C59B43] px-3.5 py-2.5 flex items-center gap-2.5 text-xs text-[#7A5A1B]">
                <Award className="w-4 h-4 text-[#B5892F] shrink-0" />
                <div className="min-w-0">
                  <p className="font-bold text-[#141210]">
                    Ispunila kvotu lojalnosti ({selectedCustomerObj.loyaltyPoints || 0}/
                    {loyaltyThreshold} bod.)
                  </p>
                  <p className="text-[11px] text-[#7A5A1B]">
                    Ima pravo na {loyaltyDiscountPct}% popusta — termin će biti označen zlatnim
                    okvirom.
                  </p>
                </div>
              </div>
            )}

            {duplicatePhoneCustomer && (
              <div className="rounded-xl bg-[#F7F1E4] border border-[#C59B43]/35 px-3 py-2.5 flex flex-wrap items-center justify-between gap-2 text-xs">
                <span className="text-[#141210]">
                  Broj pripada:{' '}
                  <strong>
                    {duplicatePhoneCustomer.firstName} {duplicatePhoneCustomer.lastName}
                  </strong>
                </span>
                <button
                  type="button"
                  onClick={() => handleSelectExistingCustomer(duplicatePhoneCustomer.id)}
                  className="min-h-[34px] px-3 rounded-lg bg-[#141210] text-[#FAF8F4] font-semibold flex items-center gap-1 whitespace-nowrap shrink-0 cursor-pointer"
                >
                  <UserCheck className="w-3.5 h-3.5 text-[#E4C67D]" />
                  Odaberi
                </button>
              </div>
            )}
          </div>

          {/* 2. DATUM I VRIJEME — Intuitive Quick Pick + Direct Entry */}
          <div className="rounded-2xl bg-white border border-[#141210]/10 p-4 space-y-3">
            <span className="block text-sm font-semibold text-[#141210]">2. Datum i vrijeme</span>

            {/* Quick Date Buttons + Date Picker */}
            <div className="space-y-2">
              <div className="grid grid-cols-3 gap-1.5">
                <button
                  type="button"
                  onClick={() => setDate(todayISO)}
                  className={`min-h-[40px] px-2 rounded-xl text-xs font-semibold whitespace-nowrap transition-colors cursor-pointer ${
                    date === todayISO
                      ? 'bg-[#141210] text-[#E4C67D] border border-[#C59B43]/50'
                      : 'bg-[#FAF8F4] border border-[#141210]/10 text-[#4D463F]'
                  }`}
                >
                  Danas
                </button>
                <button
                  type="button"
                  onClick={() => setDate(tomorrowISO)}
                  className={`min-h-[40px] px-2 rounded-xl text-xs font-semibold whitespace-nowrap transition-colors cursor-pointer ${
                    date === tomorrowISO
                      ? 'bg-[#141210] text-[#E4C67D] border border-[#C59B43]/50'
                      : 'bg-[#FAF8F4] border border-[#141210]/10 text-[#4D463F]'
                  }`}
                >
                  Sutra
                </button>
                <button
                  type="button"
                  onClick={() => setDate(dayAfterISO)}
                  className={`min-h-[40px] px-2 rounded-xl text-xs font-semibold whitespace-nowrap transition-colors cursor-pointer ${
                    date === dayAfterISO
                      ? 'bg-[#141210] text-[#E4C67D] border border-[#C59B43]/50'
                      : 'bg-[#FAF8F4] border border-[#141210]/10 text-[#4D463F]'
                  }`}
                >
                  Prekosutra
                </button>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div className="min-w-0">
                  <label className="block text-xs font-medium text-[#6F675E] mb-1">
                    Datum ({formatDateDMY(date)})
                  </label>
                  <input
                    type="date"
                    value={date}
                    onChange={(e) => setDate(e.target.value)}
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm text-[#141210] tabular-nums focus:outline-none focus:border-[#C59B43]"
                  />
                </div>

                <div className="min-w-0">
                  <label className="block text-xs font-medium text-[#6F675E] mb-1">
                    Vrijeme početka (kraj oko {estimatedEndTime})
                  </label>
                  <div className="flex items-center gap-2">
                    <input
                      type="time"
                      value={startTime}
                      onChange={(e) => setStartTime(e.target.value)}
                      className="flex-1 min-w-0 min-h-[44px] px-3 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm font-semibold text-[#141210] tabular-nums focus:outline-none focus:border-[#C59B43]"
                    />
                    <button
                      type="button"
                      onClick={handleSuggestFirstFree}
                      className="min-h-[44px] px-3 rounded-xl bg-[#F7F1E4] border border-[#DEC68E] text-xs font-semibold text-[#7A5A1B] hover:bg-[#EFE4CC] flex items-center gap-1 whitespace-nowrap shrink-0 cursor-pointer"
                    >
                      <Sparkles className="w-3.5 h-3.5 text-[#B5892F] shrink-0" />
                      <span>Prvi slobodan</span>
                    </button>
                  </div>
                </div>
              </div>
            </div>

            {activeEmployees.length > 1 && (
              <div>
                <label className="block text-xs font-medium text-[#6F675E] mb-1">
                  Frizerka
                </label>
                <select
                  value={employeeId}
                  onChange={(e) => setEmployeeId(e.target.value)}
                  className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm font-medium text-[#141210] focus:outline-none focus:border-[#C59B43]"
                >
                  {activeEmployees.map((emp) => (
                    <option key={emp.id} value={emp.id}>
                      {emp.name}
                    </option>
                  ))}
                </select>
              </div>
            )}

            {infoMsg && (
              <p className="text-xs text-[#7A5A1B] bg-[#F7F1E4] border border-[#DEC68E] rounded-xl px-3 py-2">
                {infoMsg}
              </p>
            )}

            {/* Quick Tap Time Slots */}
            <div className="space-y-1.5">
              <div className="flex items-center justify-between text-xs text-[#6F675E]">
                <span>Brzi odabir satnice</span>
                <span className="tabular-nums">{freeSlotsCount} slobodno</span>
              </div>

              {slotStatuses.length === 0 ? (
                <p className="text-xs text-[#141210] bg-[#F5F2ED] border border-[#141210]/15 rounded-xl px-3 py-2">
                  Odabrana zaposlena ne radi na ovaj datum (možete ipak ručno upisati vrijeme iznad).
                </p>
              ) : (
                <div className="grid grid-cols-4 sm:grid-cols-6 gap-1.5 max-h-40 overflow-y-auto">
                  {slotStatuses.map(({ time, conflict }) =>
                    conflict ? (
                      <button
                        key={time}
                        type="button"
                        onClick={() => setStartTime(time)}
                        title={`Zauzeto: ${conflict.customerName} (${conflict.startTime})`}
                        className={`min-h-[38px] rounded-xl text-xs font-semibold tabular-nums border transition-colors cursor-pointer ${
                          startTime === time
                            ? 'bg-[#141210] border-[#C59B43] ring-2 ring-[#C59B43]/50 text-[#E4C67D]'
                            : 'bg-[#141210] border-[#C59B43]/40 text-[#E4C67D] hover:bg-[#29241F]'
                        }`}
                      >
                        {time}
                      </button>
                    ) : (
                      <button
                        key={time}
                        type="button"
                        onClick={() => setStartTime(time)}
                        className={`min-h-[38px] rounded-xl text-xs font-semibold tabular-nums transition-colors cursor-pointer ${
                          startTime === time
                            ? 'bg-[#B5892F] text-white'
                            : 'bg-[#FAF8F4] border border-[#141210]/12 text-[#141210] hover:bg-[#F7F1E4] hover:border-[#C59B43]'
                        }`}
                      >
                        {time}
                      </button>
                    )
                  )}
                </div>
              )}

              {conflictApt && (
                <p className="text-xs text-[#7A5A1B] font-semibold bg-[#F7F1E4] border border-[#DEC68E] rounded-xl px-3 py-2">
                  Upozorenje: Vrijeme {startTime} se preklapa sa terminom za {conflictApt.customerName} (
                  {conflictApt.startTime}).
                </p>
              )}
            </div>
          </div>

          {/* 3. USLUGA (i dodatno: cijena, trajanje, napomena) */}
          <div className="rounded-2xl bg-white border border-[#141210]/10 p-4 space-y-3">
            <div className="flex items-center justify-between gap-2">
              <span className="text-sm font-semibold text-[#141210]">3. Usluga</span>
              {activeServices.length < 10 && (
                <button
                  type="button"
                  disabled={loadingServices}
                  onClick={async () => {
                    setLoadingServices(true);
                    try {
                      await seedStarterSalon();
                    } catch {
                      setErrorMsg('Učitavanje usluga nije uspjelo. Provjerite konekciju.');
                    } finally {
                      setLoadingServices(false);
                    }
                  }}
                  className="text-xs font-semibold text-[#7A5A1B] underline hover:text-[#141210] whitespace-nowrap shrink-0 cursor-pointer"
                >
                  {loadingServices ? 'Učitavanje...' : 'Učitaj katalog (17)'}
                </button>
              )}
            </div>

            <div className="flex items-center gap-2">
              <select
                value={pickerServiceId}
                onChange={(e) => handlePrimaryServiceChange(e.target.value)}
                className="flex-1 min-w-0 min-h-[44px] px-3 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm font-medium text-[#141210] focus:outline-none focus:border-[#C59B43]"
              >
                {activeServices.length === 0 ? (
                  <option value="custom-service">Usluga salona (prilagođeno)</option>
                ) : (
                  groupedServices.map(([cat, list]) => (
                    <optgroup key={cat} label={cat}>
                      {list.map((srv) => (
                        <option key={srv.id} value={srv.id}>
                          {srv.name} ({srv.defaultDurationMinutes}m · {formatBam(srv.defaultPriceBam)})
                        </option>
                      ))}
                    </optgroup>
                  ))
                )}
              </select>
              <button
                type="button"
                onClick={handleOpenServicePriceEdit}
                className={`min-h-[44px] px-3.5 rounded-xl border text-xs font-semibold flex items-center gap-1.5 whitespace-nowrap shrink-0 cursor-pointer transition-colors ${
                  isEditingServicePrice
                    ? 'bg-[#141210] border-[#C59B43] text-[#E4C67D]'
                    : 'bg-[#F7F1E4] border-[#DEC68E] text-[#141210] hover:bg-[#EFE4CC]'
                }`}
              >
                <Edit3 className="w-4 h-4 shrink-0" />
                <span>Izmijeni</span>
              </button>
            </div>

            {isEditingServicePrice && (
              <div className="rounded-2xl bg-[#FAF8F4] border border-[#C59B43]/45 p-3.5 space-y-2.5">
                <div className="flex items-center justify-between gap-2">
                  <p className="text-xs font-semibold text-[#141210]">
                    Izmijeni cijenu za:{' '}
                    <span className="text-[#7A5A1B]">
                      {selectedServices[0]?.serviceName ||
                        services.find((s) => s.id === pickerServiceId)?.name ||
                        'Usluga salona'}
                    </span>
                  </p>
                </div>
                <div className="flex flex-wrap sm:flex-nowrap items-center gap-2">
                  <div className="flex items-center gap-2 flex-1 min-w-[140px]">
                    <input
                      type="number"
                      min={0}
                      step={1}
                      autoFocus
                      value={editServicePriceInput}
                      onChange={(e) => setEditServicePriceInput(e.target.value)}
                      placeholder="Nova cijena"
                      className="w-full min-h-[44px] px-3.5 rounded-xl bg-white border border-[#141210]/15 text-sm font-bold text-[#141210] tabular-nums focus:outline-none focus:border-[#C59B43]"
                    />
                    <span className="text-xs font-semibold text-[#6F675E] shrink-0">KM</span>
                  </div>
                  <button
                    type="button"
                    disabled={savingServiceVariant}
                    onClick={() => void handleConfirmServicePriceEdit()}
                    className="min-h-[44px] px-4 rounded-xl bg-[#B5892F] text-white text-xs font-semibold hover:bg-[#9A7222] disabled:opacity-60 whitespace-nowrap shrink-0 cursor-pointer"
                  >
                    {savingServiceVariant ? 'Čuvanje...' : 'Sačuvaj cijenu'}
                  </button>
                </div>
                <p className="text-[11px] text-[#6F675E]">
                  Nova cijena se odmah pamti kao nova usluga u listi za naredni put.
                </p>
              </div>
            )}

            {serviceInfoMsg && (
              <p className="text-xs text-[#1F6B3D] bg-[#E9F5EE] border border-[#B7DFC5] rounded-xl px-3 py-2">
                {serviceInfoMsg}
              </p>
            )}

            {selectedServices.length > 0 && (
              <div className="flex flex-wrap gap-1.5">
                {selectedServices.map((item, idx) => (
                  <div
                    key={`${item.serviceId}-${idx}`}
                    className="inline-flex items-center gap-2 px-3 py-1.5 rounded-xl bg-[#F7F1E4] border border-[#DEC68E] text-xs font-medium text-[#7A5A1B]"
                  >
                    <span>
                      {item.serviceName} ({item.durationMinutes}m · {formatBam(item.priceBam)})
                    </span>
                    {selectedServices.length > 1 && (
                      <button
                        type="button"
                        onClick={() => handleRemoveServiceItem(idx)}
                        aria-label="Ukloni uslugu"
                        className="text-[#141210] hover:opacity-75 shrink-0 cursor-pointer"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    )}
                  </div>
                ))}
              </div>
            )}

            {/* Collapsible Optional Price, Duration & Note */}
            <div className="pt-2 border-t border-[#141210]/10">
              <button
                type="button"
                onClick={() => setShowExtras((v) => !v)}
                className="w-full min-h-[40px] flex items-center justify-between gap-2 text-left text-xs font-semibold text-[#4D463F] hover:text-[#141210] cursor-pointer"
              >
                <span>
                  Dodatno: cijena ({formatBam(numericPrice)}), trajanje ({durationMinutes} min), napomena
                </span>
                {showExtras ? (
                  <ChevronUp className="w-4 h-4 shrink-0" />
                ) : (
                  <ChevronDown className="w-4 h-4 shrink-0" />
                )}
              </button>

              {showExtras && (
                <div className="mt-3 space-y-3">
                  <div className="grid grid-cols-2 gap-3">
                    <div>
                      <label className="block text-xs font-medium text-[#6F675E] mb-1">
                        Cijena (KM, opcionalno)
                      </label>
                      <input
                        type="number"
                        min={0}
                        step={1}
                        value={priceInput}
                        onChange={(e) => setPriceInput(e.target.value)}
                        placeholder="0"
                        className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm text-[#141210] tabular-nums focus:outline-none focus:border-[#C59B43]"
                      />
                    </div>
                    <div>
                      <label className="block text-xs font-medium text-[#6F675E] mb-1">
                        Trajanje (min)
                      </label>
                      <input
                        type="number"
                        min={15}
                        step={15}
                        value={durationMinutes}
                        onChange={(e) => setDurationMinutes(Number(e.target.value))}
                        className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm text-[#141210] tabular-nums focus:outline-none focus:border-[#C59B43]"
                      />
                    </div>
                  </div>

                  <div>
                    <label className="block text-xs font-medium text-[#6F675E] mb-1">
                      Kratka napomena (opcionalno)
                    </label>
                    <textarea
                      rows={2}
                      value={note}
                      onChange={(e) => setNote(e.target.value)}
                      placeholder="npr. Želi osvježenje pramenova i feniranje na ravno"
                      className="w-full px-3.5 py-2.5 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm text-[#141210] focus:outline-none focus:border-[#C59B43]"
                    />
                  </div>
                </div>
              )}
            </div>
          </div>
          </div>
        </div>

        {/* Static Pinned Bottom Submit Bar */}
        <div className="px-4 sm:px-6 py-3 bg-white border-t border-[#C59B43]/25 shrink-0 pb-safe">
          <div className="max-w-2xl mx-auto flex items-center gap-2.5">
            <button
              type="button"
              onClick={onClose}
              className="min-h-[48px] px-4 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm font-medium text-[#141210] hover:bg-[#F7F1E4] whitespace-nowrap shrink-0 cursor-pointer"
            >
              Odustani
            </button>
            <button
              type="submit"
              disabled={saving}
              className="flex-1 min-w-0 min-h-[48px] px-4 rounded-xl bg-[#141210] border border-[#C59B43]/55 text-[#FAF8F4] text-sm font-semibold hover:bg-[#29241F] disabled:opacity-60 flex items-center justify-center gap-2 whitespace-nowrap cursor-pointer"
            >
              <Check className="w-4 h-4 text-[#E4C67D] shrink-0" />
              <span>
                {saving
                  ? 'Čuvanje...'
                  : editingAppointment
                  ? 'Sačuvaj izmjene'
                  : 'Sačuvaj termin'}
              </span>
            </button>
          </div>
        </div>
      </form>
    </div>
  );
};
