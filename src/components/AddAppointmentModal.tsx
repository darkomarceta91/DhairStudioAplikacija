import React, { useEffect, useMemo, useState } from 'react';
import { AlertCircle, Check, Plus, Search, Sparkles, Trash2, UserCheck, X } from 'lucide-react';
import { useSalon } from '../context/SalonContext';
import {
  Appointment,
  AppointmentServiceItem,
  AppointmentStatus,
  TreatmentDetails,
} from '../types/salon';
import {
  formatBam,
  formatDateDMY,
  getAvailableStartSlots,
  getDaySlotStatuses,
  getEffectiveSchedule,
  getTodayISO,
  hasAppointmentConflict,
  isSlotInBreak,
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
    findCustomerByPhone,
    seedStarterSalon,
  } = useSalon();

  const activeEmployees = useMemo(() => employees.filter((e) => e.active), [employees]);
  const activeServices = useMemo(() => services.filter((s) => s.active), [services]);
  const [loadingServices, setLoadingServices] = useState(false);

  const [customerMode, setCustomerMode] = useState<'existing' | 'new'>('existing');
  const [customerSearch, setCustomerSearch] = useState('');
  const [selectedCustomerId, setSelectedCustomerId] = useState('');
  const [customerName, setCustomerName] = useState('');
  const [customerPhone, setCustomerPhone] = useState('');
  const [date, setDate] = useState(getTodayISO());
  const [startTime, setStartTime] = useState('10:00');
  const [selectedServices, setSelectedServices] = useState<AppointmentServiceItem[]>([]);
  const [pickerServiceId, setPickerServiceId] = useState(activeServices[0]?.id || '');
  const [durationMinutes, setDurationMinutes] = useState(45);
  const [priceBam, setPriceBam] = useState(30);
  const [employeeId, setEmployeeId] = useState(activeEmployees[0]?.id || '');
  const [status, setStatus] = useState<AppointmentStatus>('potvrdjeno');
  const [note, setNote] = useState('');
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [infoMsg, setInfoMsg] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!isOpen) return;
    setErrorMsg(null);
    setInfoMsg(null);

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
      setCustomerMode('existing');
      setSelectedCustomerId(editingAppointment.customerId);
      setCustomerName(editingAppointment.customerName);
      setCustomerPhone(editingAppointment.customerPhone);
      setDate(editingAppointment.date);
      setStartTime(editingAppointment.startTime);
      setSelectedServices(initList);
      setPickerServiceId(initList[0]?.serviceId || activeServices[0]?.id || '');
      setDurationMinutes(editingAppointment.durationMinutes);
      setPriceBam(editingAppointment.priceBam);
      setEmployeeId(editingAppointment.employeeId);
      setStatus(editingAppointment.status);
      setNote(editingAppointment.note);
      setCustomerSearch('');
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

      setCustomerMode('existing');
      setSelectedCustomerId(prefill?.customerId || '');
      setCustomerName(prefill?.customerName || '');
      setCustomerPhone(prefill?.customerPhone || '');
      setCustomerSearch('');
      setDate(prefill?.date || getTodayISO());
      setStartTime(prefill?.startTime || '10:00');
      setSelectedServices(preServices);
      setPickerServiceId(preServices[0]?.serviceId || defSrv?.id || 'custom-service');
      setDurationMinutes(sumDuration);
      setPriceBam(sumPrice);
      setEmployeeId(defEmpId);
      setStatus('potvrdjeno');
      setNote(prefill?.note || '');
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

  // If services just loaded while modal was open without prefill, sync first service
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
      setPriceBam(first.defaultPriceBam);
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

  const filteredCustomers = useMemo(() => {
    const q = customerSearch.trim().toLowerCase();
    if (!q) return customers.slice(0, 8);
    return customers.filter(
      (c) =>
        `${c.firstName} ${c.lastName}`.toLowerCase().includes(q) ||
        c.phone.toLowerCase().includes(q)
    );
  }, [customers, customerSearch]);

  const duplicatePhoneCustomer = useMemo(() => {
    if (editingAppointment || selectedCustomerId) return undefined;
    return findCustomerByPhone(customerPhone);
  }, [editingAppointment, selectedCustomerId, customerPhone, findCustomerByPhone]);

  const selectedEmployee = useMemo(
    () => employees.find((e) => e.id === employeeId),
    [employees, employeeId]
  );

  const effectiveSchedule = useMemo(
    () => getEffectiveSchedule(date, settings, selectedEmployee),
    [date, settings, selectedEmployee]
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
    () => slotStatuses.filter((s) => !s.conflict && !s.isBreak).length,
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

  const overlapsBreak = useMemo(() => {
    if (!startTime) return false;
    return isSlotInBreak(
      timeToMinutes(startTime),
      Math.max(15, durationMinutes),
      effectiveSchedule
    );
  }, [startTime, durationMinutes, effectiveSchedule]);

  const estimatedEndTime = useMemo(
    () => minutesToTime(timeToMinutes(startTime) + Math.max(15, durationMinutes)),
    [startTime, durationMinutes]
  );

  if (!isOpen) return null;

  const recalcFromServices = (list: AppointmentServiceItem[]) => {
    const totalDur = list.reduce((s, item) => s + item.durationMinutes, 0);
    const totalPrice = list.reduce((s, item) => s + item.priceBam, 0);
    if (totalDur > 0) setDurationMinutes(totalDur);
    setPriceBam(totalPrice);
  };

  const handleSelectExistingCustomer = (id: string) => {
    const c = customers.find((item) => item.id === id);
    if (!c) return;
    setSelectedCustomerId(c.id);
    setCustomerName(`${c.firstName} ${c.lastName}`.trim());
    setCustomerPhone(c.phone);
    setCustomerMode('existing');
  };

  const handlePrimaryServiceChange = (newServiceId: string) => {
    setPickerServiceId(newServiceId);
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

  const handleAddAdditionalService = () => {
    const srv = services.find((s) => s.id === pickerServiceId);
    if (!srv) return;
    const nextList = [
      ...selectedServices,
      {
        serviceId: srv.id,
        serviceName: srv.name,
        durationMinutes: srv.defaultDurationMinutes,
        priceBam: srv.defaultPriceBam,
      },
    ];
    setSelectedServices(nextList);
    recalcFromServices(nextList);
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
    setInfoMsg(`Predložen prvi slobodan termin: ${preferred} (do ${minutesToTime(timeToMinutes(preferred) + Math.max(15, durationMinutes))}).`);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (saving) return;
    setErrorMsg(null);

    const trimmedName = customerName.trim();
    const trimmedPhone = customerPhone.trim();

    if (!trimmedName) {
      setErrorMsg('Unesite ime i prezime klijentice.');
      return;
    }
    if (!trimmedPhone) {
      setErrorMsg('Unesite broj telefona klijentice.');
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
        `Odabrana zaposlena već ima termin u ${conflictApt.startTime} (${conflictApt.customerName}). Odaberite drugo vrijeme ili drugu zaposlenu.`
      );
      return;
    }

    setSaving(true);
    try {
      let finalCustomerId = selectedCustomerId;
      let finalCustomerName = trimmedName;
      let finalCustomerPhone = trimmedPhone;

      if (customerMode === 'new' || !finalCustomerId) {
        // Prevent duplicate client by phone if already in database
        const existingByPhone = findCustomerByPhone(trimmedPhone);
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

      const finalServicesList: AppointmentServiceItem[] =
        selectedServices.length > 0
          ? selectedServices
          : [
              {
                serviceId: pickerServiceId || 'custom-service',
                serviceName:
                  services.find((s) => s.id === pickerServiceId)?.name || 'Usluga salona',
                durationMinutes: Number(durationMinutes) || 30,
                priceBam: Number(priceBam) || 0,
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
        priceBam: Math.max(0, Number(priceBam) || 0),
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
    <div className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#221F1D]/45 backdrop-blur-xs p-0 sm:p-4">
      <div className="w-full sm:max-w-xl max-h-[92vh] bg-[#FAF7F2] rounded-t-3xl sm:rounded-3xl shadow-2xl border border-[#221F1D]/10 flex flex-col overflow-hidden">
        {/* Header */}
        <div className="px-5 py-4 bg-white border-b border-[#221F1D]/8 flex items-center justify-between shrink-0">
          <div>
            <h2 className="font-display text-2xl font-semibold text-[#221F1D]">
              {editingAppointment ? 'Uredi termin' : 'Novi termin'}
            </h2>
            <p className="text-xs text-[#6E655F]">
              Brzo zakazivanje više usluga bez preklapanja termina
            </p>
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

        {/* Scrollable Form */}
        <form onSubmit={handleSubmit} className="flex-1 overflow-y-auto p-5 space-y-5">
          {errorMsg && (
            <div className="rounded-2xl bg-[#FBEAEA] border border-[#F2CACA] p-3.5 flex items-start gap-2.5 text-sm text-[#9E2F2F]">
              <AlertCircle className="w-5 h-5 shrink-0 mt-0.5" />
              <span>{errorMsg}</span>
            </div>
          )}

          {/* Customer Selector */}
          <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-4 space-y-3">
            <div className="flex items-center justify-between gap-2">
              <span className="text-sm font-semibold text-[#221F1D]">Klijentica</span>
              {!editingAppointment && (
                <div className="inline-flex p-0.5 bg-[#FAF7F2] rounded-xl border border-[#221F1D]/8">
                  <button
                    type="button"
                    onClick={() => setCustomerMode('existing')}
                    className={`min-h-[36px] px-3 rounded-lg text-xs font-medium cursor-pointer ${
                      customerMode === 'existing'
                        ? 'bg-[#221F1D] text-white'
                        : 'text-[#6E655F]'
                    }`}
                  >
                    Postojeća
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setCustomerMode('new');
                      setSelectedCustomerId('');
                      setCustomerName('');
                      setCustomerPhone('');
                    }}
                    className={`min-h-[36px] px-3 rounded-lg text-xs font-medium cursor-pointer ${
                      customerMode === 'new' ? 'bg-[#221F1D] text-white' : 'text-[#6E655F]'
                    }`}
                  >
                    Nova klijentica
                  </button>
                </div>
              )}
            </div>

            {customerMode === 'existing' && !editingAppointment && (
              <div className="space-y-2">
                <div className="relative">
                  <Search className="w-4 h-4 text-[#6E655F] absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input
                    type="text"
                    value={customerSearch}
                    onChange={(e) => setCustomerSearch(e.target.value)}
                    placeholder="Pretraži klijenticu po imenu ili telefonu..."
                    className="w-full min-h-[44px] pl-10 pr-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm text-[#221F1D] placeholder:text-[#6E655F] focus:outline-none focus:border-[#C4797F]"
                  />
                </div>
                <div className="flex flex-wrap gap-1.5 max-h-28 overflow-y-auto">
                  {filteredCustomers.map((c) => {
                    const active = selectedCustomerId === c.id;
                    return (
                      <button
                        key={c.id}
                        type="button"
                        onClick={() => handleSelectExistingCustomer(c.id)}
                        className={`min-h-[38px] px-3 rounded-xl text-xs font-medium border transition-colors cursor-pointer ${
                          active
                            ? 'bg-[#F9EBEC] border-[#C4797F] text-[#221F1D]'
                            : 'bg-[#FAF7F2] border-[#221F1D]/8 text-[#57514C] hover:bg-[#F3EDE3]'
                        }`}
                      >
                        {c.firstName} {c.lastName} · {c.phone}
                      </button>
                    );
                  })}
                </div>
              </div>
            )}

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-xs font-medium text-[#6E655F] mb-1">
                  Ime i prezime
                </label>
                <input
                  type="text"
                  value={customerName}
                  onChange={(e) => setCustomerName(e.target.value)}
                  placeholder="npr. Ana Kovačević"
                  className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm text-[#221F1D] focus:outline-none focus:border-[#C4797F]"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-[#6E655F] mb-1">
                  Broj telefona
                </label>
                <input
                  type="tel"
                  value={customerPhone}
                  onChange={(e) => setCustomerPhone(e.target.value)}
                  placeholder="npr. 065 123 456"
                  className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm text-[#221F1D] focus:outline-none focus:border-[#C4797F]"
                />
              </div>
            </div>

            {duplicatePhoneCustomer && (
              <div className="rounded-xl bg-[#F3EDE3] border border-[#B5915B]/30 px-3.5 py-2.5 flex flex-wrap items-center justify-between gap-2 text-xs">
                <span className="text-[#221F1D]">
                  Klijentica sa ovim brojem već postoji:{' '}
                  <strong>
                    {duplicatePhoneCustomer.firstName} {duplicatePhoneCustomer.lastName}
                  </strong>
                </span>
                <button
                  type="button"
                  onClick={() => handleSelectExistingCustomer(duplicatePhoneCustomer.id)}
                  className="min-h-[32px] px-3 rounded-lg bg-[#221F1D] text-white font-semibold flex items-center gap-1 cursor-pointer"
                >
                  <UserCheck className="w-3.5 h-3.5" />
                  Koristi postojeću
                </button>
              </div>
            )}
          </div>

          {/* Multi-Service + Duration + Price */}
          <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-4 space-y-3">
            <div>
              <div className="flex items-center justify-between gap-2 mb-1.5">
                <label className="block text-xs font-medium text-[#6E655F]">
                  Usluga ili više usluga ({activeServices.length})
                </label>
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
                    className="text-xs font-semibold text-[#C4797F] underline hover:text-[#9E2F2F] cursor-pointer"
                  >
                    {loadingServices ? 'Učitavanje...' : 'Učitaj katalog usluga (17)'}
                  </button>
                )}
              </div>

              <div className="flex items-center gap-2">
                <select
                  value={pickerServiceId}
                  onChange={(e) => handlePrimaryServiceChange(e.target.value)}
                  className="flex-1 min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm font-medium text-[#221F1D] focus:outline-none focus:border-[#C4797F]"
                >
                  {activeServices.length === 0 ? (
                    <option value="custom-service">Usluga salona (prilagođeno)</option>
                  ) : (
                    groupedServices.map(([cat, list]) => (
                      <optgroup key={cat} label={cat}>
                        {list.map((srv) => (
                          <option key={srv.id} value={srv.id}>
                            {srv.name} ({srv.defaultDurationMinutes} min ·{' '}
                            {formatBam(srv.defaultPriceBam)})
                          </option>
                        ))}
                      </optgroup>
                    ))
                  )}
                </select>
                {activeServices.length > 0 && (
                  <button
                    type="button"
                    onClick={handleAddAdditionalService}
                    title="Dodaj još jednu uslugu u ovaj termin"
                    className="min-h-[44px] px-3 rounded-xl bg-[#F3EDE3] border border-[#B5915B]/30 text-xs font-semibold text-[#221F1D] hover:bg-[#EAE1D3] flex items-center gap-1 whitespace-nowrap shrink-0 cursor-pointer"
                  >
                    <Plus className="w-4 h-4" />
                    Dodaj još
                  </button>
                )}
              </div>

              {selectedServices.length > 0 && (
                <div className="mt-2.5 flex flex-wrap gap-1.5">
                  {selectedServices.map((item, idx) => (
                    <div
                      key={`${item.serviceId}-${idx}`}
                      className="inline-flex items-center gap-2 px-3 py-1.5 rounded-xl bg-[#F9EBEC] border border-[#EBCAD0] text-xs font-medium text-[#8F3F46]"
                    >
                      <span>
                        {item.serviceName} ({item.durationMinutes}m · {formatBam(item.priceBam)})
                      </span>
                      {selectedServices.length > 1 && (
                        <button
                          type="button"
                          onClick={() => handleRemoveServiceItem(idx)}
                          aria-label="Ukloni uslugu"
                          className="text-[#9E2F2F] hover:opacity-80 cursor-pointer"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      )}
                    </div>
                  ))}
                </div>
              )}
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <label className="block text-xs font-medium text-[#6E655F] mb-1">
                  Ukupno trajanje (min)
                </label>
                <input
                  type="number"
                  min={15}
                  step={15}
                  value={durationMinutes}
                  onChange={(e) => setDurationMinutes(Number(e.target.value))}
                  className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm text-[#221F1D] tabular-nums focus:outline-none focus:border-[#C4797F]"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-[#6E655F] mb-1">
                  Cijena (KM)
                </label>
                <input
                  type="number"
                  min={0}
                  step={1}
                  value={priceBam}
                  onChange={(e) => setPriceBam(Number(e.target.value))}
                  className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm text-[#221F1D] tabular-nums focus:outline-none focus:border-[#C4797F]"
                />
              </div>
            </div>
          </div>

          {/* Employee + Date + Available Slots */}
          <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-4 space-y-3">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-xs font-medium text-[#6E655F] mb-1">
                  Zaposlena
                </label>
                <select
                  value={employeeId}
                  onChange={(e) => setEmployeeId(e.target.value)}
                  className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm font-medium text-[#221F1D] focus:outline-none focus:border-[#C4797F]"
                >
                  {activeEmployees.map((emp) => (
                    <option key={emp.id} value={emp.id}>
                      {emp.name}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label className="block text-xs font-medium text-[#6E655F] mb-1">
                  Datum ({formatDateDMY(date)})
                </label>
                <input
                  type="date"
                  value={date}
                  onChange={(e) => setDate(e.target.value)}
                  className="w-full min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm text-[#221F1D] tabular-nums focus:outline-none focus:border-[#C4797F]"
                />
              </div>
            </div>

            <div className="space-y-2">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <label className="text-xs font-medium text-[#6E655F]">
                    Satnica ({freeSlotsCount} slobodno) · završetak oko{' '}
                    <strong className="text-[#221F1D] tabular-nums">{estimatedEndTime}</strong>
                  </label>
                </div>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={handleSuggestFirstFree}
                    className="min-h-[34px] px-2.5 rounded-lg bg-[#F9EBEC] border border-[#EBCAD0] text-[11px] font-semibold text-[#8F3F46] hover:bg-[#f4dce0] flex items-center gap-1 cursor-pointer"
                  >
                    <Sparkles className="w-3.5 h-3.5" />
                    Predloži prvi slobodan
                  </button>
                  <input
                    type="time"
                    value={startTime}
                    onChange={(e) => setStartTime(e.target.value)}
                    className="px-2.5 py-1 rounded-lg bg-[#FAF7F2] border border-[#221F1D]/10 text-xs font-semibold text-[#221F1D] tabular-nums"
                  />
                </div>
              </div>

              {infoMsg && (
                <p className="text-xs text-[#7D5B22] bg-[#F7F1E4] rounded-xl px-3 py-2">
                  {infoMsg}
                </p>
              )}

              {slotStatuses.length === 0 ? (
                <p className="text-xs text-[#9E2F2F] bg-[#FBEAEA] rounded-xl px-3 py-2">
                  Odabrana zaposlena ne radi na ovaj datum.
                </p>
              ) : (
                <div className="grid grid-cols-5 sm:grid-cols-6 gap-1.5 max-h-36 overflow-y-auto">
                  {slotStatuses.map(({ time, conflict, isBreak }) =>
                    conflict ? (
                      <button
                        key={time}
                        type="button"
                        onClick={() => setStartTime(time)}
                        title={`Zauzeto: ${conflict.customerName} (${conflict.startTime})`}
                        className={`min-h-[38px] rounded-xl text-xs font-semibold tabular-nums border transition-colors cursor-pointer ${
                          startTime === time
                            ? 'bg-[#DC2626] border-[#B91C1C] text-white'
                            : 'bg-[#FEE2E2] border-[#EF4444]/60 text-[#991B1B] hover:bg-[#FECACA]'
                        }`}
                      >
                        {time}
                      </button>
                    ) : isBreak ? (
                      <button
                        key={time}
                        type="button"
                        onClick={() => setStartTime(time)}
                        title="Pauza u radnom vremenu"
                        className={`min-h-[38px] rounded-xl text-xs font-semibold tabular-nums border transition-colors cursor-pointer ${
                          startTime === time
                            ? 'bg-[#D9822B] border-[#9C5314] text-white'
                            : 'bg-[#FDF1E4] border-[#F4D8B8] text-[#9C5314]'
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
                            ? 'bg-[#C4797F] text-white'
                            : 'bg-[#FAF7F2] border border-[#221F1D]/10 text-[#221F1D] hover:bg-[#F9EBEC]'
                        }`}
                      >
                        {time}
                      </button>
                    )
                  )}
                </div>
              )}

              {conflictApt && (
                <p className="mt-2 text-xs text-[#9E2F2F] font-medium">
                  Upozorenje: Vrijeme {startTime} se preklapa sa terminom za {conflictApt.customerName}{' '}
                  ({conflictApt.startTime}).
                </p>
              )}
              {!conflictApt && overlapsBreak && (
                <p className="mt-2 text-xs text-[#9C5314] font-medium">
                  Napomena: Odabrani termin zahvata vrijeme pauze ({effectiveSchedule.breakStart}–
                  {effectiveSchedule.breakEnd}).
                </p>
              )}
            </div>
          </div>

          {/* Note */}
          <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-4">
            <label className="block text-xs font-medium text-[#6E655F] mb-1">
              Kratka napomena (opcionalno)
            </label>
            <textarea
              rows={2}
              value={note}
              onChange={(e) => setNote(e.target.value)}
              placeholder="npr. Želi osvježenje pramenova i feniranje na ravno"
              className="w-full px-3.5 py-2.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm text-[#221F1D] focus:outline-none focus:border-[#C4797F]"
            />
          </div>

          {/* Footer Submit */}
          <div className="flex items-center gap-3 pt-1">
            <button
              type="button"
              onClick={onClose}
              className="min-h-[48px] px-5 rounded-xl bg-white border border-[#221F1D]/10 text-sm font-medium text-[#221F1D] hover:bg-[#F3EDE3] cursor-pointer"
            >
              Odustani
            </button>
            <button
              type="submit"
              disabled={saving}
              className="flex-1 min-h-[48px] px-5 rounded-xl bg-[#221F1D] text-white text-sm font-semibold hover:bg-[#383330] disabled:opacity-60 flex items-center justify-center gap-2 cursor-pointer"
            >
              <Check className="w-4 h-4" />
              {saving
                ? 'Čuvanje...'
                : editingAppointment
                ? 'Sačuvaj izmjene'
                : 'Sačuvaj termin'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
