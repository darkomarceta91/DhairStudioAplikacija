export type AppointmentStatus =
  | 'zakazano'
  | 'potvrdjeno'
  | 'u_toku'
  | 'zavrseno'
  | 'otkazano'
  | 'nije_dosao';

export type PaymentStatus = 'nije_placeno' | 'djelimicno' | 'placeno';
export type PaymentMethod = 'gotovina' | 'kartica' | 'drugo';
export type MessagingChannel = 'viber' | 'whatsapp' | 'sms' | 'preskoceno';

export interface TreatmentDetails {
  treatmentType?: string;
  dyeBrand: string;
  productLine?: string;
  colorCode: string;
  colorFormula: string;
  mixingRatio: string;
  developerStrength: string;
  dyeAmountGrams: string;
  developerAmountGrams: string;
  otherProducts: string;
  usedMaterials?: string;
  processingTimeMinutes?: string;
  additionalNotes: string;
}

export interface AppointmentServiceItem {
  serviceId: string;
  serviceName: string;
  durationMinutes: number;
  priceBam: number;
}

export interface PaymentTransaction {
  id: string;
  amountBam: number;
  method: PaymentMethod;
  date: string; // YYYY-MM-DD
  time: string; // HH:mm
  note: string;
}

export interface MaterialUsageEntry {
  materialId: string;
  materialName: string;
  quantityUsed: number;
  unit: string;
}

export interface ReminderLog {
  notificationShownAt?: string;
  selectedChannel?: MessagingChannel;
  appOpenedAt?: string;
  statusLabel: string;
}

export interface Appointment {
  id: string;
  customerId: string;
  customerName: string;
  customerPhone: string;
  date: string; // YYYY-MM-DD
  startTime: string; // HH:mm (24h)
  durationMinutes: number;
  serviceId: string;
  serviceName: string;
  services?: AppointmentServiceItem[];
  priceBam: number;
  discountBam?: number;
  finalAmountBam?: number;
  paidAmountBam?: number;
  paymentStatus?: PaymentStatus;
  paymentMethod?: PaymentMethod;
  payments?: PaymentTransaction[];
  employeeId: string;
  employeeName: string;
  status: AppointmentStatus;
  actualStartTime?: string; // HH:mm
  actualStartTimestamp?: number; // epoch ms
  actualEndTime?: string; // HH:mm
  delayMinutes?: number;
  cancellationReason?: string;
  note: string;
  treatmentDetails?: TreatmentDetails;
  treatmentFormulas?: TreatmentDetails[];
  materialUsages?: MaterialUsageEntry[];
  reminderLog?: ReminderLog;
  nextVisitSuggestedDate?: string;
  loyaltyPointsAwarded?: number;
  createdAt: string;
  updatedAt: string;
}

export interface LoyaltyAdjustment {
  date: string;
  delta: number;
  reason: string;
}

export interface Customer {
  id: string;
  firstName: string;
  lastName: string;
  phone: string;
  notes: string;
  preferences?: string;
  birthDate?: string; // YYYY-MM-DD
  firstVisitDate: string; // YYYY-MM-DD
  loyaltyPoints?: number;
  loyaltyAdjustments?: LoyaltyAdjustment[];
}

export type ServiceCategory =
  | 'Šišanje'
  | 'Feniranje'
  | 'Koloracija'
  | 'Pramenovi'
  | 'Njega'
  | 'Svečane frizure'
  | string;

export interface ServiceItem {
  id: string;
  name: string;
  defaultDurationMinutes: number;
  defaultPriceBam: number;
  category: ServiceCategory;
  description?: string;
  recommendedIntervalDays?: number;
  active: boolean;
}

export interface DaySchedule {
  enabled: boolean;
  start: string; // HH:mm
  end: string; // HH:mm
  breakStart?: string; // HH:mm
  breakEnd?: string; // HH:mm
}

export type EmployeeRole = 'owner' | 'stylist';

export interface Employee {
  id: string;
  name: string;
  role: EmployeeRole;
  title: string;
  phone: string;
  avatar: string;
  active: boolean;
  schedule: Record<number, DaySchedule>; // 0=Ned, 1=Pon ... 6=Sub
}

export interface MaterialItem {
  id: string;
  name: string;
  brand: string;
  category: string;
  quantity: number;
  unit: string;
  minThreshold: number;
  purchasePriceBam?: number;
  lastPurchaseDate?: string; // YYYY-MM-DD
  notes?: string;
}

export interface LoyaltySettings {
  enabled: boolean;
  pointsPerVisit: number;
  pointsPer10Bam: number;
  rewardThresholdPoints: number;
  rewardDiscountPercent: number;
  regularCustomerDiscountPercent: number;
  birthdayDiscountPercent: number;
  specialPerksNote: string;
}

export interface SalonSettings {
  salonName: string;
  city: string;
  address: string;
  workingHours: Record<number, DaySchedule>;
  slotIntervalMinutes: 15 | 30;
  notificationsEnabled: boolean;
  reminderMinutesBefore: number;
  loyaltySettings?: LoyaltySettings;
}

export type MainTab =
  | 'danas'
  | 'kalendar'
  | 'klijenti'
  | 'usluge'
  | 'zaposlene'
  | 'zalihe'
  | 'statistika'
  | 'vise';

export type MoreSection =
  | 'menu'
  | 'analitika'
  | 'finansije'
  | 'usluge'
  | 'osoblje'
  | 'materijali'
  | 'lojalnost'
  | 'postavke'
  | 'android';

export const STATUS_META: Record<
  AppointmentStatus,
  {
    label: string;
    bg: string;
    text: string;
    dot: string;
    border: string;
  }
> = {
  potvrdjeno: {
    label: 'Potvrđeno',
    bg: 'bg-[#F9EBEC]',
    text: 'text-[#8F3F46]',
    dot: 'bg-[#C4797F]',
    border: 'border-[#EBCAD0]',
  },
  zavrseno: {
    label: 'Završeno',
    bg: 'bg-[#EFECE8]',
    text: 'text-[#5A534E]',
    dot: 'bg-[#8D847D]',
    border: 'border-[#DFD9D2]',
  },
  zakazano: {
    label: 'Zakazano',
    bg: 'bg-[#FDF1E4]',
    text: 'text-[#9C5314]',
    dot: 'bg-[#D9822B]',
    border: 'border-[#F4D8B8]',
  },
  u_toku: {
    label: 'U toku',
    bg: 'bg-[#F7F1E4]',
    text: 'text-[#7D5B22]',
    dot: 'bg-[#B5915B]',
    border: 'border-[#E6D7BA]',
  },
  otkazano: {
    label: 'Otkazano',
    bg: 'bg-[#FBEAEA]',
    text: 'text-[#9E2F2F]',
    dot: 'bg-[#C24B4B]',
    border: 'border-[#F2CACA]',
  },
  nije_dosao: {
    label: 'Klijent nije došao',
    bg: 'bg-[#F5EBEB]',
    text: 'text-[#7D3B3B]',
    dot: 'bg-[#9E5555]',
    border: 'border-[#E6CECE]',
  },
};

export const PAYMENT_STATUS_META: Record<
  PaymentStatus,
  {
    label: string;
    bg: string;
    text: string;
    border: string;
  }
> = {
  placeno: {
    label: 'Plaćeno',
    bg: 'bg-[#E9F5EE]',
    text: 'text-[#1F6B3D]',
    border: 'border-[#B8E0C7]',
  },
  djelimicno: {
    label: 'Djelimično plaćeno',
    bg: 'bg-[#FDF1E4]',
    text: 'text-[#9C5314]',
    border: 'border-[#F4D8B8]',
  },
  nije_placeno: {
    label: 'Nije plaćeno',
    bg: 'bg-[#FBEAEA]',
    text: 'text-[#9E2F2F]',
    border: 'border-[#F2CACA]',
  },
};

export const PAYMENT_METHOD_LABELS: Record<PaymentMethod, string> = {
  gotovina: 'Gotovina',
  kartica: 'Kartica',
  drugo: 'Drugo',
};
