import React, { useMemo, useRef, useState } from 'react';
import {
  AlertTriangle,
  ArrowLeft,
  Award,
  BarChart3,
  Bell,
  ChevronRight,
  Clock,
  CreditCard,
  Download,
  LogOut,
  Package,
  Plus,
  Scissors,
  Smartphone,
  Trash2,
  Upload,
  Users,
} from 'lucide-react';
import { BackupImportPreview, useSalon } from '../context/SalonContext';
import { DEFAULT_LOYALTY_SETTINGS, DEFAULT_SALON_HOURS } from '../data/seedData';
import { usePWAInstall } from '../hooks/usePWAInstall';
import {
  Employee,
  LoyaltySettings,
  MaterialItem,
  MoreSection,
  PAYMENT_METHOD_LABELS,
  ServiceCategory,
  ServiceItem,
} from '../types/salon';
import {
  addDaysISO,
  DAY_NAMES_FULL,
  formatBam,
  formatDateDMY,
  getAppointmentDebtAmount,
  getAppointmentFinalAmount,
  getAppointmentPaidAmount,
  getTodayISO,
  isActiveAppointment,
} from '../utils/formatters';
import {
  getNextUpcomingReminderPreview,
  getNotificationPermission,
  requestNotificationPermission,
  showSalonNotification,
} from '../utils/notifications';

interface MoreScreenProps {
  section: MoreSection;
  showBackToMenu?: boolean;
  onChangeSection: (s: MoreSection) => void;
  onNotify: (msg: string) => void;
}

const DEFAULT_SERVICE_CATEGORIES: ServiceCategory[] = [
  'Šišanje',
  'Feniranje',
  'Koloracija',
  'Pramenovi',
  'Njega',
  'Svečane frizure',
];

const MATERIAL_CATEGORIES = [
  'Boje za kosu',
  'Oksidanti',
  'Šamponi',
  'Balzami',
  'Maske',
  'Preparati za njegu',
  'Ostali potrošni materijal',
];

type StatsPeriod = 'danas' | 'sedmica' | 'mjesec' | 'godina' | 'sve';

export const MoreScreen: React.FC<MoreScreenProps> = ({
  section,
  showBackToMenu = true,
  onChangeSection,
  onNotify,
}) => {
  const {
    appointments,
    customers,
    services,
    employees,
    materials,
    settings,
    currentUser,
    firebaseUser,
    isOnline,
    signOutUser,
    recordFollowUpPayment,
    addService,
    updateService,
    deleteService,
    addEmployee,
    updateEmployee,
    addMaterial,
    updateMaterial,
    deleteMaterial,
    updateSettings,
    seedStarterSalon,
    seedSampleRecords,
    exportBackupJson,
    exportAppointmentsCsv,
    exportCustomersCsv,
    exportTreatmentsCsv,
    exportServicesCsv,
    exportEmployeesCsv,
    exportFinancesCsv,
    exportMaterialsCsv,
    previewBackupJson,
    importBackupJson,
  } = useSalon();

  const { isInstallable, isInstalled, isIOS, install } = usePWAInstall();
  const [notifPerm, setNotifPerm] = useState(getNotificationPermission());
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  // Backup preview confirmation state
  const [pendingImportJson, setPendingImportJson] = useState<string | null>(null);
  const [importPreview, setImportPreview] = useState<BackupImportPreview | null>(null);

  // Stats period
  const [statsPeriod, setStatsPeriod] = useState<StatsPeriod>('mjesec');

  // Service form state
  const [editingService, setEditingService] = useState<ServiceItem | null>(null);
  const [srvName, setSrvName] = useState('');
  const [srvDuration, setSrvDuration] = useState('45');
  const [srvPrice, setSrvPrice] = useState('30');
  const [srvCategory, setSrvCategory] = useState<ServiceCategory>('Šišanje');
  const [srvCustomCat, setSrvCustomCat] = useState('');
  const [srvInterval, setSrvInterval] = useState('');
  const [srvDescription, setSrvDescription] = useState('');
  const [srvFilterCat, setSrvFilterCat] = useState<ServiceCategory | 'Sve'>('Sve');
  const [loadingCatalog, setLoadingCatalog] = useState(false);

  // Employee form state
  const [showNewEmp, setShowNewEmp] = useState(false);
  const [empName, setEmpName] = useState('');
  const [empTitle, setEmpTitle] = useState('Frizer stilista');
  const [empPhone, setEmpPhone] = useState('');
  const [expandedEmpId, setExpandedEmpId] = useState<string | null>(null);

  // Material form & filter state
  const [matName, setMatName] = useState('');
  const [matBrand, setMatBrand] = useState('');
  const [matCat, setMatCat] = useState(MATERIAL_CATEGORIES[0]);
  const [matQty, setMatQty] = useState('1');
  const [matUnit, setMatUnit] = useState('kom');
  const [matMin, setMatMin] = useState('2');
  const [matPrice, setMatPrice] = useState('');
  const [matNotes, setMatNotes] = useState('');
  const [matFilter, setMatFilter] = useState<'sve' | 'nedostaju'>('sve');
  const [matCatFilter, setMatCatFilter] = useState<string>('Sve');
  const [restockTargetId, setRestockTargetId] = useState<string | null>(null);
  const [restockAddQty, setRestockAddQty] = useState('1');
  const [restockPrice, setRestockPrice] = useState('');

  // Loyalty form state
  const loyaltyCfg = settings.loyaltySettings || DEFAULT_LOYALTY_SETTINGS;
  const [loyaltyDraft, setLoyaltyDraft] = useState<LoyaltySettings>(loyaltyCfg);

  const isOwner = currentUser.role === 'owner';

  // Period-filtered business & finance analytics
  const analytics = useMemo(() => {
    const today = getTodayISO();
    const weekStart = addDaysISO(today, -6);
    const monthPrefix = today.slice(0, 7);
    const yearPrefix = today.slice(0, 4);

    const inPeriod = (dateStr: string) => {
      if (statsPeriod === 'danas') return dateStr === today;
      if (statsPeriod === 'sedmica') return dateStr >= weekStart && dateStr <= today;
      if (statsPeriod === 'mjesec') return dateStr.startsWith(monthPrefix);
      if (statsPeriod === 'godina') return dateStr.startsWith(yearPrefix);
      return true;
    };

    const periodAll = appointments.filter((a) => inPeriod(a.date));
    const activePeriod = periodAll.filter((a) => isActiveAppointment(a.status));
    const completedPeriod = periodAll.filter((a) => a.status === 'zavrseno');
    const cancelledCount = periodAll.filter((a) => a.status === 'otkazano').length;
    const noShowCount = periodAll.filter((a) => a.status === 'nije_dosao').length;

    let realizedRevenue = 0;
    let totalDiscounts = 0;
    let cashTotal = 0;
    let cardTotal = 0;
    let otherTotal = 0;
    const uniqueClientIds = new Set<string>();

    const serviceCounts = new Map<string, { name: string; count: number; revenue: number }>();
    const empCounts = new Map<string, { name: string; count: number; revenue: number }>();
    const productCounts = new Map<string, { name: string; count: number }>();

    for (const apt of activePeriod) {
      uniqueClientIds.add(apt.customerId);
      const paid = getAppointmentPaidAmount(apt);
      realizedRevenue += paid;
      totalDiscounts += apt.discountBam || 0;

      if (paid > 0) {
        if (apt.payments && apt.payments.length > 0) {
          for (const p of apt.payments) {
            if (p.method === 'gotovina') cashTotal += p.amountBam;
            else if (p.method === 'kartica') cardTotal += p.amountBam;
            else otherTotal += p.amountBam;
          }
        } else {
          const m = apt.paymentMethod || 'gotovina';
          if (m === 'kartica') cardTotal += paid;
          else if (m === 'drugo') otherTotal += paid;
          else cashTotal += paid;
        }
      }

      const srvItems =
        apt.services && apt.services.length > 0
          ? apt.services
          : [
              {
                serviceId: apt.serviceId,
                serviceName: apt.serviceName,
                durationMinutes: apt.durationMinutes,
                priceBam: getAppointmentFinalAmount(apt),
              },
            ];
      const itemPriceSum = srvItems.reduce((s, item) => s + item.priceBam, 0);
      for (const item of srvItems) {
        const share =
          itemPriceSum > 0 ? (item.priceBam / itemPriceSum) * paid : paid / srvItems.length;
        const curS = serviceCounts.get(item.serviceName) || {
          name: item.serviceName,
          count: 0,
          revenue: 0,
        };
        curS.count += 1;
        curS.revenue += share;
        serviceCounts.set(item.serviceName, curS);
      }

      const curE = empCounts.get(apt.employeeName) || {
        name: apt.employeeName,
        count: 0,
        revenue: 0,
      };
      curE.count += 1;
      curE.revenue += paid;
      empCounts.set(apt.employeeName, curE);

      if (apt.materialUsages) {
        for (const mu of apt.materialUsages) {
          const curP = productCounts.get(mu.materialName) || {
            name: mu.materialName,
            count: 0,
          };
          curP.count += mu.quantityUsed;
          productCounts.set(mu.materialName, curP);
        }
      }
      const formulas =
        apt.treatmentFormulas && apt.treatmentFormulas.length > 0
          ? apt.treatmentFormulas
          : apt.treatmentDetails
          ? [apt.treatmentDetails]
          : [];
      for (const f of formulas) {
        const label = [f.dyeBrand, f.productLine, f.colorCode].filter(Boolean).join(' · ');
        if (label) {
          const curP = productCounts.get(label) || { name: label, count: 0 };
          curP.count += 1;
          productCounts.set(label, curP);
        }
      }
    }

    const avgBill =
      completedPeriod.length > 0 ? realizedRevenue / completedPeriod.length : 0;

    // All unpaid / partially paid completed debts (across all dates)
    const unpaidDebts = appointments
      .filter((a) => a.status === 'zavrseno' && getAppointmentDebtAmount(a) > 0)
      .sort((a, b) => b.date.localeCompare(a.date));

    const totalDebtBam = unpaidDebts.reduce(
      (sum, a) => sum + getAppointmentDebtAmount(a),
      0
    );

    const inventorySpendBam = materials.reduce(
      (sum, m) => sum + (m.purchasePriceBam || 0),
      0
    );

    // Quick daily & monthly highlights for menu summary
    const todayRevenue = appointments
      .filter((a) => a.date === today && isActiveAppointment(a.status))
      .reduce((s, a) => s + getAppointmentPaidAmount(a), 0);
    const monthApts = appointments.filter(
      (a) => a.date.startsWith(monthPrefix) && isActiveAppointment(a.status)
    );
    const monthlyRevenue = monthApts.reduce((s, a) => s + getAppointmentPaidAmount(a), 0);

    return {
      todayRevenue,
      monthlyRevenue,
      monthlyCount: monthApts.length,
      realizedRevenue,
      avgBill,
      completedCount: completedPeriod.length,
      cancelledCount,
      noShowCount,
      uniqueClientsCount: uniqueClientIds.size,
      totalDiscounts,
      cashTotal,
      cardTotal,
      otherTotal,
      unpaidDebts,
      totalDebtBam,
      inventorySpendBam,
      popularServices: Array.from(serviceCounts.values()).sort((a, b) => b.revenue - a.revenue),
      employeeActivity: Array.from(empCounts.values()).sort((a, b) => b.revenue - a.revenue),
      topProducts: Array.from(productCounts.values())
        .sort((a, b) => b.count - a.count)
        .slice(0, 8),
    };
  }, [appointments, materials, statsPeriod]);

  const allServiceCategories = useMemo(() => {
    const set = new Set<string>(DEFAULT_SERVICE_CATEGORIES);
    for (const s of services) {
      if (s.category) set.add(s.category);
    }
    return Array.from(set);
  }, [services]);

  const downloadTextFile = (content: string, filename: string, mime: string) => {
    const blob = new Blob([content], { type: mime });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    URL.revokeObjectURL(url);
  };

  const handleSelectImportFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const text = await file.text();
    const preview = previewBackupJson(text);
    if (!preview.ok) {
      onNotify(preview.error || 'Greška pri čitanju kopije.');
    } else {
      setPendingImportJson(text);
      setImportPreview(preview);
    }
    e.target.value = '';
  };

  const handleConfirmImport = async () => {
    if (!pendingImportJson) return;
    const res = await importBackupJson(pendingImportJson);
    setPendingImportJson(null);
    setImportPreview(null);
    if (res.ok) {
      onNotify('Rezervna kopija je uspješno uvezena.');
    } else {
      onNotify(res.error || 'Greška pri uvozu.');
    }
  };

  const handleSaveService = (e: React.FormEvent) => {
    e.preventDefault();
    if (!srvName.trim()) return;
    const finalCat = srvCustomCat.trim() || srvCategory;
    const intervalNum = srvInterval.trim() ? Number(srvInterval) : undefined;

    if (editingService) {
      updateService(editingService.id, {
        name: srvName.trim(),
        defaultDurationMinutes: Number(srvDuration) || 30,
        defaultPriceBam: Number(srvPrice) || 0,
        category: finalCat,
        description: srvDescription.trim() || undefined,
        recommendedIntervalDays:
          intervalNum && Number.isFinite(intervalNum) ? intervalNum : undefined,
      });
      setEditingService(null);
      onNotify('Usluga je ažurirana.');
    } else {
      addService({
        name: srvName.trim(),
        defaultDurationMinutes: Number(srvDuration) || 30,
        defaultPriceBam: Number(srvPrice) || 0,
        category: finalCat,
        description: srvDescription.trim() || undefined,
        recommendedIntervalDays:
          intervalNum && Number.isFinite(intervalNum) ? intervalNum : undefined,
        active: true,
      });
      onNotify('Nova usluga je dodana.');
    }
    setSrvName('');
    setSrvDuration('45');
    setSrvPrice('30');
    setSrvCustomCat('');
    setSrvInterval('');
    setSrvDescription('');
  };

  const startEditService = (s: ServiceItem) => {
    setEditingService(s);
    setSrvName(s.name);
    setSrvDuration(String(s.defaultDurationMinutes));
    setSrvPrice(String(s.defaultPriceBam));
    setSrvCategory(s.category);
    setSrvCustomCat('');
    setSrvInterval(s.recommendedIntervalDays ? String(s.recommendedIntervalDays) : '');
    setSrvDescription(s.description || '');
  };

  const handleCreateEmployee = (e: React.FormEvent) => {
    e.preventDefault();
    if (!empName.trim()) return;
    addEmployee({
      name: empName.trim(),
      role: 'stylist',
      title: empTitle.trim() || 'Frizer stilista',
      phone: empPhone.trim(),
      avatar: '/src/assets/images/stylist_jelena_1796821300259.jpg',
      active: true,
      schedule: { ...DEFAULT_SALON_HOURS },
    });
    setEmpName('');
    setEmpPhone('');
    setShowNewEmp(false);
    onNotify('Nova zaposlena je dodana u tim.');
  };

  const handleAddMaterial = (e: React.FormEvent) => {
    e.preventDefault();
    if (!matName.trim()) return;
    const priceNum = matPrice.trim() ? Number(matPrice) : undefined;
    addMaterial({
      name: matName.trim(),
      brand: matBrand.trim() || 'Salon',
      category: matCat,
      quantity: Number(matQty) || 0,
      unit: matUnit,
      minThreshold: Number(matMin) || 1,
      purchasePriceBam:
        priceNum !== undefined && Number.isFinite(priceNum) ? priceNum : undefined,
      lastPurchaseDate: priceNum ? getTodayISO() : undefined,
      notes: matNotes.trim() || undefined,
    });
    setMatName('');
    setMatBrand('');
    setMatQty('1');
    setMatPrice('');
    setMatNotes('');
    onNotify('Artikal je dodan na stanje zaliha.');
  };

  const handleConfirmRestock = async (mat: MaterialItem) => {
    const addQty = Math.max(0, Number(restockAddQty) || 0);
    if (addQty <= 0) return;
    const addCost = restockPrice.trim() ? Number(restockPrice) : 0;
    await updateMaterial(mat.id, {
      quantity: Number((mat.quantity + addQty).toFixed(2)),
      lastPurchaseDate: getTodayISO(),
      purchasePriceBam:
        addCost > 0
          ? Number(((mat.purchasePriceBam || 0) + addCost).toFixed(2))
          : mat.purchasePriceBam,
    });
    setRestockTargetId(null);
    setRestockAddQty('1');
    setRestockPrice('');
    onNotify(`Nabavka evidentirana (+${addQty} ${mat.unit}).`);
  };

  const handleRequestNotif = async () => {
    const perm = await requestNotificationPermission();
    setNotifPerm(perm);
    if (perm === 'granted') {
      updateSettings({ notificationsEnabled: true });
      showSalonNotification(
        "D'Hair Studio – Termin za sat vremena!",
        'Podsjetnici za termine su uspješno aktivirani.'
      );
      onNotify('Obavijesti su uspješno uključene.');
    } else {
      onNotify('Dozvola za obavijesti nije odobrena u pregledniku.');
    }
  };

  const renderSectionHeader = (title: string, subtitle?: string) => (
    <div className="flex items-center justify-between gap-3">
      <div className="flex items-center gap-3">
        {showBackToMenu && (
          <button
            type="button"
            onClick={() => onChangeSection('menu')}
            className="min-w-[44px] min-h-[44px] rounded-xl bg-white border border-[#221F1D]/10 flex items-center justify-center text-[#221F1D] hover:bg-[#F3EDE3] cursor-pointer"
            aria-label="Nazad"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
        )}
        <div>
          <h1 className="font-display text-2xl sm:text-3xl font-semibold text-[#221F1D]">
            {title}
          </h1>
          {subtitle && <p className="text-xs sm:text-sm text-[#6E655F]">{subtitle}</p>}
        </div>
      </div>
    </div>
  );

  // SUBSCREEN: ANALITIKA I FINANSIJE
  if (section === 'analitika' || section === 'finansije') {
    const maxSrvRev = Math.max(1, ...analytics.popularServices.map((s) => s.revenue));
    const maxEmpRev = Math.max(1, ...analytics.employeeActivity.map((e) => e.revenue));

    return (
      <div className="space-y-5 pb-24 lg:pb-10">
        {renderSectionHeader(
          section === 'finansije' ? 'Finansije i naplata' : 'Statistika i finansije salona',
          'Ostvareni promet po uplatama, dugovanja, učinak tima i troškovi nabavke'
        )}

        {/* Period Filter */}
        <div className="flex items-center gap-1.5 overflow-x-auto pb-1">
          {(
            [
              ['danas', 'Danas'],
              ['sedmica', 'Sedmica'],
              ['mjesec', 'Mjesec'],
              ['godina', 'Godina'],
              ['sve', 'Sve'],
            ] as Array<[StatsPeriod, string]>
          ).map(([key, label]) => (
            <button
              key={key}
              type="button"
              onClick={() => setStatsPeriod(key)}
              className={`min-h-[40px] px-4 rounded-xl text-xs sm:text-sm font-medium whitespace-nowrap shrink-0 cursor-pointer ${
                statsPeriod === key
                  ? 'bg-[#221F1D] text-white'
                  : 'bg-white border border-[#221F1D]/10 text-[#6E655F] hover:text-[#221F1D]'
              }`}
            >
              {label}
            </button>
          ))}
        </div>

        {/* 4 KPI Cards */}
        <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">
          <div className="rounded-2xl bg-[#F3EDE3] border border-[#B5915B]/25 p-4">
            <p className="text-xs text-[#7D5B22] font-medium">Ostvareni promet</p>
            <p className="mt-1.5 font-display text-3xl font-semibold text-[#221F1D] tabular-nums">
              {formatBam(analytics.realizedRevenue)}
            </p>
            <p className="mt-1 text-xs text-[#6E655F]">Stvarno naplaćeno u periodu</p>
          </div>

          <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-4">
            <p className="text-xs text-[#6E655F]">Prosječan račun</p>
            <p className="mt-1.5 font-display text-3xl font-semibold text-[#221F1D] tabular-nums">
              {formatBam(analytics.avgBill)}
            </p>
            <p className="mt-1 text-xs text-[#6E655F]">
              {analytics.completedCount} završenih tretmana
            </p>
          </div>

          <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-4">
            <p className="text-xs text-[#6E655F]">Jedinstvene klijentice</p>
            <p className="mt-1.5 font-display text-3xl font-semibold text-[#C4797F] tabular-nums">
              {analytics.uniqueClientsCount}
            </p>
            <p className="mt-1 text-xs text-[#6E655F]">
              Otkazano: {analytics.cancelledCount} · Nije došla: {analytics.noShowCount}
            </p>
          </div>

          <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-4">
            <p className="text-xs text-[#6E655F]">Neplaćena dugovanja</p>
            <p className="mt-1.5 font-display text-3xl font-semibold text-[#9E2F2F] tabular-nums">
              {formatBam(analytics.totalDebtBam)}
            </p>
            <p className="mt-1 text-xs text-[#6E655F]">
              {analytics.unpaidDebts.length} otvorenih računa
            </p>
          </div>
        </div>

        {/* Payment Methods Breakdown & Separate Inventory Purchases */}
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-5 space-y-3">
            <div className="flex items-center gap-2">
              <CreditCard className="w-4 h-4 text-[#B5915B]" />
              <h2 className="font-display text-xl font-semibold text-[#221F1D]">
                Struktura uplata i popusti
              </h2>
            </div>
            <div className="grid grid-cols-3 gap-2.5 text-center">
              <div className="rounded-xl bg-[#FAF7F2] p-3">
                <p className="text-xs text-[#6E655F]">{PAYMENT_METHOD_LABELS.gotovina}</p>
                <p className="mt-1 text-base font-bold text-[#221F1D] tabular-nums">
                  {formatBam(analytics.cashTotal)}
                </p>
              </div>
              <div className="rounded-xl bg-[#FAF7F2] p-3">
                <p className="text-xs text-[#6E655F]">{PAYMENT_METHOD_LABELS.kartica}</p>
                <p className="mt-1 text-base font-bold text-[#221F1D] tabular-nums">
                  {formatBam(analytics.cardTotal)}
                </p>
              </div>
              <div className="rounded-xl bg-[#FAF7F2] p-3">
                <p className="text-xs text-[#6E655F]">{PAYMENT_METHOD_LABELS.drugo}</p>
                <p className="mt-1 text-base font-bold text-[#221F1D] tabular-nums">
                  {formatBam(analytics.otherTotal)}
                </p>
              </div>
            </div>
            <p className="text-xs text-[#6E655F] tabular-nums">
              Odobreni popusti u odabranom periodu:{' '}
              <strong className="text-[#221F1D]">{formatBam(analytics.totalDiscounts)}</strong>
            </p>
          </div>

          <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-5 space-y-2.5">
            <div className="flex items-center gap-2">
              <Package className="w-4 h-4 text-[#C4797F]" />
              <h2 className="font-display text-xl font-semibold text-[#221F1D]">
                Troškovi nabavke zaliha
              </h2>
            </div>
            <p className="font-display text-3xl font-semibold text-[#221F1D] tabular-nums">
              {formatBam(analytics.inventorySpendBam)}
            </p>
            <p className="text-xs text-[#6E655F]">
              Ukupno evidentirana nabavna vrijednost materijala (prikazano odvojeno od prometa
              usluga).
            </p>
          </div>
        </div>

        {/* Unpaid Debts List with 1-tap Settle */}
        {analytics.unpaidDebts.length > 0 && (
          <div className="rounded-2xl bg-white border border-[#F2CACA] p-5 space-y-3">
            <h2 className="font-display text-xl font-semibold text-[#9E2F2F]">
              Otvorena dugovanja klijentica ({analytics.unpaidDebts.length})
            </h2>
            <div className="space-y-2">
              {analytics.unpaidDebts.map((apt) => {
                const debt = getAppointmentDebtAmount(apt);
                return (
                  <div
                    key={apt.id}
                    className="rounded-xl bg-[#FAF7F2] border border-[#221F1D]/8 p-3.5 flex flex-wrap items-center justify-between gap-3"
                  >
                    <div>
                      <p className="text-sm font-semibold text-[#221F1D]">
                        {apt.customerName} · {formatDateDMY(apt.date)}
                      </p>
                      <p className="text-xs text-[#6E655F] tabular-nums">
                        {apt.serviceName} · Ukupno {formatBam(getAppointmentFinalAmount(apt))} ·
                        Dug <strong className="text-[#9E2F2F]">{formatBam(debt)}</strong>
                      </p>
                    </div>
                    <button
                      type="button"
                      onClick={async () => {
                        await recordFollowUpPayment(apt.id, debt, 'gotovina', 'Zatvaranje duga');
                        onNotify(`Dug od ${formatBam(debt)} za ${apt.customerName} je naplaćen.`);
                      }}
                      className="min-h-[38px] px-3.5 rounded-xl bg-[#221F1D] text-white text-xs font-semibold cursor-pointer"
                    >
                      Naplati u gotovini ({formatBam(debt)})
                    </button>
                  </div>
                );
              })}
            </div>
          </div>
        )}

        {/* Services & Employees Bar Charts */}
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-5 space-y-3">
            <h2 className="font-display text-xl font-semibold text-[#221F1D]">
              Promet po uslugama
            </h2>
            {analytics.popularServices.length === 0 ? (
              <p className="text-sm text-[#6E655F]">Nema podataka za odabrani period.</p>
            ) : (
              <div className="space-y-3">
                {analytics.popularServices.slice(0, 8).map((item) => {
                  const pct = Math.max(6, Math.round((item.revenue / maxSrvRev) * 100));
                  return (
                    <div key={item.name} className="space-y-1">
                      <div className="flex items-center justify-between text-xs sm:text-sm">
                        <span className="font-medium text-[#221F1D] truncate pr-2">
                          {item.name} ({item.count})
                        </span>
                        <span className="font-bold text-[#221F1D] tabular-nums shrink-0">
                          {formatBam(item.revenue)}
                        </span>
                      </div>
                      <div className="h-2 rounded-full bg-[#FAF7F2] overflow-hidden">
                        <div
                          className="h-full rounded-full bg-[#C4797F]"
                          style={{ width: `${pct}%` }}
                        />
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>

          <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-5 space-y-3">
            <h2 className="font-display text-xl font-semibold text-[#221F1D]">
              Promet po zaposlenima
            </h2>
            {analytics.employeeActivity.length === 0 ? (
              <p className="text-sm text-[#6E655F]">Nema podataka za odabrani period.</p>
            ) : (
              <div className="space-y-3">
                {analytics.employeeActivity.map((item) => {
                  const pct = Math.max(6, Math.round((item.revenue / maxEmpRev) * 100));
                  return (
                    <div key={item.name} className="space-y-1">
                      <div className="flex items-center justify-between text-xs sm:text-sm">
                        <span className="font-medium text-[#221F1D]">
                          {item.name} ({item.count} termina)
                        </span>
                        <span className="font-bold text-[#221F1D] tabular-nums">
                          {formatBam(item.revenue)}
                        </span>
                      </div>
                      <div className="h-2 rounded-full bg-[#FAF7F2] overflow-hidden">
                        <div
                          className="h-full rounded-full bg-[#B5915B]"
                          style={{ width: `${pct}%` }}
                        />
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        </div>

        {/* Most Used Products / Formulas */}
        {analytics.topProducts.length > 0 && (
          <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-5 space-y-3">
            <h2 className="font-display text-xl font-semibold text-[#221F1D]">
              Najčešće korišteni proizvodi i nijanse
            </h2>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
              {analytics.topProducts.map((p) => (
                <div
                  key={p.name}
                  className="rounded-xl bg-[#FAF7F2] px-3.5 py-2.5 flex items-center justify-between text-xs sm:text-sm"
                >
                  <span className="font-medium text-[#221F1D] truncate pr-2">{p.name}</span>
                  <span className="font-bold text-[#8F3F46] tabular-nums shrink-0">
                    {p.count}×
                  </span>
                </div>
              ))}
            </div>
          </div>
        )}
      </div>
    );
  }

  // SUBSCREEN: USLUGE I CJENOVNIK
  if (section === 'usluge') {
    const visibleServices =
      srvFilterCat === 'Sve'
        ? services
        : services.filter((s) => s.category === srvFilterCat);

    const handleLoadModernCatalog = async () => {
      setLoadingCatalog(true);
      try {
        await seedStarterSalon();
        onNotify('Moderan ženski cjenovnik (17 usluga) je uspješno učitan.');
      } catch {
        onNotify('Učitavanje kataloga nije uspjelo. Provjerite internet konekciju.');
      } finally {
        setLoadingCatalog(false);
      }
    };

    return (
      <div className="space-y-5 pb-24 lg:pb-10">
        {renderSectionHeader(
          'Usluge i cjenovnik',
          'Kategorije, opisi, preporučeni intervali ponavljanja i cijene u KM'
        )}

        {isOwner && (
          <div className="rounded-2xl bg-[#F3EDE3] border border-[#B5915B]/25 p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div>
              <p className="text-sm font-semibold text-[#221F1D]">
                Moderan ženski cjenovnik salona
              </p>
              <p className="text-xs text-[#6E655F]">
                Učitajte ili osvježite preporučenih 17 usluga (Balayage, AirTouch, Babylights,
                Olaplex, Keratin, Svečane frizure...)
              </p>
            </div>
            <button
              type="button"
              onClick={handleLoadModernCatalog}
              disabled={loadingCatalog}
              className="min-h-[44px] px-4 rounded-xl bg-[#221F1D] text-white text-xs sm:text-sm font-semibold hover:bg-[#383330] disabled:opacity-60 whitespace-nowrap shrink-0 cursor-pointer"
            >
              {loadingCatalog ? 'Učitavanje...' : 'Učitaj sve usluge (17)'}
            </button>
          </div>
        )}

        {isOwner ? (
          <form
            onSubmit={handleSaveService}
            className="rounded-2xl bg-white border border-[#221F1D]/8 p-4 space-y-3"
          >
            <h2 className="text-sm font-semibold text-[#221F1D]">
              {editingService ? `Uredi: ${editingService.name}` : 'Dodaj novu uslugu'}
            </h2>
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
              <input
                type="text"
                required
                value={srvName}
                onChange={(e) => setSrvName(e.target.value)}
                placeholder="Naziv usluge"
                className="min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm"
              />
              <select
                value={srvCategory}
                onChange={(e) => setSrvCategory(e.target.value)}
                className="min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm"
              >
                {allServiceCategories.map((c) => (
                  <option key={c} value={c}>
                    {c}
                  </option>
                ))}
              </select>
              <input
                type="number"
                min={15}
                step={15}
                value={srvDuration}
                onChange={(e) => setSrvDuration(e.target.value)}
                placeholder="Trajanje (min)"
                className="min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm tabular-nums"
              />
              <input
                type="number"
                min={0}
                step={1}
                value={srvPrice}
                onChange={(e) => setSrvPrice(e.target.value)}
                placeholder="Cijena (KM)"
                className="min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm tabular-nums"
              />
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
              <input
                type="text"
                value={srvCustomCat}
                onChange={(e) => setSrvCustomCat(e.target.value)}
                placeholder="Nova kategorija (opcionalno)"
                className="min-h-[42px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs sm:text-sm"
              />
              <input
                type="number"
                min={0}
                max={365}
                value={srvInterval}
                onChange={(e) => setSrvInterval(e.target.value)}
                placeholder="Preporučeni interval (dani, npr. 28)"
                className="min-h-[42px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs sm:text-sm tabular-nums"
              />
              <input
                type="text"
                value={srvDescription}
                onChange={(e) => setSrvDescription(e.target.value)}
                placeholder="Kratak opis usluge (opcionalno)"
                className="min-h-[42px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs sm:text-sm"
              />
            </div>

            <div className="flex items-center gap-2">
              <button
                type="submit"
                className="min-h-[44px] px-5 rounded-xl bg-[#221F1D] text-white text-sm font-semibold cursor-pointer"
              >
                {editingService ? 'Sačuvaj izmjenu' : 'Dodaj uslugu'}
              </button>
              {editingService && (
                <button
                  type="button"
                  onClick={() => {
                    setEditingService(null);
                    setSrvName('');
                    setSrvDescription('');
                    setSrvInterval('');
                  }}
                  className="min-h-[44px] px-4 rounded-xl bg-[#FAF7F2] text-sm cursor-pointer"
                >
                  Odustani
                </button>
              )}
            </div>
          </form>
        ) : (
          <div className="rounded-2xl bg-[#F3EDE3] p-4 text-xs text-[#6E655F]">
            Prijavljeni ste kao zaposlena. Za izmjenu cjenovnika prebacite profil na vlasnicu
            (Dragana).
          </div>
        )}

        {/* Category Filter Tabs */}
        <div className="flex items-center gap-1.5 overflow-x-auto pb-1">
          {(['Sve', ...allServiceCategories] as const).map((cat) => (
            <button
              key={cat}
              type="button"
              onClick={() => setSrvFilterCat(cat)}
              className={`min-h-[40px] px-3.5 rounded-xl text-xs font-medium whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                srvFilterCat === cat
                  ? 'bg-[#C4797F] text-white'
                  : 'bg-white border border-[#221F1D]/10 text-[#6E655F] hover:text-[#221F1D]'
              }`}
            >
              {cat}
            </button>
          ))}
        </div>

        <div className="space-y-2.5">
          {visibleServices.length === 0 ? (
            <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-6 text-center text-sm text-[#6E655F]">
              Nema usluga u ovoj kategoriji. Dodirnite &ldquo;Učitaj sve usluge (17)&rdquo; iznad
              ili dodajte novu uslugu.
            </div>
          ) : (
            visibleServices.map((srv) => (
              <div
                key={srv.id}
                className={`rounded-2xl border p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3 ${
                  srv.active
                    ? 'bg-white border-[#221F1D]/8'
                    : 'bg-[#EFECE8]/60 border-[#221F1D]/8 opacity-75'
                }`}
              >
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <h3 className="text-base font-semibold text-[#221F1D]">{srv.name}</h3>
                    <span className="text-xs text-[#6E655F]">· {srv.category}</span>
                    {!srv.active && (
                      <span className="text-[11px] font-semibold text-[#9E2F2F] bg-[#FBEAEA] px-2 py-0.5 rounded-md">
                        Arhivirana
                      </span>
                    )}
                  </div>
                  {srv.description && (
                    <p className="text-xs text-[#57514C] mt-0.5">{srv.description}</p>
                  )}
                  <p className="text-xs text-[#6E655F] tabular-nums mt-0.5">
                    Trajanje: {srv.defaultDurationMinutes} min · Cijena:{' '}
                    <span className="font-semibold text-[#221F1D]">
                      {formatBam(srv.defaultPriceBam)}
                    </span>
                    {srv.recommendedIntervalDays
                      ? ` · Preporučeno ponavljanje svakih ${srv.recommendedIntervalDays} dana`
                      : ''}
                  </p>
                </div>

                {isOwner && (
                  <div className="flex items-center gap-2 shrink-0">
                    <button
                      type="button"
                      onClick={() => updateService(srv.id, { active: !srv.active })}
                      className="min-h-[40px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs font-medium text-[#57514C] cursor-pointer"
                    >
                      {srv.active ? 'Arhiviraj' : 'Aktiviraj'}
                    </button>
                    <button
                      type="button"
                      onClick={() => startEditService(srv)}
                      className="min-h-[40px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs font-semibold text-[#221F1D] cursor-pointer"
                    >
                      Uredi
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        deleteService(srv.id);
                        onNotify('Usluga je uklonjena.');
                      }}
                      aria-label="Obriši uslugu"
                      className="min-w-[40px] min-h-[40px] rounded-xl bg-[#FBEAEA] text-[#9E2F2F] flex items-center justify-center cursor-pointer"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  </div>
                )}
              </div>
            ))
          )}
        </div>
      </div>
    );
  }

  // SUBSCREEN: OSOBLJE / ZAPOSLENE
  if (section === 'osoblje') {
    const today = getTodayISO();

    return (
      <div className="space-y-5 pb-24 lg:pb-10">
        {renderSectionHeader(
          'Zaposlene i radni rasporedi',
          'Upravljanje timom, statusom, smjenama i dnevnim pauzama'
        )}

        {isOwner && (
          <div className="flex justify-end">
            <button
              type="button"
              onClick={() => setShowNewEmp((v) => !v)}
              className="min-h-[44px] px-4 rounded-xl bg-[#221F1D] text-white text-sm font-medium flex items-center gap-2 cursor-pointer"
            >
              <Plus className="w-4 h-4" />
              Dodaj zaposlenu
            </button>
          </div>
        )}

        {showNewEmp && isOwner && (
          <form
            onSubmit={handleCreateEmployee}
            className="rounded-2xl bg-white border border-[#221F1D]/8 p-4 space-y-3"
          >
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
              <input
                type="text"
                required
                value={empName}
                onChange={(e) => setEmpName(e.target.value)}
                placeholder="Ime i prezime"
                className="min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm"
              />
              <input
                type="text"
                value={empTitle}
                onChange={(e) => setEmpTitle(e.target.value)}
                placeholder="Pozicija"
                className="min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm"
              />
              <input
                type="tel"
                value={empPhone}
                onChange={(e) => setEmpPhone(e.target.value)}
                placeholder="Telefon"
                className="min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm"
              />
            </div>
            <button
              type="submit"
              className="min-h-[44px] px-5 rounded-xl bg-[#C4797F] text-white text-sm font-semibold cursor-pointer"
            >
              Sačuvaj zaposlenu
            </button>
          </form>
        )}

        <div className="space-y-3">
          {employees.map((emp: Employee) => {
            const expanded = expandedEmpId === emp.id;
            const todayCount = appointments.filter(
              (a) =>
                a.date === today &&
                a.employeeId === emp.id &&
                isActiveAppointment(a.status)
            ).length;

            return (
              <div
                key={emp.id}
                className="rounded-2xl bg-white border border-[#221F1D]/8 p-4 space-y-3"
              >
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                  <div className="flex items-center gap-3.5">
                    <img
                      src={emp.avatar}
                      alt={emp.name}
                      referrerPolicy="no-referrer"
                      className="w-14 h-14 rounded-2xl object-cover shrink-0"
                    />
                    <div>
                      <div className="flex items-center gap-2">
                        <h3 className="text-base font-semibold text-[#221F1D]">{emp.name}</h3>
                        <span className="text-xs text-[#B5915B] font-medium">
                          {emp.role === 'owner' ? 'Vlasnica' : 'Zaposlena'}
                        </span>
                      </div>
                      <p className="text-xs text-[#6E655F]">
                        {emp.title} · {emp.phone}
                      </p>
                      <p className="text-xs text-[#57514C] mt-0.5">
                        Status: {emp.active ? 'Aktivna' : 'Neaktivna'} · Danas zakazano:{' '}
                        <strong className="tabular-nums">{todayCount}</strong>
                      </p>
                    </div>
                  </div>

                  {isOwner && (
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={() => setExpandedEmpId(expanded ? null : emp.id)}
                        className="min-h-[40px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs font-semibold text-[#221F1D] cursor-pointer"
                      >
                        {expanded ? 'Sakrij raspored' : 'Smjene i pauze'}
                      </button>
                      {emp.role !== 'owner' && (
                        <button
                          type="button"
                          onClick={() =>
                            updateEmployee(emp.id, { active: !emp.active })
                          }
                          className={`min-h-[40px] px-3.5 rounded-xl text-xs font-semibold cursor-pointer ${
                            emp.active
                              ? 'bg-[#EFECE8] text-[#57514C]'
                              : 'bg-[#F9EBEC] text-[#8F3F46]'
                          }`}
                        >
                          {emp.active ? 'Deaktiviraj' : 'Aktiviraj'}
                        </button>
                      )}
                    </div>
                  )}
                </div>

                {expanded && isOwner && (
                  <div className="pt-3 border-t border-[#221F1D]/8 space-y-2.5">
                    {[1, 2, 3, 4, 5, 6, 0].map((dow) => {
                      const sched = emp.schedule[dow] || {
                        enabled: false,
                        start: '09:00',
                        end: '20:00',
                      };
                      return (
                        <div
                          key={dow}
                          className="flex flex-wrap items-center justify-between gap-2 py-1.5 border-b border-[#221F1D]/6 last:border-b-0"
                        >
                          <label className="flex items-center gap-2 text-sm text-[#221F1D] min-w-[130px] cursor-pointer">
                            <input
                              type="checkbox"
                              checked={sched.enabled}
                              onChange={(e) =>
                                updateEmployee(emp.id, {
                                  schedule: {
                                    ...emp.schedule,
                                    [dow]: { ...sched, enabled: e.target.checked },
                                  },
                                })
                              }
                              className="w-4 h-4 accent-[#C4797F]"
                            />
                            {DAY_NAMES_FULL[dow]}
                          </label>
                          {sched.enabled ? (
                            <div className="flex flex-wrap items-center gap-2 text-xs">
                              <span className="text-[#6E655F]">Smjena:</span>
                              <input
                                type="time"
                                value={sched.start}
                                onChange={(e) =>
                                  updateEmployee(emp.id, {
                                    schedule: {
                                      ...emp.schedule,
                                      [dow]: { ...sched, start: e.target.value },
                                    },
                                  })
                                }
                                className="px-2 py-1 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 tabular-nums"
                              />
                              <span>–</span>
                              <input
                                type="time"
                                value={sched.end}
                                onChange={(e) =>
                                  updateEmployee(emp.id, {
                                    schedule: {
                                      ...emp.schedule,
                                      [dow]: { ...sched, end: e.target.value },
                                    },
                                  })
                                }
                                className="px-2 py-1 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 tabular-nums"
                              />
                              <span className="text-[#6E655F] ml-1">Pauza:</span>
                              <input
                                type="time"
                                value={sched.breakStart || ''}
                                onChange={(e) =>
                                  updateEmployee(emp.id, {
                                    schedule: {
                                      ...emp.schedule,
                                      [dow]: { ...sched, breakStart: e.target.value },
                                    },
                                  })
                                }
                                className="px-2 py-1 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 tabular-nums"
                              />
                              <span>–</span>
                              <input
                                type="time"
                                value={sched.breakEnd || ''}
                                onChange={(e) =>
                                  updateEmployee(emp.id, {
                                    schedule: {
                                      ...emp.schedule,
                                      [dow]: { ...sched, breakEnd: e.target.value },
                                    },
                                  })
                                }
                                className="px-2 py-1 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 tabular-nums"
                              />
                            </div>
                          ) : (
                            <span className="text-xs text-[#6E655F]">Neradni dan</span>
                          )}
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      </div>
    );
  }

  // SUBSCREEN: MATERIJALI / ZALIHE
  if (section === 'materijali') {
    const lowStockCount = materials.filter((m) => m.quantity <= m.minThreshold).length;
    const visibleMaterials = materials.filter((m) => {
      if (matFilter === 'nedostaju' && m.quantity > m.minThreshold) return false;
      if (matCatFilter !== 'Sve' && m.category !== matCatFilter) return false;
      return true;
    });

    return (
      <div className="space-y-5 pb-24 lg:pb-10">
        {renderSectionHeader(
          'Zalihe i materijali',
          'Praćenje boja, oksidanata, preparata, nabavki i upozorenja na niske zalihe'
        )}

        {isOwner && (
          <form
            onSubmit={handleAddMaterial}
            className="rounded-2xl bg-white border border-[#221F1D]/8 p-4 space-y-3"
          >
            <h2 className="text-sm font-semibold text-[#221F1D]">
              Dodaj proizvod / boju na zalihe
            </h2>
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5">
              <input
                type="text"
                required
                value={matName}
                onChange={(e) => setMatName(e.target.value)}
                placeholder="Naziv (npr. Tinta 9.1)"
                className="min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm"
              />
              <input
                type="text"
                value={matBrand}
                onChange={(e) => setMatBrand(e.target.value)}
                placeholder="Brend (npr. Keune)"
                className="min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm"
              />
              <select
                value={matCat}
                onChange={(e) => setMatCat(e.target.value)}
                className="min-h-[44px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm"
              >
                {MATERIAL_CATEGORIES.map((c) => (
                  <option key={c} value={c}>
                    {c}
                  </option>
                ))}
              </select>
            </div>
            <div className="grid grid-cols-2 sm:grid-cols-5 gap-2.5">
              <input
                type="number"
                min={0}
                step={0.5}
                value={matQty}
                onChange={(e) => setMatQty(e.target.value)}
                placeholder="Količina"
                className="min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm tabular-nums"
              />
              <select
                value={matUnit}
                onChange={(e) => setMatUnit(e.target.value)}
                className="min-h-[44px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm"
              >
                <option value="kom">kom</option>
                <option value="ml">ml</option>
                <option value="g">g</option>
                <option value="l">l</option>
              </select>
              <input
                type="number"
                min={0}
                value={matMin}
                onChange={(e) => setMatMin(e.target.value)}
                placeholder="Min. prag"
                className="min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm tabular-nums"
              />
              <input
                type="number"
                min={0}
                step={0.5}
                value={matPrice}
                onChange={(e) => setMatPrice(e.target.value)}
                placeholder="Nabavna cijena (KM)"
                className="min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm tabular-nums"
              />
              <input
                type="text"
                value={matNotes}
                onChange={(e) => setMatNotes(e.target.value)}
                placeholder="Napomena (opc.)"
                className="min-h-[44px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm"
              />
            </div>
            <div className="flex justify-end">
              <button
                type="submit"
                className="min-h-[44px] px-5 rounded-xl bg-[#221F1D] text-white text-sm font-semibold cursor-pointer"
              >
                Dodaj na stanje
              </button>
            </div>
          </form>
        )}

        {/* Filter Bar */}
        <div className="flex flex-wrap items-center justify-between gap-2.5">
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={() => setMatFilter('sve')}
              className={`min-h-[38px] px-3.5 rounded-xl text-xs font-semibold cursor-pointer ${
                matFilter === 'sve'
                  ? 'bg-[#221F1D] text-white'
                  : 'bg-white border border-[#221F1D]/10 text-[#6E655F]'
              }`}
            >
              Sve ({materials.length})
            </button>
            <button
              type="button"
              onClick={() => setMatFilter('nedostaju')}
              className={`min-h-[38px] px-3.5 rounded-xl text-xs font-semibold cursor-pointer ${
                matFilter === 'nedostaju'
                  ? 'bg-[#D9822B] text-white'
                  : 'bg-[#FDF1E4] border border-[#F4D8B8] text-[#9C5314]'
              }`}
            >
              Nedostaju ({lowStockCount})
            </button>
          </div>

          <select
            value={matCatFilter}
            onChange={(e) => setMatCatFilter(e.target.value)}
            className="min-h-[38px] px-3 rounded-xl bg-white border border-[#221F1D]/10 text-xs"
          >
            <option value="Sve">Sve kategorije</option>
            {MATERIAL_CATEGORIES.map((c) => (
              <option key={c} value={c}>
                {c}
              </option>
            ))}
          </select>
        </div>

        <div className="space-y-2.5">
          {visibleMaterials.length === 0 ? (
            <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-6 text-center text-sm text-[#6E655F]">
              Nema artikala koji odgovaraju odabranom filteru.
            </div>
          ) : (
            visibleMaterials.map((m) => {
              const isLow = m.quantity <= m.minThreshold;
              const isRestocking = restockTargetId === m.id;
              return (
                <div
                  key={m.id}
                  className={`rounded-2xl border p-4 space-y-2.5 ${
                    isLow ? 'bg-[#FDF1E4] border-[#F4D8B8]' : 'bg-white border-[#221F1D]/8'
                  }`}
                >
                  <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                    <div className="min-w-0">
                      <div className="flex items-center gap-2 flex-wrap">
                        <p className="text-sm font-semibold text-[#221F1D] truncate">
                          {m.brand} · {m.name}
                        </p>
                        <span className="text-[11px] text-[#6E655F]">· {m.category}</span>
                      </div>
                      <p className="text-xs text-[#6E655F] mt-0.5">
                        {isLow
                          ? 'Niske zalihe — potrebno dopuniti'
                          : `Minimalno stanje: ${m.minThreshold} ${m.unit}`}
                        {m.purchasePriceBam
                          ? ` · Nabavka: ${formatBam(m.purchasePriceBam)}`
                          : ''}
                        {m.lastPurchaseDate
                          ? ` (${formatDateDMY(m.lastPurchaseDate)})`
                          : ''}
                      </p>
                      {m.notes && (
                        <p className="text-[11px] text-[#57514C] mt-0.5">{m.notes}</p>
                      )}
                    </div>

                    <div className="flex items-center gap-2 shrink-0">
                      <button
                        type="button"
                        onClick={() =>
                          updateMaterial(m.id, {
                            quantity: Math.max(0, Number((m.quantity - 1).toFixed(2))),
                          })
                        }
                        title="Potrošnja (−1)"
                        className="min-w-[38px] min-h-[38px] rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-base font-bold cursor-pointer"
                      >
                        −
                      </button>
                      <span className="min-w-[60px] text-center text-sm font-bold text-[#221F1D] tabular-nums">
                        {m.quantity} {m.unit}
                      </span>
                      <button
                        type="button"
                        onClick={() => {
                          setRestockTargetId(isRestocking ? null : m.id);
                          setRestockAddQty('1');
                          setRestockPrice('');
                        }}
                        className="min-h-[38px] px-3 rounded-xl bg-[#221F1D] text-white text-xs font-semibold cursor-pointer"
                      >
                        Nabavka (+)
                      </button>
                      {isOwner && (
                        <button
                          type="button"
                          onClick={() => deleteMaterial(m.id)}
                          aria-label="Obriši materijal"
                          className="min-w-[38px] min-h-[38px] rounded-xl bg-[#FBEAEA] text-[#9E2F2F] flex items-center justify-center cursor-pointer"
                        >
                          <Trash2 className="w-4 h-4" />
                        </button>
                      )}
                    </div>
                  </div>

                  {isRestocking && (
                    <div className="pt-2 border-t border-[#221F1D]/10 flex flex-wrap items-center gap-2">
                      <input
                        type="number"
                        min={0.5}
                        step={0.5}
                        value={restockAddQty}
                        onChange={(e) => setRestockAddQty(e.target.value)}
                        placeholder={`Dodaj (${m.unit})`}
                        className="w-24 min-h-[36px] px-2.5 rounded-lg bg-white border border-[#221F1D]/15 text-xs font-bold tabular-nums"
                      />
                      <input
                        type="number"
                        min={0}
                        step={0.5}
                        value={restockPrice}
                        onChange={(e) => setRestockPrice(e.target.value)}
                        placeholder="Trošak nabavke (KM, opc.)"
                        className="w-44 min-h-[36px] px-2.5 rounded-lg bg-white border border-[#221F1D]/15 text-xs tabular-nums"
                      />
                      <button
                        type="button"
                        onClick={() => void handleConfirmRestock(m)}
                        className="min-h-[36px] px-3.5 rounded-lg bg-[#C4797F] text-white text-xs font-semibold cursor-pointer"
                      >
                        Potvrdi nabavku
                      </button>
                    </div>
                  )}
                </div>
              );
            })
          )}
        </div>
      </div>
    );
  }

  // SUBSCREEN: PROGRAM LOJALNOSTI
  if (section === 'lojalnost') {
    const topLoyalCustomers = [...customers]
      .filter((c) => (c.loyaltyPoints || 0) > 0)
      .sort((a, b) => (b.loyaltyPoints || 0) - (a.loyaltyPoints || 0))
      .slice(0, 10);

    return (
      <div className="space-y-5 pb-24 lg:pb-10">
        {renderSectionHeader(
          'Program lojalnosti',
          'Pravila sakupljanja bodova, prag nagrade i popusti za stalne klijentice'
        )}

        <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-5 space-y-4">
          <div className="flex items-center justify-between">
            <div>
              <h2 className="font-display text-xl font-semibold text-[#221F1D]">
                Pravila bodovanja i nagrada
              </h2>
              <p className="text-xs text-[#6E655F]">
                Bodovi se dodjeljuju isključivo nakon plaćene posjete (nikada na neplaćeni račun).
              </p>
            </div>
            <label className="flex items-center gap-2 cursor-pointer">
              <input
                type="checkbox"
                disabled={!isOwner}
                checked={loyaltyDraft.enabled}
                onChange={(e) =>
                  setLoyaltyDraft((prev) => ({ ...prev, enabled: e.target.checked }))
                }
                className="w-5 h-5 accent-[#C4797F]"
              />
              <span className="text-xs font-semibold">
                {loyaltyDraft.enabled ? 'Aktivan' : 'Isključen'}
              </span>
            </label>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div>
              <label className="block text-xs font-medium text-[#6E655F] mb-1">
                Bodovi po posjeti
              </label>
              <input
                type="number"
                disabled={!isOwner}
                min={0}
                value={loyaltyDraft.pointsPerVisit}
                onChange={(e) =>
                  setLoyaltyDraft((p) => ({ ...p, pointsPerVisit: Number(e.target.value) || 0 }))
                }
                className="w-full min-h-[42px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm font-bold tabular-nums"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-[#6E655F] mb-1">
                Bodovi na svakih 10 KM
              </label>
              <input
                type="number"
                disabled={!isOwner}
                min={0}
                value={loyaltyDraft.pointsPer10Bam}
                onChange={(e) =>
                  setLoyaltyDraft((p) => ({ ...p, pointsPer10Bam: Number(e.target.value) || 0 }))
                }
                className="w-full min-h-[42px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm font-bold tabular-nums"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-[#6E655F] mb-1">
                Prag za nagradu (bodovi)
              </label>
              <input
                type="number"
                disabled={!isOwner}
                min={1}
                value={loyaltyDraft.rewardThresholdPoints}
                onChange={(e) =>
                  setLoyaltyDraft((p) => ({
                    ...p,
                    rewardThresholdPoints: Number(e.target.value) || 100,
                  }))
                }
                className="w-full min-h-[42px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm font-bold tabular-nums"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-[#6E655F] mb-1">
                Popust za nagradu (%)
              </label>
              <input
                type="number"
                disabled={!isOwner}
                min={0}
                max={100}
                value={loyaltyDraft.rewardDiscountPercent}
                onChange={(e) =>
                  setLoyaltyDraft((p) => ({
                    ...p,
                    rewardDiscountPercent: Number(e.target.value) || 0,
                  }))
                }
                className="w-full min-h-[42px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm font-bold tabular-nums"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-[#6E655F] mb-1">
                Popust za stalne klijentice (%)
              </label>
              <input
                type="number"
                disabled={!isOwner}
                min={0}
                max={100}
                value={loyaltyDraft.regularCustomerDiscountPercent}
                onChange={(e) =>
                  setLoyaltyDraft((p) => ({
                    ...p,
                    regularCustomerDiscountPercent: Number(e.target.value) || 0,
                  }))
                }
                className="w-full min-h-[42px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm font-bold tabular-nums"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-[#6E655F] mb-1">
                Rođendanski popust (%)
              </label>
              <input
                type="number"
                disabled={!isOwner}
                min={0}
                max={100}
                value={loyaltyDraft.birthdayDiscountPercent}
                onChange={(e) =>
                  setLoyaltyDraft((p) => ({
                    ...p,
                    birthdayDiscountPercent: Number(e.target.value) || 0,
                  }))
                }
                className="w-full min-h-[42px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm font-bold tabular-nums"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-medium text-[#6E655F] mb-1">
              Posebne pogodnosti (opis)
            </label>
            <input
              type="text"
              disabled={!isOwner}
              value={loyaltyDraft.specialPerksNote}
              onChange={(e) =>
                setLoyaltyDraft((p) => ({ ...p, specialPerksNote: e.target.value }))
              }
              className="w-full min-h-[42px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-sm"
            />
          </div>

          {isOwner && (
            <div className="flex justify-end">
              <button
                type="button"
                onClick={async () => {
                  await updateSettings({ loyaltySettings: loyaltyDraft });
                  onNotify('Pravila programa lojalnosti su sačuvana.');
                }}
                className="min-h-[44px] px-5 rounded-xl bg-[#221F1D] text-white text-sm font-semibold cursor-pointer"
              >
                Sačuvaj pravila lojalnosti
              </button>
            </div>
          )}
        </div>

        <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-5 space-y-3">
          <h2 className="font-display text-xl font-semibold text-[#221F1D]">
            Klijentice sa sakupljenim bodovima
          </h2>
          {topLoyalCustomers.length === 0 ? (
            <p className="text-xs text-[#6E655F]">
              Još uvijek nema dodijeljenih bodova lojalnosti. Bodovi se dodaju nakon naplaćenih
              tretmana.
            </p>
          ) : (
            <div className="space-y-2">
              {topLoyalCustomers.map((c) => (
                <div
                  key={c.id}
                  className="rounded-xl bg-[#FAF7F2] px-4 py-2.5 flex items-center justify-between text-sm"
                >
                  <div>
                    <p className="font-semibold text-[#221F1D]">
                      {c.firstName} {c.lastName}
                    </p>
                    <p className="text-xs text-[#6E655F]">{c.phone}</p>
                  </div>
                  <span className="font-bold text-[#7D5B22] tabular-nums">
                    {c.loyaltyPoints || 0} bodova
                  </span>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    );
  }

  // SUBSCREEN: POSTAVKE (RADNO VRIJEME + PAUZE, OBAVIJESTI, 7 CSV / JSON BACKUP)
  if (section === 'postavke') {
    const nextReminder = getNextUpcomingReminderPreview(appointments);

    return (
      <div className="space-y-5 pb-24 lg:pb-10">
        {renderSectionHeader(
          'Postavke salona i kopije',
          'Radno vrijeme, dnevne pauze, podsjetnici i potpuni CSV/JSON izvoz'
        )}

        {/* Notifications Card */}
        <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-5 space-y-4">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <h2 className="font-display text-xl font-semibold text-[#221F1D]">
                Podsjetnici za termine
              </h2>
              <p className="text-xs text-[#6E655F] mt-0.5">
                Prikazuje obavijest i opciju slanja Viber / WhatsApp / SMS poruke prije početka
                termina.
              </p>
            </div>
            <label className="flex items-center gap-2 cursor-pointer">
              <input
                type="checkbox"
                checked={settings.notificationsEnabled}
                onChange={(e) =>
                  updateSettings({ notificationsEnabled: e.target.checked })
                }
                className="w-5 h-5 accent-[#C4797F]"
              />
              <span className="text-xs font-semibold text-[#221F1D]">
                {settings.notificationsEnabled ? 'Uključeno' : 'Isključeno'}
              </span>
            </label>
          </div>

          <div className="flex flex-wrap items-center gap-3">
            <label className="text-xs font-medium text-[#6E655F]">
              Vrijeme podsjetnika prije termina:
            </label>
            <select
              value={settings.reminderMinutesBefore}
              onChange={(e) =>
                updateSettings({ reminderMinutesBefore: Number(e.target.value) || 60 })
              }
              className="min-h-[40px] px-3 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs font-semibold"
            >
              <option value={30}>30 minuta ranije</option>
              <option value={45}>45 minuta ranije</option>
              <option value={60}>1 sat ranije (preporučeno)</option>
              <option value={90}>1,5 sat ranije</option>
              <option value={120}>2 sata ranije</option>
            </select>
          </div>

          <div className="flex flex-wrap items-center gap-2.5">
            {notifPerm !== 'granted' ? (
              <button
                type="button"
                onClick={handleRequestNotif}
                className="min-h-[44px] px-4 rounded-xl bg-[#C4797F] text-white text-xs font-semibold cursor-pointer"
              >
                Dozvoli obavijesti na ovom uređaju
              </button>
            ) : (
              <button
                type="button"
                onClick={() => {
                  showSalonNotification(
                    "D’Hair Studio – Termin za sat vremena!",
                    'Marija Đurić · 10:00 · Balayage (Dragana)'
                  );
                  onNotify('Testna obavijest je poslana.');
                }}
                className="min-h-[44px] px-4 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs font-semibold text-[#221F1D] cursor-pointer"
              >
                Pošalji testnu obavijest
              </button>
            )}
            <span className="text-xs text-[#6E655F]">
              Status dozvole:{' '}
              {notifPerm === 'granted'
                ? 'Odobreno'
                : notifPerm === 'denied'
                ? 'Blokirano u pregledniku'
                : notifPerm === 'unsupported'
                ? 'Nije podržano'
                : 'Na čekanju'}
            </span>
          </div>

          {nextReminder && (
            <p className="text-xs text-[#57514C] bg-[#FAF7F2] rounded-xl px-3.5 py-2.5">
              Sljedeći zakazani podsjetnik:{' '}
              <span className="font-semibold">{nextReminder}</span>
            </p>
          )}
        </div>

        {/* Salon Working Hours + Breaks */}
        <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-5 space-y-3">
          <h2 className="font-display text-xl font-semibold text-[#221F1D]">
            Radno vrijeme i dnevne pauze salona
          </h2>
          {!isOwner && (
            <p className="text-xs text-[#6E655F]">
              Samo vlasnica može mijenjati radno vrijeme salona.
            </p>
          )}
          <div className="space-y-2">
            {[1, 2, 3, 4, 5, 6, 0].map((dow) => {
              const sched = settings.workingHours[dow] || {
                enabled: false,
                start: '09:00',
                end: '20:00',
              };
              return (
                <div
                  key={dow}
                  className="flex flex-wrap items-center justify-between gap-2 py-2 border-b border-[#221F1D]/8 last:border-b-0"
                >
                  <label className="flex items-center gap-2.5 text-sm font-medium text-[#221F1D] min-w-[130px]">
                    <input
                      type="checkbox"
                      disabled={!isOwner}
                      checked={sched.enabled}
                      onChange={(e) =>
                        updateSettings({
                          workingHours: {
                            ...settings.workingHours,
                            [dow]: { ...sched, enabled: e.target.checked },
                          },
                        })
                      }
                      className="w-4 h-4 accent-[#C4797F]"
                    />
                    {DAY_NAMES_FULL[dow]}
                  </label>
                  {sched.enabled ? (
                    <div className="flex flex-wrap items-center gap-2 text-xs">
                      <input
                        type="time"
                        disabled={!isOwner}
                        value={sched.start}
                        onChange={(e) =>
                          updateSettings({
                            workingHours: {
                              ...settings.workingHours,
                              [dow]: { ...sched, start: e.target.value },
                            },
                          })
                        }
                        className="px-2 py-1 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 tabular-nums"
                      />
                      <span>–</span>
                      <input
                        type="time"
                        disabled={!isOwner}
                        value={sched.end}
                        onChange={(e) =>
                          updateSettings({
                            workingHours: {
                              ...settings.workingHours,
                              [dow]: { ...sched, end: e.target.value },
                            },
                          })
                        }
                        className="px-2 py-1 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 tabular-nums"
                      />
                      <span className="text-[#6E655F] ml-1">Pauza:</span>
                      <input
                        type="time"
                        disabled={!isOwner}
                        value={sched.breakStart || ''}
                        onChange={(e) =>
                          updateSettings({
                            workingHours: {
                              ...settings.workingHours,
                              [dow]: { ...sched, breakStart: e.target.value },
                            },
                          })
                        }
                        className="px-2 py-1 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 tabular-nums"
                      />
                      <span>–</span>
                      <input
                        type="time"
                        disabled={!isOwner}
                        value={sched.breakEnd || ''}
                        onChange={(e) =>
                          updateSettings({
                            workingHours: {
                              ...settings.workingHours,
                              [dow]: { ...sched, breakEnd: e.target.value },
                            },
                          })
                        }
                        className="px-2 py-1 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 tabular-nums"
                      />
                    </div>
                  ) : (
                    <span className="text-xs text-[#6E655F]">Neradni dan</span>
                  )}
                </div>
              );
            })}
          </div>
        </div>

        {/* Export / Backup (All 7 CSVs + JSON + Duplicate-checked Import) */}
        <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-5 space-y-3">
          <h2 className="font-display text-xl font-semibold text-[#221F1D]">
            Sigurnosna kopija i izvoz (CSV / JSON)
          </h2>
          <p className="text-xs text-[#6E655F]">
            Besplatni lokalni izvoz svih podataka salona bez plaćenih servisa.
          </p>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-2.5">
            {[
              {
                label: 'Termini (CSV)',
                fn: () => exportAppointmentsCsv(),
                file: `dhair-termini-${getTodayISO()}.csv`,
              },
              {
                label: 'Klijentice (CSV)',
                fn: () => exportCustomersCsv(),
                file: `dhair-klijentice-${getTodayISO()}.csv`,
              },
              {
                label: 'Tretmani i formule (CSV)',
                fn: () => exportTreatmentsCsv(),
                file: `dhair-tretmani-${getTodayISO()}.csv`,
              },
              {
                label: 'Usluge (CSV)',
                fn: () => exportServicesCsv(),
                file: `dhair-usluge-${getTodayISO()}.csv`,
              },
              {
                label: 'Zaposlene (CSV)',
                fn: () => exportEmployeesCsv(),
                file: `dhair-zaposlene-${getTodayISO()}.csv`,
              },
              {
                label: 'Finansije (CSV)',
                fn: () => exportFinancesCsv(),
                file: `dhair-finansije-${getTodayISO()}.csv`,
              },
              {
                label: 'Zalihe (CSV)',
                fn: () => exportMaterialsCsv(),
                file: `dhair-zalihe-${getTodayISO()}.csv`,
              },
            ].map((item) => (
              <button
                key={item.label}
                type="button"
                onClick={() => {
                  downloadTextFile(item.fn(), item.file, 'text/csv;charset=utf-8;');
                  onNotify(`${item.label} je preuzet.`);
                }}
                className="min-h-[42px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs font-semibold text-[#221F1D] flex items-center justify-center gap-2 cursor-pointer"
              >
                <Download className="w-4 h-4 text-[#C4797F]" />
                {item.label}
              </button>
            ))}

            <button
              type="button"
              onClick={() => {
                downloadTextFile(
                  exportBackupJson(),
                  `dhair-backup-${getTodayISO()}.json`,
                  'application/json'
                );
                onNotify('Kompletna JSON kopija je preuzeta.');
              }}
              className="min-h-[42px] px-3.5 rounded-xl bg-[#221F1D] text-white text-xs font-semibold flex items-center justify-center gap-2 cursor-pointer"
            >
              <Download className="w-4 h-4" />
              Preuzmi JSON kopiju
            </button>
            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              className="min-h-[42px] px-3.5 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs font-semibold text-[#221F1D] flex items-center justify-center gap-2 cursor-pointer"
            >
              <Upload className="w-4 h-4 text-[#B5915B]" />
              Uvezi JSON kopiju
            </button>
            <input
              ref={fileInputRef}
              type="file"
              accept="application/json,.json"
              onChange={handleSelectImportFile}
              className="hidden"
            />
          </div>

          {importPreview && (
            <div className="rounded-2xl bg-[#FDF1E4] border border-[#F4D8B8] p-4 space-y-2.5 text-xs">
              <div className="flex items-center gap-2 font-semibold text-[#9C5314]">
                <AlertTriangle className="w-4 h-4" />
                <span>Provjera rezervne kopije prije uvoza</span>
              </div>
              <p className="text-[#221F1D]">
                Klijentice: <strong>{importPreview.newCustomersCount}</strong> novih ·{' '}
                <strong>{importPreview.existingCustomersCount}</strong> već postojećih (biće
                ažurirane bez duplikata).
                <br />
                Termini: <strong>{importPreview.newAppointmentsCount}</strong> novih ·{' '}
                <strong>{importPreview.existingAppointmentsCount}</strong> već postojećih.
              </p>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => void handleConfirmImport()}
                  className="min-h-[38px] px-4 rounded-xl bg-[#221F1D] text-white font-semibold cursor-pointer"
                >
                  Potvrdi uvoz
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setImportPreview(null);
                    setPendingImportJson(null);
                  }}
                  className="min-h-[38px] px-3 rounded-xl bg-white border border-[#221F1D]/10 text-[#6E655F] cursor-pointer"
                >
                  Odustani
                </button>
              </div>
            </div>
          )}

          <div className="pt-3 border-t border-[#221F1D]/8 flex flex-wrap items-center justify-between gap-2.5">
            <button
              type="button"
              onClick={async () => {
                await seedStarterSalon();
                onNotify('Početni cjenovnik i radno vrijeme su učitani.');
              }}
              className="text-xs font-medium text-[#57514C] underline hover:text-[#221F1D] cursor-pointer"
            >
              Učitaj početni cjenovnik i raspored (Dragana)
            </button>
            <button
              type="button"
              onClick={async () => {
                await seedStarterSalon();
                await seedSampleRecords();
                onNotify('Probni klijenti, materijali i termini su dodani.');
              }}
              className="text-xs font-medium text-[#7D5B22] underline hover:text-[#221F1D] cursor-pointer"
            >
              Dodaj probne termine i klijentice
            </button>
          </div>
        </div>
      </div>
    );
  }

  // SUBSCREEN: ANDROID / PWA STATUS INFO
  if (section === 'android') {
    return (
      <div className="space-y-5 pb-24 lg:pb-10">
        {renderSectionHeader(
          'Instalacija i Android projekat',
          'Aktivna PWA aplikacija sa Cloud Firestore sinhronizacijom + Gradle skelet'
        )}

        <div className="rounded-2xl bg-white border border-[#221F1D]/8 p-5 space-y-3 text-sm text-[#221F1D]">
          <p>
            Aplikacija u ovom okruženju radi kao instalabilna{' '}
            <strong>Progressive Web App (PWA)</strong> povezana direktno na besplatni Firebase
            Spark plan (Google prijava, Cloud Firestore u realnom vremenu i offline keširanje).
          </p>
          <p className="text-xs text-[#57514C]">
            Direktorij <strong>android-app/</strong> trenutno sadrži početne Gradle, Manifest i{' '}
            <code>firestore.rules</code> konfiguracione datoteke bez nativnog Kotlin koda.
            Lokalne obavijesti u pozadini dok je ekran zaključan zahtijevaju nativnu Android
            implementaciju (AlarmManager / BroadcastReceiver).
          </p>
        </div>
      </div>
    );
  }

  // MAIN "VIŠE" MENU
  const menuItems: Array<{
    key: MoreSection;
    title: string;
    desc: string;
    icon: React.ReactNode;
  }> = [
    {
      key: 'finansije',
      title: 'Finansije i dugovanja',
      desc: `Danas naplaćeno ${formatBam(analytics.todayRevenue)} · Dugovanja ${formatBam(
        analytics.totalDebtBam
      )}`,
      icon: <CreditCard className="w-5 h-5 text-[#C4797F]" />,
    },
    {
      key: 'analitika',
      title: 'Statistika poslovanja',
      desc: `Ovaj mjesec ${formatBam(analytics.monthlyRevenue)} (${analytics.monthlyCount} termina)`,
      icon: <BarChart3 className="w-5 h-5 text-[#B5915B]" />,
    },
    {
      key: 'lojalnost',
      title: 'Program lojalnosti',
      desc: loyaltyCfg.enabled
        ? `Prag ${loyaltyCfg.rewardThresholdPoints} bodova (${loyaltyCfg.rewardDiscountPercent}% popusta)`
        : 'Trenutno isključen',
      icon: <Award className="w-5 h-5 text-[#C4797F]" />,
    },
    {
      key: 'usluge',
      title: 'Usluge i cjenovnik',
      desc: `${services.length} usluga (Balayage, AirTouch, Olaplex, Keratin...)`,
      icon: <Scissors className="w-5 h-5 text-[#B5915B]" />,
    },
    {
      key: 'osoblje',
      title: 'Zaposlene i radni rasporedi',
      desc: `${employees.filter((e) => e.active).length} aktivnih · smjene i pauze`,
      icon: <Users className="w-5 h-5 text-[#C4797F]" />,
    },
    {
      key: 'materijali',
      title: 'Zalihe boja i materijala',
      desc: `${materials.length} artikala u evidenciji`,
      icon: <Package className="w-5 h-5 text-[#B5915B]" />,
    },
    {
      key: 'postavke',
      title: 'Postavke, pauze i sigurnosne kopije',
      desc: 'Podsjetnici, radno vrijeme, 7 CSV izvoza i JSON uvoz',
      icon: <Bell className="w-5 h-5 text-[#C4797F]" />,
    },
    {
      key: 'android',
      title: 'PWA instalacija i Android informacije',
      desc: 'Detalji sinhronizacije i nativnih ograničenja',
      icon: <Smartphone className="w-5 h-5 text-[#221F1D]" />,
    },
  ];

  return (
    <div className="space-y-5 pb-24 lg:pb-10">
      <div className="rounded-3xl bg-white border border-[#221F1D]/8 p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div className="min-w-0">
          <h1 className="font-display text-2xl sm:text-3xl font-semibold text-[#221F1D]">
            Više opcija i postavke
          </h1>
          <p className="text-sm text-[#6E655F] truncate">
            {settings.salonName} · {settings.address}
          </p>
          {firebaseUser?.email && (
            <p className="text-xs text-[#7D5B22] mt-1 truncate">
              Prijavljeni nalog: {firebaseUser.email} ·{' '}
              {isOnline ? 'Firebase sinhronizacija aktivna' : 'Offline keš'}
            </p>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-2 self-start sm:self-center">
          {!isInstalled && isInstallable && (
            <button
              type="button"
              onClick={install}
              className="min-h-[44px] px-4 rounded-xl bg-[#C4797F] text-white text-sm font-semibold flex items-center gap-2 cursor-pointer"
            >
              <Smartphone className="w-4 h-4" />
              Instaliraj aplikaciju
            </button>
          )}
          {!isInstalled && !isInstallable && isIOS && (
            <p className="text-xs text-[#6E655F] bg-[#FAF7F2] px-3 py-2 rounded-xl">
              Za instalaciju na iPhone: Share → Add to Home Screen
            </p>
          )}
          <button
            type="button"
            onClick={() => void signOutUser()}
            className="min-h-[44px] px-4 rounded-xl bg-[#FAF7F2] border border-[#221F1D]/10 text-xs font-semibold text-[#221F1D] hover:bg-[#F3EDE3] flex items-center gap-2 cursor-pointer"
          >
            <LogOut className="w-4 h-4 text-[#C4797F]" />
            Odjava
          </button>
        </div>
      </div>

      {/* Menu List */}
      <div className="space-y-2.5">
        {menuItems.map((item) => (
          <button
            key={item.key}
            type="button"
            onClick={() => onChangeSection(item.key)}
            className="w-full text-left rounded-2xl bg-white border border-[#221F1D]/8 p-4 hover:border-[#C4797F]/60 transition-colors flex items-center justify-between gap-3 cursor-pointer"
          >
            <div className="flex items-center gap-3.5 min-w-0">
              <div className="w-11 h-11 rounded-2xl bg-[#FAF7F2] flex items-center justify-center shrink-0">
                {item.icon}
              </div>
              <div className="min-w-0">
                <h2 className="text-sm sm:text-base font-semibold text-[#221F1D] truncate">
                  {item.title}
                </h2>
                <p className="text-xs text-[#6E655F] truncate mt-0.5">{item.desc}</p>
              </div>
            </div>
            <ChevronRight className="w-5 h-5 text-[#6E655F] shrink-0" />
          </button>
        ))}
      </div>

      <div className="flex items-center justify-center gap-2 text-xs text-[#6E655F] pt-2">
        <Clock className="w-3.5 h-3.5" />
        <span>24h format vremena · Valuta KM (BAM) · Besplatna Firebase Spark sinhronizacija</span>
      </div>
    </div>
  );
};
