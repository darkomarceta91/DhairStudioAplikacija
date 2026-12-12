import React, { createContext, useContext, useEffect, useMemo, useState } from 'react';
import {
  browserLocalPersistence,
  EmailAuthProvider,
  onAuthStateChanged,
  reauthenticateWithCredential,
  sendEmailVerification,
  setPersistence,
  signInWithEmailAndPassword,
  signOut,
  User,
} from 'firebase/auth';
import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  limit,
  onSnapshot,
  query,
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
  where,
  writeBatch,
} from 'firebase/firestore';
import {
  auth,
  db,
  handleFirestoreError,
  OperationType,
} from '../firebase';
import {
  EXPECTED_DRAGANA_UID,
  resolveEmailForUsername,
} from '../config/authMapping';
import {
  buildInitialAppointments,
  DEFAULT_LOYALTY_SETTINGS,
  DEFAULT_SALON_HOURS,
  INITIAL_CUSTOMERS,
  INITIAL_EMPLOYEES,
  INITIAL_MATERIALS,
  INITIAL_SERVICES,
  INITIAL_SETTINGS,
} from '../data/seedData';
import {
  Appointment,
  AppointmentServiceItem,
  AppointmentStatus,
  Customer,
  Employee,
  LoyaltyAdjustment,
  MaterialItem,
  MaterialUsageEntry,
  MessagingChannel,
  PaymentMethod,
  PaymentStatus,
  PaymentTransaction,
  ReminderLog,
  SalonSettings,
  ServiceItem,
  TreatmentDetails,
} from '../types/salon';
import {
  getAppointmentFinalAmount,
  getAppointmentPaidAmount,
  getAppointmentPaymentStatus,
  getCurrentTimeHHMM,
  getTodayISO,
  normalizePhoneDigits,
} from '../utils/formatters';
import { syncAppointmentReminders } from '../utils/notifications';

const SALON_ID = 'dhair-banjaluka';
const MODERN_CATALOG_SYNC_KEY = 'dhair_modern_catalog_v2_synced';
const WORKING_HOURS_SYNC_KEY = 'dhair_hours_0918_sat0816_v1';

export type ProfileLinkStatus =
  | 'idle'
  | 'ready'
  | 'missing_profile'
  | 'inactive'
  | 'wrong_salon'
  | 'error';

export interface CheckoutPayload {
  appointmentId: string;
  services: AppointmentServiceItem[];
  discountBam: number;
  paidNowBam: number;
  paymentMethod: PaymentMethod;
  paymentStatus: PaymentStatus;
  paymentNote?: string;
  treatmentFormulas?: TreatmentDetails[];
  materialUsages?: MaterialUsageEntry[];
  confirmMaterialDeduction?: boolean;
  nextVisitSuggestedDate?: string;
}

export interface BackupImportPreview {
  ok: boolean;
  error?: string;
  newCustomersCount: number;
  existingCustomersCount: number;
  newAppointmentsCount: number;
  existingAppointmentsCount: number;
  parsedData?: {
    customers: Customer[];
    appointments: Appointment[];
  };
}

interface SalonContextValue {
  authReady: boolean;
  firebaseUser: User | null;
  isEmailVerified: boolean;
  userProfileReady: boolean;
  profileLinkStatus: ProfileLinkStatus;
  profileLinkError: string | null;
  verificationStatusMessage: string | null;
  signInWithUsername: (
    username: string,
    password: string
  ) => Promise<{ ok: boolean; error?: string }>;
  sendVerificationEmail: () => Promise<{ ok: boolean; message: string }>;
  refreshEmailVerification: () => Promise<{ verified: boolean; message: string }>;
  recheckUserProfile: () => Promise<{ ok: boolean; message: string }>;
  signOutSalon: () => Promise<void>;
  syncError: string | null;
  clearSyncError: () => void;
  dataLoading: boolean;
  appointments: Appointment[];
  customers: Customer[];
  services: ServiceItem[];
  employees: Employee[];
  materials: MaterialItem[];
  settings: SalonSettings;
  currentUser: Employee;
  isOnline: boolean;
  pendingReminderAppointment: Appointment | null;
  pendingReminderIsAuto: boolean;
  openReminderModalFor: (apt: Appointment) => void;
  dismissPendingReminder: () => void;
  setCurrentUserId: (id: string) => void;
  findCustomerByPhone: (phone: string) => Customer | undefined;
  addAppointment: (
    apt: Omit<Appointment, 'id' | 'createdAt' | 'updatedAt'>
  ) => Promise<Appointment>;
  updateAppointment: (id: string, patch: Partial<Appointment>) => Promise<void>;
  updateAppointmentStatus: (
    id: string,
    status: AppointmentStatus,
    finalPriceBam?: number,
    treatmentDetails?: TreatmentDetails
  ) => Promise<void>;
  startTreatment: (id: string) => Promise<void>;
  completeTreatmentAndCheckout: (payload: CheckoutPayload) => Promise<{ pointsEarned: number }>;
  recordFollowUpPayment: (
    appointmentId: string,
    amountBam: number,
    method: PaymentMethod,
    note?: string
  ) => Promise<void>;
  logAppointmentReminder: (
    appointmentId: string,
    patch: Partial<ReminderLog> & { statusLabel: string }
  ) => Promise<void>;
  verifyActionPassword: (password: string) => Promise<void>;
  deleteAppointment: (id: string) => Promise<void>;
  deleteAppointmentsBatch: (ids: string[]) => Promise<void>;
  deleteCustomer: (id: string, deleteLinkedAppointments?: boolean) => Promise<void>;
  deleteCustomersBatch: (ids: string[], deleteLinkedAppointments?: boolean) => Promise<void>;
  addCustomer: (
    cust: Omit<Customer, 'id' | 'firstVisitDate'> & { firstVisitDate?: string }
  ) => Promise<Customer>;
  updateCustomer: (id: string, patch: Partial<Customer>) => Promise<void>;
  adjustCustomerLoyaltyPoints: (
    customerId: string,
    delta: number,
    reason: string
  ) => Promise<void>;
  redeemCustomerLoyaltyReward: (appointmentId: string) => Promise<{
    discountBam: number;
    discountPercent: number;
    remainingPoints: number;
  }>;
  addService: (srv: Omit<ServiceItem, 'id'>) => Promise<ServiceItem>;
  updateService: (id: string, patch: Partial<ServiceItem>) => Promise<void>;
  deleteService: (id: string) => Promise<void>;
  addEmployee: (emp: Omit<Employee, 'id'>) => Promise<void>;
  updateEmployee: (id: string, patch: Partial<Employee>) => Promise<void>;
  addMaterial: (mat: Omit<MaterialItem, 'id'>) => Promise<void>;
  updateMaterial: (id: string, patch: Partial<MaterialItem>) => Promise<void>;
  deleteMaterial: (id: string) => Promise<void>;
  updateSettings: (patch: Partial<SalonSettings>) => Promise<void>;
  seedStarterSalon: () => Promise<void>;
  seedSampleRecords: () => Promise<void>;
  exportBackupJson: () => string;
  exportAppointmentsCsv: () => string;
  exportCustomersCsv: () => string;
  exportTreatmentsCsv: () => string;
  exportServicesCsv: () => string;
  exportEmployeesCsv: () => string;
  exportFinancesCsv: () => string;
  exportMaterialsCsv: () => string;
  previewBackupJson: (jsonText: string) => BackupImportPreview;
  importBackupJson: (jsonText: string) => Promise<{ ok: boolean; error?: string }>;
  resetDemoData: () => void;
}

const SalonContext = createContext<SalonContextValue | null>(null);

function makeId(prefix: string): string {
  return `${prefix}-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 6)}`;
}

function clamp(value: string | undefined, max: number, fallback = ''): string {
  const s = (value ?? fallback).trim();
  return s.length > max ? s.slice(0, max) : s;
}

function sanitizeTreatmentDetails(td?: TreatmentDetails): TreatmentDetails | undefined {
  if (!td) return undefined;
  const cleaned: TreatmentDetails = {
    dyeBrand: clamp(td.dyeBrand, 120),
    colorCode: clamp(td.colorCode, 120),
    colorFormula: clamp(td.colorFormula, 400),
    mixingRatio: clamp(td.mixingRatio, 80),
    developerStrength: clamp(td.developerStrength, 80),
    dyeAmountGrams: clamp(td.dyeAmountGrams, 60),
    developerAmountGrams: clamp(td.developerAmountGrams, 60),
    otherProducts: clamp(td.otherProducts, 300),
    additionalNotes: clamp(td.additionalNotes, 600),
  };
  if (td.treatmentType !== undefined && clamp(td.treatmentType, 120)) {
    cleaned.treatmentType = clamp(td.treatmentType, 120);
  }
  if (td.productLine !== undefined && clamp(td.productLine, 120)) {
    cleaned.productLine = clamp(td.productLine, 120);
  }
  if (td.usedMaterials !== undefined && clamp(td.usedMaterials, 300)) {
    cleaned.usedMaterials = clamp(td.usedMaterials, 300);
  }
  if (td.processingTimeMinutes !== undefined && clamp(td.processingTimeMinutes, 40)) {
    cleaned.processingTimeMinutes = clamp(td.processingTimeMinutes, 40);
  }

  const hasAny = Object.values(cleaned).some((v) => typeof v === 'string' && v.length > 0);
  return hasAny ? cleaned : undefined;
}

function sanitizeTreatmentFormulas(list?: TreatmentDetails[]): TreatmentDetails[] | undefined {
  if (!Array.isArray(list)) return undefined;
  const cleaned = list
    .slice(0, 6)
    .map((item) => sanitizeTreatmentDetails(item))
    .filter((item): item is TreatmentDetails => Boolean(item));
  return cleaned.length > 0 ? cleaned : undefined;
}

function toIsoString(val: unknown): string {
  if (val instanceof Timestamp) return val.toDate().toISOString();
  if (typeof val === 'string') return val;
  return new Date().toISOString();
}

function normalizeDateISO(val: string | undefined): string {
  const s = (val || '').trim();
  if (/^\d{4}-\d{2}-\d{2}$/.test(s)) return s;
  return getTodayISO();
}

function normalizeTimeHHMM(val: string | undefined): string {
  const s = (val || '').trim();
  const match = s.match(/^(\d{1,2}):(\d{2})/);
  if (!match) return '10:00';
  const hh = match[1].padStart(2, '0');
  const mm = match[2];
  return `${hh}:${mm}`;
}

const CATEGORY_ORDER: Record<string, number> = {
  'Šišanje': 1,
  Feniranje: 2,
  Koloracija: 3,
  Pramenovi: 4,
  Njega: 5,
  'Svečane frizure': 6,
};

function sortServices(list: ServiceItem[]): ServiceItem[] {
  return [...list].sort((a, b) => {
    const catDiff = (CATEGORY_ORDER[a.category] || 99) - (CATEGORY_ORDER[b.category] || 99);
    if (catDiff !== 0) return catDiff;
    return a.defaultPriceBam - b.defaultPriceBam;
  });
}

const SORTED_INITIAL_SERVICES = sortServices(INITIAL_SERVICES);

export const SalonProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [authReady, setAuthReady] = useState(false);
  const [userProfileReady, setUserProfileReady] = useState(false);
  const [profileLinkStatus, setProfileLinkStatus] = useState<ProfileLinkStatus>('idle');
  const [profileLinkError, setProfileLinkError] = useState<string | null>(null);
  const [userProfileRole, setUserProfileRole] = useState<'owner' | 'stylist' | null>(null);
  const [firebaseUser, setFirebaseUser] = useState<User | null>(null);
  const [isEmailVerified, setIsEmailVerified] = useState(false);
  const [verificationStatusMessage, setVerificationStatusMessage] = useState<string | null>(null);
  const [syncError, setSyncError] = useState<string | null>(null);
  const [dataLoading, setDataLoading] = useState(false);
  const [servicesLoaded, setServicesLoaded] = useState(false);

  const [appointments, setAppointments] = useState<Appointment[]>([]);
  const [customers, setCustomers] = useState<Customer[]>([]);
  const [services, setServices] = useState<ServiceItem[]>([]);
  const [employees, setEmployees] = useState<Employee[]>([]);
  const [materials, setMaterials] = useState<MaterialItem[]>([]);
  const [settings, setSettings] = useState<SalonSettings>(INITIAL_SETTINGS);
  const [hasSettingsDoc, setHasSettingsDoc] = useState(false);
  const [currentUserId, setCurrentUserId] = useState<string>('emp-dragana');
  const [pendingReminderAppointment, setPendingReminderAppointment] =
    useState<Appointment | null>(null);
  const [pendingReminderIsAuto, setPendingReminderIsAuto] = useState(false);
  const [isOnline, setIsOnline] = useState<boolean>(
    typeof navigator !== 'undefined' ? navigator.onLine : true
  );

  // Track online/offline status
  useEffect(() => {
    const onOnline = () => setIsOnline(true);
    const onOffline = () => setIsOnline(false);
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);
    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    };
  }, []);

  const mapSignInError = (err: unknown): string => {
    const code =
      typeof err === 'object' && err !== null && 'code' in err
        ? String((err as { code?: string }).code || '')
        : '';
    if (
      code === 'auth/invalid-credential' ||
      code === 'auth/wrong-password' ||
      code === 'auth/user-not-found' ||
      code === 'auth/invalid-email'
    ) {
      return 'Neispravno korisničko ime ili lozinka, ili Email/Password prijava još nije povezana sa postojećim Firebase nalogom.';
    }
    if (code === 'auth/user-disabled') {
      return 'Pristup za ovaj nalog je deaktiviran u Firebase Authentication konzoli.';
    }
    if (code === 'auth/operation-not-allowed') {
      return 'Email/Password prijava nije uključena u Firebase Authentication konzoli.';
    }
    if (code === 'auth/network-request-failed') {
      return 'Mrežna greška pri prijavi. Provjerite internet vezu.';
    }
    if (code === 'auth/too-many-requests') {
      return 'Previše neuspješnih pokušaja prijave. Pokušajte ponovo za nekoliko minuta.';
    }
    return 'Prijava nije uspjela. Pokušajte ponovo.';
  };

  const signInWithUsername = async (
    username: string,
    password: string
  ): Promise<{ ok: boolean; error?: string }> => {
    setSyncError(null);
    const trimmedUser = username.trim();
    if (!trimmedUser || !password) {
      return { ok: false, error: 'Unesite korisničko ime i lozinku.' };
    }

    const resolution = resolveEmailForUsername(trimmedUser);
    if (!resolution.ok) {
      return { ok: false, error: 'Neispravno korisničko ime ili lozinka.' };
    }

    try {
      await setPersistence(auth, browserLocalPersistence);
      const cred = await signInWithEmailAndPassword(auth, resolution.email, password);
      if (
        cred.user.email?.toLowerCase() === 'draganamarceta1996@gmail.com' &&
        cred.user.uid !== EXPECTED_DRAGANA_UID
      ) {
        await signOut(auth).catch(() => undefined);
        return {
          ok: false,
          error:
            'Prijavljeni nalog nema očekivani postojeći Firebase UID. Zaustavljeno radi zaštite podataka.',
        };
      }
      return { ok: true };
    } catch (err) {
      return { ok: false, error: mapSignInError(err) };
    }
  };

  const loadVerifiedUserProfile = async (
    user: User
  ): Promise<{ ok: boolean; message: string }> => {
    setUserProfileReady(false);
    setUserProfileRole(null);

    if (user.isAnonymous || !user.emailVerified) {
      const msg = 'E-mail adresa naloga nije verifikovana. Verifikacija je obavezna prije pristupa salonu.';
      setIsEmailVerified(false);
      setProfileLinkStatus('idle');
      setProfileLinkError(msg);
      setDataLoading(false);
      setAuthReady(true);
      return { ok: false, message: msg };
    }

    if (
      user.email?.toLowerCase() === 'draganamarceta1996@gmail.com' &&
      user.uid !== EXPECTED_DRAGANA_UID
    ) {
      const msg = 'Prijavljeni nalog nema očekivani postojeći Firebase UID.';
      setProfileLinkStatus('error');
      setProfileLinkError(msg);
      setDataLoading(false);
      setAuthReady(true);
      return { ok: false, message: msg };
    }

    setDataLoading(true);
    let profileOk = false;
    let outcomeMessage = 'Korisnički profil je uspješno povezan.';

    try {
      await user.getIdToken(true);
      const userRef = doc(db, 'users', user.uid);
      const snap = await getDoc(userRef);

      if (!snap.exists()) {
        outcomeMessage = `Korisnički profil na putanji users/${user.uid} još nije kreiran od strane administratora za salon ${SALON_ID}. Klijentska aplikacija ne dodjeljuje sama sebi ulogu vlasnika.`;
        setProfileLinkStatus('missing_profile');
        setProfileLinkError(outcomeMessage);
      } else {
        const data = snap.data();
        const role = data?.role;
        const salonId = data?.salonId;
        const docUid = data?.uid;

        if (data?.active !== true) {
          outcomeMessage = 'Pristup za ovaj nalog je deaktiviran u kolekciji users.';
          setProfileLinkStatus('inactive');
          setProfileLinkError(outcomeMessage);
        } else if (salonId !== SALON_ID || docUid !== user.uid) {
          outcomeMessage = `Korisnički profil users/${user.uid} nije povezan sa salonom ${SALON_ID}.`;
          setProfileLinkStatus('wrong_salon');
          setProfileLinkError(outcomeMessage);
        } else if (role !== 'owner' && role !== 'stylist') {
          outcomeMessage = 'Korisnički profil u kolekciji users nema važeću ulogu.';
          setProfileLinkStatus('error');
          setProfileLinkError(outcomeMessage);
        } else {
          setUserProfileRole(role);
          setProfileLinkStatus('ready');
          setProfileLinkError(null);
          setSyncError(null);
          profileOk = true;
        }
      }
    } catch (err) {
      const raw = err instanceof Error ? err.message : String(err);
      outcomeMessage = `Greška pri čitanju korisničkog profila (users/${user.uid}): ${raw}`;
      console.error('User profile verification error:', err);
      setProfileLinkStatus('error');
      setProfileLinkError(outcomeMessage);
    } finally {
      setUserProfileReady(profileOk);
      if (!profileOk) setDataLoading(false);
      setAuthReady(true);
    }

    return { ok: profileOk, message: outcomeMessage };
  };

  const sendVerificationEmail = async (): Promise<{ ok: boolean; message: string }> => {
    const user = auth.currentUser;
    if (!user || user.isAnonymous) {
      return { ok: false, message: 'Nema aktivnog naloga za slanje verifikacije.' };
    }
    try {
      await sendEmailVerification(user);
      const msg = `Verifikacioni e-mail je poslan na ${user.email || 'vašu e-mail adresu'}. Otvorite link u poruci, pa dodirnite „Provjeri verifikaciju“.`;
      setVerificationStatusMessage(msg);
      return { ok: true, message: msg };
    } catch (err) {
      const code =
        typeof err === 'object' && err !== null && 'code' in err
          ? String((err as { code?: string }).code || '')
          : '';
      if (code === 'auth/too-many-requests') {
        return {
          ok: false,
          message:
            'Verifikacioni e-mail je već nedavno poslan. Provjerite inbox (i Spam/Promotions) ili sačekajte minut.',
        };
      }
      return {
        ok: false,
        message: 'Slanje verifikacionog e-maila nije uspjelo. Pokušajte ponovo.',
      };
    }
  };

  const refreshEmailVerification = async (): Promise<{
    verified: boolean;
    message: string;
  }> => {
    const user = auth.currentUser;
    if (!user || user.isAnonymous) {
      return { verified: false, message: 'Nema aktivne sesije.' };
    }
    try {
      await user.reload();
      const reloadedUser = auth.currentUser;
      if (!reloadedUser) {
        return { verified: false, message: 'Nema aktivne sesije.' };
      }
      if (!reloadedUser.emailVerified) {
        setIsEmailVerified(false);
        return {
          verified: false,
          message:
            'E-mail još nije verifikovan. Otvorite verifikacioni link iz e-maila i pokušajte ponovo.',
        };
      }

      // Refresh ID token so Firestore Security Rules immediately receive email_verified == true
      await reloadedUser.getIdToken(true);
      setFirebaseUser(reloadedUser);
      setIsEmailVerified(true);
      setVerificationStatusMessage(null);
      setSyncError(null);
      await loadVerifiedUserProfile(reloadedUser);
      return { verified: true, message: 'E-mail adresa je uspješno verifikovana.' };
    } catch (err) {
      const msg = err instanceof Error ? err.message : String(err);
      return {
        verified: false,
        message: `Provjera verifikacije nije uspjela: ${msg}`,
      };
    }
  };

  const recheckUserProfile = async (): Promise<{ ok: boolean; message: string }> => {
    const user = auth.currentUser;
    if (!user || user.isAnonymous) {
      return { ok: false, message: 'Nema aktivne sesije.' };
    }
    try {
      await user.reload();
      const reloadedUser = auth.currentUser;
      if (!reloadedUser) {
        return { ok: false, message: 'Nema aktivne sesije.' };
      }
      setFirebaseUser(reloadedUser);
      if (!reloadedUser.emailVerified) {
        setIsEmailVerified(false);
        setUserProfileReady(false);
        return {
          ok: false,
          message: 'E-mail adresa ovog naloga još nije verifikovana.',
        };
      }
      setIsEmailVerified(true);
      return await loadVerifiedUserProfile(reloadedUser);
    } catch (err) {
      const msg = err instanceof Error ? err.message : String(err);
      return {
        ok: false,
        message: `Provjera profila nije uspjela: ${msg}`,
      };
    }
  };

  const signOutSalon = async () => {
    setSyncError(null);
    setVerificationStatusMessage(null);
    setProfileLinkStatus('idle');
    setProfileLinkError(null);
    setUserProfileRole(null);
    setUserProfileReady(false);
    setIsEmailVerified(false);
    await signOut(auth);
  };

  // Firebase Auth listener with persisted session restoration (no anonymous sign-in)
  useEffect(() => {
    let active = true;
    let initialVerificationSentForUid: string | null = null;

    void setPersistence(auth, browserLocalPersistence).catch(() => undefined);

    const unsub = onAuthStateChanged(auth, async (user) => {
      if (!active) return;

      if (user?.isAnonymous) {
        setFirebaseUser(null);
        setIsEmailVerified(false);
        setUserProfileReady(false);
        setDataLoading(false);
        await signOut(auth).catch(() => undefined);
        if (active) setAuthReady(true);
        return;
      }

      if (
        user &&
        user.email?.toLowerCase() === 'draganamarceta1996@gmail.com' &&
        user.uid !== EXPECTED_DRAGANA_UID
      ) {
        setFirebaseUser(null);
        setIsEmailVerified(false);
        setUserProfileReady(false);
        setDataLoading(false);
        setSyncError(
          'Aktivna sesija ne odgovara očekivanom postojećem Firebase UID-u.'
        );
        await signOut(auth).catch(() => undefined);
        if (active) setAuthReady(true);
        return;
      }

      setFirebaseUser(user);
      setSyncError(null);

      if (user) {
        if (!user.emailVerified) {
          setIsEmailVerified(false);
          setUserProfileReady(false);
          setDataLoading(false);
          setAuthReady(true);
          if (initialVerificationSentForUid !== user.uid) {
            initialVerificationSentForUid = user.uid;
            void sendEmailVerification(user)
              .then(() => {
                if (active) {
                  setVerificationStatusMessage(
                    `Verifikacioni e-mail je poslan na ${user.email || 'vašu e-mail adresu'}. Otvorite link u poruci, pa dodirnite „Provjeri verifikaciju“.`
                  );
                }
              })
              .catch(() => {
                // User can still trigger resend manually via button
              });
          }
          return;
        }

        setIsEmailVerified(true);
        setVerificationStatusMessage(null);
        await loadVerifiedUserProfile(user);
        return;
      }

      setIsEmailVerified(false);
      setVerificationStatusMessage(null);
      setProfileLinkStatus('idle');
      setProfileLinkError(null);
      setUserProfileRole(null);
      setUserProfileReady(false);
      setServicesLoaded(false);
      setAppointments([]);
      setCustomers([]);
      setServices([]);
      setEmployees([]);
      setMaterials([]);
      setSettings(INITIAL_SETTINGS);
      setDataLoading(false);
      setAuthReady(true);
    });

    return () => {
      active = false;
      unsub();
    };
  }, []);

  // Firestore real-time listeners gated on authReady && userProfileReady && uid
  const uid = firebaseUser?.uid;
  useEffect(() => {
    if (!authReady || !userProfileReady || !uid) return;
    setDataLoading(true);

    const qAppointments = query(
      collection(db, 'appointments'),
      where('salonId', '==', SALON_ID),
      limit(400)
    );
    const qCustomers = query(
      collection(db, 'customers'),
      where('salonId', '==', SALON_ID),
      limit(400)
    );
    const qServices = query(
      collection(db, 'services'),
      where('salonId', '==', SALON_ID),
      limit(150)
    );
    const qEmployees = query(
      collection(db, 'employees'),
      where('salonId', '==', SALON_ID),
      limit(50)
    );
    const qMaterials = query(
      collection(db, 'materials'),
      where('salonId', '==', SALON_ID),
      limit(200)
    );
    const settingsRef = doc(db, 'settings', SALON_ID);

    const onListenerError = (err: unknown, op: OperationType, path: string) => {
      setDataLoading(false);
      const raw = err instanceof Error ? err.message : String(err);
      setSyncError(`Sinhronizacija (${path}): ${raw}`);
      try {
        handleFirestoreError(err, op, path);
      } catch (logged) {
        console.error(logged);
      }
    };

    const unsubApts = onSnapshot(
      qAppointments,
      (snap) => {
        const list: Appointment[] = snap.docs.map((d) => {
          const data = d.data();
          return {
            id: d.id,
            customerId: String(data.customerId || ''),
            customerName: String(data.customerName || ''),
            customerPhone: String(data.customerPhone || ''),
            date: String(data.date || ''),
            startTime: String(data.startTime || ''),
            durationMinutes: Number(data.durationMinutes || 30),
            serviceId: String(data.serviceId || ''),
            serviceName: String(data.serviceName || ''),
            services: Array.isArray(data.services)
              ? (data.services as AppointmentServiceItem[])
              : undefined,
            priceBam: Number(data.priceBam || 0),
            discountBam:
              typeof data.discountBam === 'number' ? data.discountBam : undefined,
            finalAmountBam:
              typeof data.finalAmountBam === 'number' ? data.finalAmountBam : undefined,
            paidAmountBam:
              typeof data.paidAmountBam === 'number' ? data.paidAmountBam : undefined,
            paymentStatus: data.paymentStatus as PaymentStatus | undefined,
            paymentMethod: data.paymentMethod as PaymentMethod | undefined,
            payments: Array.isArray(data.payments)
              ? (data.payments as PaymentTransaction[])
              : undefined,
            employeeId: String(data.employeeId || ''),
            employeeName: String(data.employeeName || ''),
            status: (data.status || 'zakazano') as AppointmentStatus,
            actualStartTime:
              typeof data.actualStartTime === 'string' ? data.actualStartTime : undefined,
            actualStartTimestamp:
              typeof data.actualStartTimestamp === 'number'
                ? data.actualStartTimestamp
                : undefined,
            actualEndTime:
              typeof data.actualEndTime === 'string' ? data.actualEndTime : undefined,
            delayMinutes:
              typeof data.delayMinutes === 'number' ? data.delayMinutes : undefined,
            cancellationReason:
              typeof data.cancellationReason === 'string'
                ? data.cancellationReason
                : undefined,
            note: String(data.note || ''),
            treatmentDetails: data.treatmentDetails as TreatmentDetails | undefined,
            treatmentFormulas: Array.isArray(data.treatmentFormulas)
              ? (data.treatmentFormulas as TreatmentDetails[])
              : undefined,
            materialUsages: Array.isArray(data.materialUsages)
              ? (data.materialUsages as MaterialUsageEntry[])
              : undefined,
            reminderLog: data.reminderLog as ReminderLog | undefined,
            nextVisitSuggestedDate:
              typeof data.nextVisitSuggestedDate === 'string'
                ? data.nextVisitSuggestedDate
                : undefined,
            loyaltyPointsAwarded:
              typeof data.loyaltyPointsAwarded === 'number'
                ? data.loyaltyPointsAwarded
                : undefined,
            createdAt: toIsoString(data.createdAt),
            updatedAt: toIsoString(data.updatedAt),
          };
        });
        setAppointments(list);
        setDataLoading(false);
      },
      (err) => onListenerError(err, OperationType.LIST, 'appointments')
    );

    const unsubCust = onSnapshot(
      qCustomers,
      (snap) => {
        const list: Customer[] = snap.docs.map((d) => {
          const data = d.data();
          return {
            id: d.id,
            firstName: String(data.firstName || ''),
            lastName: String(data.lastName || ''),
            phone: String(data.phone || ''),
            notes: String(data.notes || ''),
            preferences:
              typeof data.preferences === 'string' ? data.preferences : undefined,
            birthDate: typeof data.birthDate === 'string' ? data.birthDate : undefined,
            firstVisitDate: String(data.firstVisitDate || getTodayISO()),
            loyaltyPoints:
              typeof data.loyaltyPoints === 'number' ? data.loyaltyPoints : 0,
            loyaltyAdjustments: Array.isArray(data.loyaltyAdjustments)
              ? (data.loyaltyAdjustments as LoyaltyAdjustment[])
              : undefined,
          };
        });
        setCustomers(list);
      },
      (err) => onListenerError(err, OperationType.LIST, 'customers')
    );

    const unsubSrv = onSnapshot(
      qServices,
      (snap) => {
        const list: ServiceItem[] = sortServices(
          snap.docs.map((d) => {
            const data = d.data();
            return {
              id: d.id,
              name: String(data.name || ''),
              defaultDurationMinutes: Number(data.defaultDurationMinutes || 30),
              defaultPriceBam: Number(data.defaultPriceBam || 0),
              category: (data.category || 'Šišanje') as ServiceItem['category'],
              description:
                typeof data.description === 'string' ? data.description : undefined,
              recommendedIntervalDays:
                typeof data.recommendedIntervalDays === 'number'
                  ? data.recommendedIntervalDays
                  : undefined,
              active: Boolean(data.active ?? true),
            };
          })
        );
        setServices(list);
        setServicesLoaded(true);
      },
      (err) => {
        setServicesLoaded(true);
        onListenerError(err, OperationType.LIST, 'services');
      }
    );

    const unsubEmp = onSnapshot(
      qEmployees,
      (snap) => {
        const list: Employee[] = snap.docs.map((d) => {
          const data = d.data();
          return {
            id: d.id,
            name: String(data.name || ''),
            role: (data.role || 'stylist') as Employee['role'],
            title: String(data.title || ''),
            phone: String(data.phone || ''),
            avatar: String(data.avatar || '/src/assets/images/stylist_ana_1796821299153.jpg'),
            active: Boolean(data.active ?? true),
            schedule: (data.schedule || INITIAL_SETTINGS.workingHours) as Employee['schedule'],
          };
        });
        setEmployees(list);
      },
      (err) => onListenerError(err, OperationType.LIST, 'employees')
    );

    const unsubMat = onSnapshot(
      qMaterials,
      (snap) => {
        const list: MaterialItem[] = snap.docs.map((d) => {
          const data = d.data();
          return {
            id: d.id,
            name: String(data.name || ''),
            brand: String(data.brand || ''),
            category: String(data.category || ''),
            quantity: Number(data.quantity || 0),
            unit: String(data.unit || 'kom'),
            minThreshold: Number(data.minThreshold || 0),
            purchasePriceBam:
              typeof data.purchasePriceBam === 'number'
                ? data.purchasePriceBam
                : undefined,
            lastPurchaseDate:
              typeof data.lastPurchaseDate === 'string'
                ? data.lastPurchaseDate
                : undefined,
            notes: typeof data.notes === 'string' ? data.notes : undefined,
          };
        });
        setMaterials(list);
      },
      (err) => onListenerError(err, OperationType.LIST, 'materials')
    );

    const unsubSettings = onSnapshot(
      settingsRef,
      (snap) => {
        setHasSettingsDoc(snap.exists());
        if (snap.exists()) {
          const data = snap.data();
          setSettings({
            salonName: String(data.salonName || INITIAL_SETTINGS.salonName),
            city: String(data.city || INITIAL_SETTINGS.city),
            address: String(data.address || INITIAL_SETTINGS.address),
            workingHours: (data.workingHours || INITIAL_SETTINGS.workingHours) as SalonSettings['workingHours'],
            slotIntervalMinutes: data.slotIntervalMinutes === 15 ? 15 : 30,
            notificationsEnabled: Boolean(data.notificationsEnabled ?? true),
            reminderMinutesBefore: Number(data.reminderMinutesBefore || 60),
            loyaltySettings: {
              ...DEFAULT_LOYALTY_SETTINGS,
              ...(data.loyaltySettings || {}),
            },
          });
        }
      },
      (err) => onListenerError(err, OperationType.GET, `settings/${SALON_ID}`)
    );

    return () => {
      unsubApts();
      unsubCust();
      unsubSrv();
      unsubEmp();
      unsubMat();
      unsubSettings();
    };
  }, [authReady, userProfileReady, uid]);

  const effectiveEmployees = employees.length > 0 ? employees : INITIAL_EMPLOYEES;
  const effectiveServices = useMemo(() => {
    if (services.length === 0) return SORTED_INITIAL_SERVICES;
    return services;
  }, [services]);

  const currentUser = useMemo(() => {
    return (
      effectiveEmployees.find((e) => e.id === currentUserId) ||
      effectiveEmployees[0] ||
      INITIAL_EMPLOYEES[0]
    );
  }, [effectiveEmployees, currentUserId]);

  // Sync local reminder timers & trigger reminder modal when inside reminder window
  useEffect(() => {
    if (!authReady || !firebaseUser) return;
    syncAppointmentReminders(
      appointments,
      settings.notificationsEnabled,
      settings.reminderMinutesBefore,
      (apt) => {
        setPendingReminderIsAuto(true);
        setPendingReminderAppointment(apt);
      }
    );
  }, [
    authReady,
    firebaseUser,
    appointments,
    settings.notificationsEnabled,
    settings.reminderMinutesBefore,
  ]);

  // One-time safe sync for owner so modern 17 salon services persist into Firestore automatically
  useEffect(() => {
    if (!authReady || !userProfileReady || !uid || !servicesLoaded) return;
    const isOwnerAccount = userProfileRole === 'owner' && currentUser.role === 'owner';
    if (!isOwnerAccount) return;

    try {
      if (localStorage.getItem(MODERN_CATALOG_SYNC_KEY) === '1') return;
    } catch {
      // Ignore storage errors
    }

    const existingIds = new Set(services.map((s) => s.id));
    const missingServices = INITIAL_SERVICES.filter((s) => !existingIds.has(s.id));
    if (missingServices.length === 0) {
      try {
        localStorage.setItem(MODERN_CATALOG_SYNC_KEY, '1');
      } catch {
        // Ignore storage errors
      }
      return;
    }

    let cancelled = false;
    (async () => {
      try {
        const snaps = await Promise.all(
          missingServices.map((srv) => getDoc(doc(db, 'services', srv.id)))
        );
        if (cancelled) return;
        const batch = writeBatch(db);
        let ops = 0;
        missingServices.forEach((srv, idx) => {
          if (!snaps[idx].exists()) {
            batch.set(doc(db, 'services', srv.id), {
              ...srv,
              salonId: SALON_ID,
              createdAt: serverTimestamp(),
              updatedAt: serverTimestamp(),
            });
            ops += 1;
          }
        });
        if (ops > 0) {
          await batch.commit();
        }
        try {
          localStorage.setItem(MODERN_CATALOG_SYNC_KEY, '1');
        } catch {
          // Ignore storage errors
        }
      } catch (err) {
        console.warn('Modern services one-time sync skipped:', err);
      }
    })();

    return () => {
      cancelled = true;
    };
  }, [authReady, userProfileReady, uid, servicesLoaded, services, userProfileRole, currentUser.role]);

  // One-time safe sync for owner so salon & employee working hours match 09-18h (Sat 08-16h) with no breaks
  useEffect(() => {
    if (!authReady || !userProfileReady || !uid || !hasSettingsDoc) return;
    const isOwnerAccount = userProfileRole === 'owner' && currentUser.role === 'owner';
    if (!isOwnerAccount) return;

    try {
      if (localStorage.getItem(WORKING_HOURS_SYNC_KEY) === '1') return;
    } catch {
      // Ignore storage errors
    }

    let cancelled = false;
    (async () => {
      try {
        const batch = writeBatch(db);
        batch.update(doc(db, 'settings', SALON_ID), {
          workingHours: DEFAULT_SALON_HOURS,
          updatedAt: serverTimestamp(),
        });
        employees.forEach((emp) => {
          batch.update(doc(db, 'employees', emp.id), {
            schedule: DEFAULT_SALON_HOURS,
            updatedAt: serverTimestamp(),
          });
        });
        if (!cancelled) {
          await batch.commit();
          try {
            localStorage.setItem(WORKING_HOURS_SYNC_KEY, '1');
          } catch {
            // Ignore storage errors
          }
        }
      } catch (err) {
        console.warn('Working hours one-time sync skipped:', err);
      }
    })();

    return () => {
      cancelled = true;
    };
  }, [authReady, userProfileReady, uid, hasSettingsDoc, employees, userProfileRole, currentUser.role]);

  const findCustomerByPhone = (phone: string): Customer | undefined => {
    const targetDigits = normalizePhoneDigits(phone);
    if (!targetDigits || targetDigits.length < 6) return undefined;
    return customers.find((c) => normalizePhoneDigits(c.phone) === targetDigits);
  };

  const runFirestoreWrite = async (
    promise: Promise<void>,
    operationType: OperationType,
    path: string
  ) => {
    if (!auth.currentUser) {
      promise.catch(() => {});
      const msg =
        'Nema aktivne Firebase sesije na ovom uređaju — izmjena nije upisana u zaštićenu bazu.';
      setSyncError(msg);
      throw new Error(msg);
    }

    const handleErr = (err: unknown): never => {
      const raw = err instanceof Error ? err.message : String(err);
      setSyncError(`Čuvanje nije uspjelo (${path}): ${raw}`);
      return handleFirestoreError(err, operationType, path);
    };

    if (!navigator.onLine) {
      promise.catch((err) => {
        try {
          handleErr(err);
        } catch (logged) {
          console.error(logged);
        }
      });
      return;
    }

    try {
      await promise;
      setSyncError(null);
    } catch (err) {
      handleErr(err);
    }
  };

  const addAppointment = async (
    apt: Omit<Appointment, 'id' | 'createdAt' | 'updatedAt'>
  ): Promise<Appointment> => {
    const id = makeId('apt');
    const now = new Date().toISOString();
    const cleanedTreatment = sanitizeTreatmentDetails(apt.treatmentDetails);
    const cleanedFormulas = sanitizeTreatmentFormulas(apt.treatmentFormulas);
    const safeDate = normalizeDateISO(apt.date);
    const safeStartTime = normalizeTimeHHMM(apt.startTime);
    const cleanServices =
      Array.isArray(apt.services) && apt.services.length > 0
        ? apt.services.slice(0, 10).map((s) => ({
            serviceId: clamp(s.serviceId || 'custom-service', 128),
            serviceName: clamp(s.serviceName, 100, 'Usluga salona'),
            durationMinutes: Math.max(15, Math.min(600, Number(s.durationMinutes) || 30)),
            priceBam: Math.max(0, Math.min(10000, Number(s.priceBam) || 0)),
          }))
        : undefined;

    const totalPrice = Math.max(0, Math.min(10000, Number(apt.priceBam) || 0));
    const discountBam = Math.max(0, Math.min(totalPrice, Number(apt.discountBam) || 0));
    const finalAmountBam = Math.max(0, totalPrice - discountBam);

    const created: Appointment = {
      ...apt,
      id,
      date: safeDate,
      startTime: safeStartTime,
      customerId: clamp(apt.customerId, 128, makeId('cust')),
      customerName: clamp(apt.customerName, 120, 'Klijent'),
      customerPhone: clamp(apt.customerPhone, 40, '065 000 000'),
      serviceId: clamp(apt.serviceId || cleanServices?.[0]?.serviceId || 'custom-service', 128),
      serviceName: clamp(
        apt.serviceName || cleanServices?.map((s) => s.serviceName).join(' + '),
        240,
        'Usluga salona'
      ),
      services: cleanServices,
      priceBam: totalPrice,
      discountBam,
      finalAmountBam,
      paidAmountBam: finalAmountBam,
      paymentStatus: 'placeno',
      employeeId: clamp(apt.employeeId || 'emp-dragana', 128),
      employeeName: clamp(apt.employeeName, 80, 'Dragana'),
      note: clamp(apt.note, 1000),
      treatmentDetails: cleanedTreatment || cleanedFormulas?.[0],
      treatmentFormulas: cleanedFormulas,
      createdAt: now,
      updatedAt: now,
    };

    const payload: Record<string, unknown> = {
      id,
      salonId: SALON_ID,
      customerId: created.customerId,
      customerName: created.customerName,
      customerPhone: created.customerPhone,
      date: safeDate,
      startTime: safeStartTime,
      durationMinutes: Math.max(15, Math.min(600, Number(created.durationMinutes) || 30)),
      serviceId: created.serviceId,
      serviceName: created.serviceName,
      priceBam: created.priceBam,
      discountBam: created.discountBam,
      finalAmountBam: created.finalAmountBam,
      paidAmountBam: created.paidAmountBam,
      paymentStatus: created.paymentStatus,
      employeeId: created.employeeId,
      employeeName: created.employeeName,
      status: created.status,
      note: created.note,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (cleanServices) payload.services = cleanServices;
    if (created.treatmentDetails) payload.treatmentDetails = created.treatmentDetails;
    if (cleanedFormulas) payload.treatmentFormulas = cleanedFormulas;

    await runFirestoreWrite(
      setDoc(doc(db, 'appointments', id), payload),
      OperationType.CREATE,
      `appointments/${id}`
    );

    // If booked < reminderMinutesBefore ahead today, offer sending reminder right away
    if (safeDate === getTodayISO()) {
      const [y, m, d] = safeDate.split('-').map(Number);
      const [hh, mm] = safeStartTime.split(':').map(Number);
      const aptMs = new Date(y, m - 1, d, hh, mm).getTime();
      const diffMin = (aptMs - Date.now()) / 60000;
      const threshold = settings.reminderMinutesBefore || 60;
      if (diffMin > 0 && diffMin <= threshold) {
        setPendingReminderIsAuto(true);
        setPendingReminderAppointment(created);
      }
    }

    return created;
  };

  const updateAppointment = async (id: string, patch: Partial<Appointment>) => {
    const safePatch: Record<string, unknown> = { updatedAt: serverTimestamp() };
    if (patch.customerId !== undefined) safePatch.customerId = clamp(patch.customerId, 128);
    if (patch.customerName !== undefined) safePatch.customerName = clamp(patch.customerName, 120, 'Klijent');
    if (patch.customerPhone !== undefined) safePatch.customerPhone = clamp(patch.customerPhone, 40, '065 000 000');
    if (patch.date !== undefined) safePatch.date = normalizeDateISO(patch.date);
    if (patch.startTime !== undefined) safePatch.startTime = normalizeTimeHHMM(patch.startTime);
    if (patch.durationMinutes !== undefined)
      safePatch.durationMinutes = Math.max(15, Math.min(600, Number(patch.durationMinutes)));
    if (patch.serviceId !== undefined) safePatch.serviceId = clamp(patch.serviceId || 'custom-service', 128);
    if (patch.serviceName !== undefined) safePatch.serviceName = clamp(patch.serviceName, 240, 'Usluga salona');
    if (patch.services !== undefined) {
      safePatch.services = patch.services.slice(0, 10).map((s) => ({
        serviceId: clamp(s.serviceId || 'custom-service', 128),
        serviceName: clamp(s.serviceName, 100, 'Usluga salona'),
        durationMinutes: Math.max(15, Math.min(600, Number(s.durationMinutes) || 30)),
        priceBam: Math.max(0, Math.min(10000, Number(s.priceBam) || 0)),
      }));
    }
    if (patch.priceBam !== undefined)
      safePatch.priceBam = Math.max(0, Math.min(10000, Number(patch.priceBam)));
    if (patch.discountBam !== undefined)
      safePatch.discountBam = Math.max(0, Math.min(10000, Number(patch.discountBam)));
    if (patch.finalAmountBam !== undefined)
      safePatch.finalAmountBam = Math.max(0, Math.min(10000, Number(patch.finalAmountBam)));
    if (patch.employeeId !== undefined) safePatch.employeeId = clamp(patch.employeeId || 'emp-dragana', 128);
    if (patch.employeeName !== undefined) safePatch.employeeName = clamp(patch.employeeName, 80, 'Dragana');
    if (patch.status !== undefined) safePatch.status = patch.status;
    if (patch.delayMinutes !== undefined)
      safePatch.delayMinutes = Math.max(0, Math.min(300, Number(patch.delayMinutes) || 0));
    if (patch.cancellationReason !== undefined)
      safePatch.cancellationReason = clamp(patch.cancellationReason, 400);
    if (patch.note !== undefined) safePatch.note = clamp(patch.note, 1000);
    if (patch.nextVisitSuggestedDate !== undefined)
      safePatch.nextVisitSuggestedDate = clamp(patch.nextVisitSuggestedDate, 10);
    if (patch.treatmentFormulas !== undefined) {
      const cleanedFormulas = sanitizeTreatmentFormulas(patch.treatmentFormulas);
      if (cleanedFormulas) {
        safePatch.treatmentFormulas = cleanedFormulas;
        safePatch.treatmentDetails = cleanedFormulas[0];
      }
    } else if (patch.treatmentDetails !== undefined) {
      const cleaned = sanitizeTreatmentDetails(patch.treatmentDetails);
      if (cleaned) safePatch.treatmentDetails = cleaned;
    }

    await runFirestoreWrite(
      updateDoc(doc(db, 'appointments', id), safePatch),
      OperationType.UPDATE,
      `appointments/${id}`
    );
  };

  const updateAppointmentStatus = async (
    id: string,
    status: AppointmentStatus,
    finalPriceBam?: number,
    treatmentDetails?: TreatmentDetails
  ) => {
    const apt = appointments.find((a) => a.id === id);
    const safePatch: Record<string, unknown> = {
      status,
      updatedAt: serverTimestamp(),
    };
    if (finalPriceBam !== undefined) {
      const clampedPrice = Math.max(0, Math.min(10000, Number(finalPriceBam)));
      safePatch.priceBam = clampedPrice;
      const discount = apt?.discountBam || 0;
      const finalAmt = Math.max(0, clampedPrice - discount);
      safePatch.finalAmountBam = finalAmt;
      safePatch.paidAmountBam = finalAmt;
      safePatch.paymentStatus = 'placeno';
    }
    const cleaned = sanitizeTreatmentDetails(treatmentDetails);
    if (cleaned) {
      safePatch.treatmentDetails = cleaned;
    }

    const loyaltyCfg = settings.loyaltySettings || DEFAULT_LOYALTY_SETTINGS;
    if (
      status === 'zavrseno' &&
      apt &&
      loyaltyCfg.enabled &&
      !apt.loyaltyPointsAwarded
    ) {
      const effectiveAmount =
        finalPriceBam !== undefined
          ? Math.max(0, Math.max(0, Math.min(10000, Number(finalPriceBam))) - (apt.discountBam || 0))
          : getAppointmentFinalAmount(apt);
      const earned =
        (loyaltyCfg.pointsPerVisit || 0) +
        Math.floor(effectiveAmount / 10) * (loyaltyCfg.pointsPer10Bam || 0);
      const cust = customers.find((c) => c.id === apt.customerId);
      if (cust && earned > 0) {
        const batch = writeBatch(db);
        safePatch.loyaltyPointsAwarded = earned;
        batch.update(doc(db, 'appointments', id), safePatch);
        batch.update(doc(db, 'customers', cust.id), {
          loyaltyPoints: (cust.loyaltyPoints || 0) + earned,
          updatedAt: serverTimestamp(),
        });
        await runFirestoreWrite(batch.commit(), OperationType.UPDATE, `appointments/${id}`);
        return;
      }
    }

    await runFirestoreWrite(
      updateDoc(doc(db, 'appointments', id), safePatch),
      OperationType.UPDATE,
      `appointments/${id}`
    );
  };

  const startTreatment = async (id: string) => {
    const apt = appointments.find((a) => a.id === id);
    if (!apt) throw new Error('Termin nije pronađen.');
    if (apt.status === 'otkazano' || apt.status === 'nije_dosao') {
      throw new Error('Otkazani termin nije moguće pokrenuti.');
    }
    if (apt.status === 'zavrseno') {
      throw new Error('Završeni termin je već okončan.');
    }
    if (apt.status === 'u_toku') {
      throw new Error('Tretman je već u toku.');
    }

    await runFirestoreWrite(
      updateDoc(doc(db, 'appointments', id), {
        status: 'u_toku',
        actualStartTime: getCurrentTimeHHMM(),
        actualStartTimestamp: Date.now(),
        updatedAt: serverTimestamp(),
      }),
      OperationType.UPDATE,
      `appointments/${id}`
    );
  };

  const completeTreatmentAndCheckout = async (
    payload: CheckoutPayload
  ): Promise<{ pointsEarned: number }> => {
    const apt = appointments.find((a) => a.id === payload.appointmentId);
    if (!apt) throw new Error('Termin nije pronađen.');

    const cleanServices =
      payload.services.length > 0
        ? payload.services.slice(0, 10).map((s) => ({
            serviceId: clamp(s.serviceId || 'custom-service', 128),
            serviceName: clamp(s.serviceName, 100, 'Usluga salona'),
            durationMinutes: Math.max(15, Math.min(600, Number(s.durationMinutes) || 30)),
            priceBam: Math.max(0, Math.min(10000, Number(s.priceBam) || 0)),
          }))
        : [
            {
              serviceId: apt.serviceId,
              serviceName: apt.serviceName,
              durationMinutes: apt.durationMinutes,
              priceBam: apt.priceBam,
            },
          ];

    const totalPrice = cleanServices.reduce((s, item) => s + item.priceBam, 0);
    const totalDuration = Math.max(
      15,
      Math.min(600, cleanServices.reduce((s, item) => s + item.durationMinutes, 0))
    );
    const discountBam = Math.max(0, Math.min(totalPrice, Number(payload.discountBam) || 0));
    const finalAmountBam = Math.max(0, totalPrice - discountBam);

    const newPaidTotal = finalAmountBam;
    const computedStatus: PaymentStatus = 'placeno';

    const existingPayments = Array.isArray(apt.payments) ? [...apt.payments] : [];
    if (finalAmountBam > 0) {
      existingPayments.push({
        id: makeId('pay'),
        amountBam: finalAmountBam,
        method: payload.paymentMethod,
        date: getTodayISO(),
        time: getCurrentTimeHHMM(),
        note: clamp(payload.paymentNote || 'Naplata tretmana', 120),
      });
    }

    const cleanedFormulas = sanitizeTreatmentFormulas(payload.treatmentFormulas);
    const batch = writeBatch(db);
    const aptRef = doc(db, 'appointments', apt.id);

    const aptUpdate: Record<string, unknown> = {
      status: 'zavrseno',
      actualEndTime: apt.actualEndTime || getCurrentTimeHHMM(),
      services: cleanServices,
      serviceId: cleanServices[0].serviceId,
      serviceName: clamp(cleanServices.map((s) => s.serviceName).join(' + '), 240),
      durationMinutes: totalDuration,
      priceBam: totalPrice,
      discountBam,
      finalAmountBam,
      paidAmountBam: newPaidTotal,
      paymentStatus: computedStatus,
      paymentMethod: payload.paymentMethod,
      payments: existingPayments.slice(-10),
      updatedAt: serverTimestamp(),
    };

    if (cleanedFormulas) {
      aptUpdate.treatmentFormulas = cleanedFormulas;
      aptUpdate.treatmentDetails = cleanedFormulas[0];
    }
    if (payload.nextVisitSuggestedDate) {
      aptUpdate.nextVisitSuggestedDate = normalizeDateISO(payload.nextVisitSuggestedDate);
    }

    // Confirmed material deduction (never automatic without user checkbox!)
    if (
      payload.confirmMaterialDeduction &&
      Array.isArray(payload.materialUsages) &&
      payload.materialUsages.length > 0
    ) {
      const cleanUsages = payload.materialUsages.slice(0, 10).filter((u) => u.quantityUsed > 0);
      if (cleanUsages.length > 0) {
        aptUpdate.materialUsages = cleanUsages;
        for (const usage of cleanUsages) {
          const mat = materials.find((m) => m.id === usage.materialId);
          if (mat) {
            const newQty = Math.max(0, Number((mat.quantity - usage.quantityUsed).toFixed(2)));
            batch.update(doc(db, 'materials', mat.id), {
              quantity: newQty,
              updatedAt: serverTimestamp(),
            });
          }
        }
      }
    }

    // Loyalty points: never award twice for the same appointment!
    let pointsEarned = 0;
    const loyaltyCfg = settings.loyaltySettings || DEFAULT_LOYALTY_SETTINGS;
    if (
      loyaltyCfg.enabled &&
      newPaidTotal > 0 &&
      !apt.loyaltyPointsAwarded
    ) {
      const cust = customers.find((c) => c.id === apt.customerId);
      if (cust) {
        pointsEarned =
          (loyaltyCfg.pointsPerVisit || 0) +
          Math.floor(newPaidTotal / 10) * (loyaltyCfg.pointsPer10Bam || 0);
        if (pointsEarned > 0) {
          aptUpdate.loyaltyPointsAwarded = pointsEarned;
          const curPoints = cust.loyaltyPoints || 0;
          batch.update(doc(db, 'customers', cust.id), {
            loyaltyPoints: curPoints + pointsEarned,
            updatedAt: serverTimestamp(),
          });
        }
      }
    }

    batch.update(aptRef, aptUpdate);
    await runFirestoreWrite(batch.commit(), OperationType.UPDATE, `appointments/${apt.id}`);
    return { pointsEarned };
  };

  const recordFollowUpPayment = async (
    appointmentId: string,
    amountBam: number,
    method: PaymentMethod,
    note?: string
  ) => {
    const apt = appointments.find((a) => a.id === appointmentId);
    if (!apt) throw new Error('Termin nije pronađen.');

    const finalAmount = getAppointmentFinalAmount(apt);
    const alreadyPaid = getAppointmentPaidAmount(apt);
    const remaining = Math.max(0, finalAmount - alreadyPaid);
    const paymentAmt = Math.max(0, Math.min(remaining, Number(amountBam) || 0));
    if (paymentAmt <= 0) return;

    const newPaidTotal = alreadyPaid + paymentAmt;
    const newStatus: PaymentStatus =
      newPaidTotal >= finalAmount ? 'placeno' : 'djelimicno';

    const paymentsList = Array.isArray(apt.payments) ? [...apt.payments] : [];
    paymentsList.push({
      id: makeId('pay'),
      amountBam: paymentAmt,
      method,
      date: getTodayISO(),
      time: getCurrentTimeHHMM(),
      note: clamp(note || 'Naknadna uplata', 120),
    });

    const batch = writeBatch(db);
    const aptUpdate: Record<string, unknown> = {
      paidAmountBam: newPaidTotal,
      paymentStatus: newStatus,
      paymentMethod: method,
      payments: paymentsList.slice(-10),
      updatedAt: serverTimestamp(),
    };

    // Award loyalty points if this was previously unpaid and never awarded yet
    const loyaltyCfg = settings.loyaltySettings || DEFAULT_LOYALTY_SETTINGS;
    if (loyaltyCfg.enabled && !apt.loyaltyPointsAwarded) {
      const cust = customers.find((c) => c.id === apt.customerId);
      if (cust) {
        const earned =
          (loyaltyCfg.pointsPerVisit || 0) +
          Math.floor(newPaidTotal / 10) * (loyaltyCfg.pointsPer10Bam || 0);
        if (earned > 0) {
          aptUpdate.loyaltyPointsAwarded = earned;
          batch.update(doc(db, 'customers', cust.id), {
            loyaltyPoints: (cust.loyaltyPoints || 0) + earned,
            updatedAt: serverTimestamp(),
          });
        }
      }
    }

    batch.update(doc(db, 'appointments', appointmentId), aptUpdate);
    await runFirestoreWrite(
      batch.commit(),
      OperationType.UPDATE,
      `appointments/${appointmentId}`
    );
  };

  const logAppointmentReminder = async (
    appointmentId: string,
    patch: Partial<ReminderLog> & { statusLabel: string }
  ) => {
    const apt = appointments.find((a) => a.id === appointmentId);
    if (!apt) return;

    const existingLog = apt.reminderLog || { statusLabel: 'Nije poslano' };
    const nextLog: ReminderLog = {
      ...existingLog,
      statusLabel: clamp(patch.statusLabel, 60),
    };
    if (patch.notificationShownAt) nextLog.notificationShownAt = clamp(patch.notificationShownAt, 40);
    if (patch.selectedChannel) nextLog.selectedChannel = patch.selectedChannel as MessagingChannel;
    if (patch.appOpenedAt) nextLog.appOpenedAt = clamp(patch.appOpenedAt, 40);

    await runFirestoreWrite(
      updateDoc(doc(db, 'appointments', appointmentId), {
        reminderLog: nextLog,
        updatedAt: serverTimestamp(),
      }),
      OperationType.UPDATE,
      `appointments/${appointmentId}`
    );
  };

  const verifyActionPassword = async (password: string) => {
    const user = auth.currentUser;
    if (!user || !user.email) {
      throw new Error('Nema aktivne prijavljene sesije za provjeru lozinke.');
    }
    if (!password) {
      throw new Error('Unesite lozinku za potvrdu brisanja.');
    }
    try {
      const cred = EmailAuthProvider.credential(user.email, password);
      await reauthenticateWithCredential(user, cred);
    } catch (err) {
      const code =
        typeof err === 'object' && err !== null && 'code' in err
          ? String((err as { code?: string }).code || '')
          : '';
      if (
        code === 'auth/wrong-password' ||
        code === 'auth/invalid-credential' ||
        code === 'auth/invalid-login-credentials'
      ) {
        throw new Error('Pogrešna lozinka. Pokušajte ponovo.');
      }
      if (code === 'auth/too-many-requests') {
        throw new Error('Previše neuspješnih pokušaja. Sačekajte minut i pokušajte ponovo.');
      }
      throw new Error('Provjera lozinke nije uspjela. Pokušajte ponovo.');
    }
  };

  const deleteAppointment = async (id: string) => {
    await runFirestoreWrite(
      deleteDoc(doc(db, 'appointments', id)),
      OperationType.DELETE,
      `appointments/${id}`
    );
  };

  const deleteAppointmentsBatch = async (ids: string[]) => {
    if (ids.length === 0) return;
    const batch = writeBatch(db);
    for (const id of ids) {
      batch.delete(doc(db, 'appointments', id));
    }
    await runFirestoreWrite(batch.commit(), OperationType.DELETE, 'appointments/batch');
  };

  const deleteCustomer = async (id: string, deleteLinkedAppointments = true) => {
    const batch = writeBatch(db);
    batch.delete(doc(db, 'customers', id));
    if (deleteLinkedAppointments) {
      const linked = appointments.filter((a) => a.customerId === id);
      for (const apt of linked) {
        batch.delete(doc(db, 'appointments', apt.id));
      }
    }
    await runFirestoreWrite(batch.commit(), OperationType.DELETE, `customers/${id}`);
  };

  const deleteCustomersBatch = async (ids: string[], deleteLinkedAppointments = true) => {
    if (ids.length === 0) return;
    const idSet = new Set(ids);
    const batch = writeBatch(db);
    for (const id of idSet) {
      batch.delete(doc(db, 'customers', id));
    }
    if (deleteLinkedAppointments) {
      for (const apt of appointments) {
        if (idSet.has(apt.customerId)) {
          batch.delete(doc(db, 'appointments', apt.id));
        }
      }
    }
    await runFirestoreWrite(batch.commit(), OperationType.DELETE, 'customers/batch');
  };

  const addCustomer = async (
    cust: Omit<Customer, 'id' | 'firstVisitDate'> & { firstVisitDate?: string }
  ): Promise<Customer> => {
    const id = makeId('cust');
    const created: Customer = {
      id,
      firstName: clamp(cust.firstName, 60, 'Klijent'),
      lastName: clamp(cust.lastName, 60),
      phone: clamp(cust.phone, 40, '065 000 000'),
      notes: clamp(cust.notes, 1000),
      preferences: clamp(cust.preferences, 600),
      birthDate: clamp(cust.birthDate, 10),
      firstVisitDate: normalizeDateISO(cust.firstVisitDate),
      loyaltyPoints: 0,
    };

    const payload: Record<string, unknown> = {
      id: created.id,
      salonId: SALON_ID,
      firstName: created.firstName,
      lastName: created.lastName,
      phone: created.phone,
      notes: created.notes,
      firstVisitDate: created.firstVisitDate,
      loyaltyPoints: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (created.preferences) payload.preferences = created.preferences;
    if (created.birthDate) payload.birthDate = created.birthDate;

    await runFirestoreWrite(
      setDoc(doc(db, 'customers', id), payload),
      OperationType.CREATE,
      `customers/${id}`
    );
    return created;
  };

  const updateCustomer = async (id: string, patch: Partial<Customer>) => {
    const safePatch: Record<string, unknown> = { updatedAt: serverTimestamp() };
    if (patch.firstName !== undefined) safePatch.firstName = clamp(patch.firstName, 60, 'Klijent');
    if (patch.lastName !== undefined) safePatch.lastName = clamp(patch.lastName, 60);
    if (patch.phone !== undefined) safePatch.phone = clamp(patch.phone, 40, '065 000 000');
    if (patch.notes !== undefined) safePatch.notes = clamp(patch.notes, 1000);
    if (patch.preferences !== undefined) safePatch.preferences = clamp(patch.preferences, 600);
    if (patch.birthDate !== undefined) safePatch.birthDate = clamp(patch.birthDate, 10);
    if (patch.firstVisitDate !== undefined) safePatch.firstVisitDate = normalizeDateISO(patch.firstVisitDate);

    await runFirestoreWrite(
      updateDoc(doc(db, 'customers', id), safePatch),
      OperationType.UPDATE,
      `customers/${id}`
    );
  };

  const adjustCustomerLoyaltyPoints = async (
    customerId: string,
    delta: number,
    reason: string
  ) => {
    const cust = customers.find((c) => c.id === customerId);
    if (!cust) return;
    const nextPoints = Math.max(0, (cust.loyaltyPoints || 0) + delta);
    const adjustments = Array.isArray(cust.loyaltyAdjustments)
      ? [...cust.loyaltyAdjustments]
      : [];
    adjustments.unshift({
      date: getTodayISO(),
      delta,
      reason: clamp(reason, 160, 'Ručna korekcija vlasnice'),
    });

    const patch: Record<string, unknown> = {
      loyaltyPoints: nextPoints,
      updatedAt: serverTimestamp(),
    };
    if (userProfileRole === 'owner') {
      patch.loyaltyAdjustments = adjustments.slice(0, 20);
    }

    await runFirestoreWrite(
      updateDoc(doc(db, 'customers', customerId), patch),
      OperationType.UPDATE,
      `customers/${customerId}`
    );
  };

  const redeemCustomerLoyaltyReward = async (
    appointmentId: string
  ): Promise<{ discountBam: number; discountPercent: number; remainingPoints: number }> => {
    const apt = appointments.find((a) => a.id === appointmentId);
    if (!apt) throw new Error('Termin nije pronađen.');
    const cust = customers.find((c) => c.id === apt.customerId);
    if (!cust) throw new Error('Klijentica nije pronađena.');

    const loyaltyCfg = settings.loyaltySettings || DEFAULT_LOYALTY_SETTINGS;
    if (!loyaltyCfg.enabled) {
      throw new Error('Program lojalnosti je trenutno isključen.');
    }
    const threshold = Math.max(1, loyaltyCfg.rewardThresholdPoints || 100);
    const currentPoints = cust.loyaltyPoints || 0;
    if (currentPoints < threshold) {
      throw new Error(
        `Klijentica trenutno ima ${currentPoints} od potrebnih ${threshold} bodova.`
      );
    }

    const discountPercent = Math.max(0, Math.min(100, loyaltyCfg.rewardDiscountPercent || 15));
    const basePrice = Math.max(0, Number(apt.priceBam) || 0);
    const discountBam = Math.min(basePrice, Math.round((basePrice * discountPercent) / 100));
    const finalAmountBam = Math.max(0, basePrice - discountBam);
    const remainingPoints = Math.max(0, currentPoints - threshold);

    const rewardNote = `Popust lojalnosti -${discountPercent}% (-${discountBam} KM)`;
    const nextNote = apt.note?.includes('Popust lojalnosti')
      ? apt.note
      : apt.note
      ? clamp(`${apt.note} · ${rewardNote}`, 1000)
      : rewardNote;

    const adjustments = Array.isArray(cust.loyaltyAdjustments)
      ? [...cust.loyaltyAdjustments]
      : [];
    adjustments.unshift({
      date: getTodayISO(),
      delta: -threshold,
      reason: clamp(`Iskorišten popust -${discountPercent}% (${apt.date})`, 160),
    });

    const batch = writeBatch(db);
    batch.update(doc(db, 'appointments', apt.id), {
      discountBam,
      finalAmountBam,
      paidAmountBam: finalAmountBam,
      paymentStatus: 'placeno',
      note: nextNote,
      updatedAt: serverTimestamp(),
    });

    const custPatch: Record<string, unknown> = {
      loyaltyPoints: remainingPoints,
      updatedAt: serverTimestamp(),
    };
    if (userProfileRole === 'owner') {
      custPatch.loyaltyAdjustments = adjustments.slice(0, 20);
    }
    batch.update(doc(db, 'customers', cust.id), custPatch);

    await runFirestoreWrite(batch.commit(), OperationType.UPDATE, `appointments/${apt.id}`);
    return { discountBam, discountPercent, remainingPoints };
  };

  const addService = async (srv: Omit<ServiceItem, 'id'>): Promise<ServiceItem> => {
    const id = makeId('srv');
    const created: ServiceItem = {
      id,
      name: clamp(srv.name, 100, 'Usluga'),
      defaultDurationMinutes: Math.max(15, Math.min(600, Number(srv.defaultDurationMinutes) || 30)),
      defaultPriceBam: Math.max(0, Math.min(10000, Number(srv.defaultPriceBam) || 0)),
      category: clamp(srv.category, 60, 'Šišanje'),
      active: Boolean(srv.active),
      description: srv.description ? clamp(srv.description, 400) : undefined,
      recommendedIntervalDays:
        typeof srv.recommendedIntervalDays === 'number'
          ? Math.max(0, Math.min(365, srv.recommendedIntervalDays))
          : undefined,
    };
    const payload: Record<string, unknown> = {
      id: created.id,
      salonId: SALON_ID,
      name: created.name,
      defaultDurationMinutes: created.defaultDurationMinutes,
      defaultPriceBam: created.defaultPriceBam,
      category: created.category,
      active: created.active,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (created.description) payload.description = created.description;
    if (typeof created.recommendedIntervalDays === 'number') {
      payload.recommendedIntervalDays = created.recommendedIntervalDays;
    }

    await runFirestoreWrite(
      setDoc(doc(db, 'services', id), payload),
      OperationType.CREATE,
      `services/${id}`
    );
    return created;
  };

  const updateService = async (id: string, patch: Partial<ServiceItem>) => {
    const existsInDb = services.some((s) => s.id === id);
    if (!existsInDb) {
      const base = INITIAL_SERVICES.find((s) => s.id === id);
      if (base) {
        const merged = { ...base, ...patch };
        const payload: Record<string, unknown> = {
          id,
          salonId: SALON_ID,
          name: clamp(merged.name, 100, 'Usluga'),
          defaultDurationMinutes: Math.max(
            15,
            Math.min(600, Number(merged.defaultDurationMinutes) || 30)
          ),
          defaultPriceBam: Math.max(0, Math.min(10000, Number(merged.defaultPriceBam) || 0)),
          category: clamp(merged.category, 60, 'Šišanje'),
          active: Boolean(merged.active),
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        };
        if (merged.description) payload.description = clamp(merged.description, 400);
        if (typeof merged.recommendedIntervalDays === 'number') {
          payload.recommendedIntervalDays = Math.max(0, Math.min(365, merged.recommendedIntervalDays));
        }
        await runFirestoreWrite(
          setDoc(doc(db, 'services', id), payload),
          OperationType.CREATE,
          `services/${id}`
        );
        return;
      }
    }

    const safePatch: Record<string, unknown> = { updatedAt: serverTimestamp() };
    if (patch.name !== undefined) safePatch.name = clamp(patch.name, 100, 'Usluga');
    if (patch.defaultDurationMinutes !== undefined)
      safePatch.defaultDurationMinutes = Math.max(15, Math.min(600, Number(patch.defaultDurationMinutes)));
    if (patch.defaultPriceBam !== undefined)
      safePatch.defaultPriceBam = Math.max(0, Math.min(10000, Number(patch.defaultPriceBam)));
    if (patch.category !== undefined) safePatch.category = clamp(patch.category, 60, 'Šišanje');
    if (patch.description !== undefined) safePatch.description = clamp(patch.description, 400);
    if (patch.recommendedIntervalDays !== undefined) {
      safePatch.recommendedIntervalDays = Math.max(
        0,
        Math.min(365, Number(patch.recommendedIntervalDays) || 0)
      );
    }
    if (patch.active !== undefined) safePatch.active = Boolean(patch.active);

    await runFirestoreWrite(
      updateDoc(doc(db, 'services', id), safePatch),
      OperationType.UPDATE,
      `services/${id}`
    );
  };

  const deleteService = async (id: string) => {
    if (!services.some((s) => s.id === id)) return;
    await runFirestoreWrite(
      deleteDoc(doc(db, 'services', id)),
      OperationType.DELETE,
      `services/${id}`
    );
  };

  const addEmployee = async (emp: Omit<Employee, 'id'>) => {
    const id = makeId('emp');
    await runFirestoreWrite(
      setDoc(doc(db, 'employees', id), {
        id,
        salonId: SALON_ID,
        name: clamp(emp.name, 80, 'Frizerka'),
        role: emp.role,
        title: clamp(emp.title, 100),
        phone: clamp(emp.phone, 40),
        avatar: clamp(emp.avatar, 300),
        active: Boolean(emp.active),
        schedule: emp.schedule,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      }),
      OperationType.CREATE,
      `employees/${id}`
    );
  };

  const updateEmployee = async (id: string, patch: Partial<Employee>) => {
    const safePatch: Record<string, unknown> = { updatedAt: serverTimestamp() };
    if (patch.name !== undefined) safePatch.name = clamp(patch.name, 80, 'Frizerka');
    if (patch.role !== undefined) safePatch.role = patch.role;
    if (patch.title !== undefined) safePatch.title = clamp(patch.title, 100);
    if (patch.phone !== undefined) safePatch.phone = clamp(patch.phone, 40);
    if (patch.avatar !== undefined) safePatch.avatar = clamp(patch.avatar, 300);
    if (patch.active !== undefined) safePatch.active = Boolean(patch.active);
    if (patch.schedule !== undefined) safePatch.schedule = patch.schedule;

    await runFirestoreWrite(
      updateDoc(doc(db, 'employees', id), safePatch),
      OperationType.UPDATE,
      `employees/${id}`
    );
  };

  const addMaterial = async (mat: Omit<MaterialItem, 'id'>) => {
    const id = makeId('mat');
    const payload: Record<string, unknown> = {
      id,
      salonId: SALON_ID,
      name: clamp(mat.name, 100, 'Artikal'),
      brand: clamp(mat.brand, 80),
      category: clamp(mat.category, 60, 'Materijal'),
      quantity: Math.max(0, Math.min(1000000, Number(mat.quantity) || 0)),
      unit: clamp(mat.unit, 20, 'kom'),
      minThreshold: Math.max(0, Math.min(100000, Number(mat.minThreshold) || 0)),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (typeof mat.purchasePriceBam === 'number') {
      payload.purchasePriceBam = Math.max(0, Math.min(100000, mat.purchasePriceBam));
    }
    if (mat.lastPurchaseDate) payload.lastPurchaseDate = clamp(mat.lastPurchaseDate, 10);
    if (mat.notes) payload.notes = clamp(mat.notes, 400);

    await runFirestoreWrite(
      setDoc(doc(db, 'materials', id), payload),
      OperationType.CREATE,
      `materials/${id}`
    );
  };

  const updateMaterial = async (id: string, patch: Partial<MaterialItem>) => {
    const safePatch: Record<string, unknown> = { updatedAt: serverTimestamp() };
    if (patch.name !== undefined) safePatch.name = clamp(patch.name, 100, 'Artikal');
    if (patch.brand !== undefined) safePatch.brand = clamp(patch.brand, 80);
    if (patch.category !== undefined) safePatch.category = clamp(patch.category, 60);
    if (patch.quantity !== undefined)
      safePatch.quantity = Math.max(0, Math.min(1000000, Number(patch.quantity)));
    if (patch.unit !== undefined) safePatch.unit = clamp(patch.unit, 20, 'kom');
    if (patch.minThreshold !== undefined)
      safePatch.minThreshold = Math.max(0, Math.min(100000, Number(patch.minThreshold)));
    if (patch.purchasePriceBam !== undefined)
      safePatch.purchasePriceBam = Math.max(0, Math.min(100000, Number(patch.purchasePriceBam)));
    if (patch.lastPurchaseDate !== undefined)
      safePatch.lastPurchaseDate = clamp(patch.lastPurchaseDate, 10);
    if (patch.notes !== undefined) safePatch.notes = clamp(patch.notes, 400);

    await runFirestoreWrite(
      updateDoc(doc(db, 'materials', id), safePatch),
      OperationType.UPDATE,
      `materials/${id}`
    );
  };

  const deleteMaterial = async (id: string) => {
    await runFirestoreWrite(
      deleteDoc(doc(db, 'materials', id)),
      OperationType.DELETE,
      `materials/${id}`
    );
  };

  const updateSettings = async (patch: Partial<SalonSettings>) => {
    const merged: SalonSettings = {
      ...settings,
      ...patch,
    };
    const baseFields: Record<string, unknown> = {
      salonId: SALON_ID,
      salonName: clamp(merged.salonName, 100, "D'Hair Studio"),
      city: clamp(merged.city, 80, 'Banja Luka'),
      address: clamp(merged.address, 160),
      workingHours: merged.workingHours,
      slotIntervalMinutes: merged.slotIntervalMinutes,
      notificationsEnabled: Boolean(merged.notificationsEnabled),
      reminderMinutesBefore: Number(merged.reminderMinutesBefore || 60),
      loyaltySettings: merged.loyaltySettings || DEFAULT_LOYALTY_SETTINGS,
      updatedAt: serverTimestamp(),
    };
    const settingsRef = doc(db, 'settings', SALON_ID);
    const op = hasSettingsDoc
      ? updateDoc(settingsRef, baseFields)
      : setDoc(settingsRef, { ...baseFields, createdAt: serverTimestamp() });
    await runFirestoreWrite(op, OperationType.WRITE, `settings/${SALON_ID}`);
  };

  // Guarded explicit starter seed
  const seedStarterSalon = async () => {
    const settingsRef = doc(db, 'settings', SALON_ID);
    const [settingsSnap, ...docSnaps] = await Promise.all([
      getDoc(settingsRef),
      ...INITIAL_EMPLOYEES.map((emp) => getDoc(doc(db, 'employees', emp.id))),
      ...INITIAL_SERVICES.map((srv) => getDoc(doc(db, 'services', srv.id))),
    ]);

    const batch = writeBatch(db);
    if (settingsSnap.exists()) {
      batch.update(settingsRef, {
        salonId: SALON_ID,
        ...INITIAL_SETTINGS,
        updatedAt: serverTimestamp(),
      });
    } else {
      batch.set(settingsRef, {
        salonId: SALON_ID,
        ...INITIAL_SETTINGS,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }

    INITIAL_EMPLOYEES.forEach((emp, i) => {
      const ref = doc(db, 'employees', emp.id);
      if (docSnaps[i].exists()) {
        batch.update(ref, {
          ...emp,
          salonId: SALON_ID,
          updatedAt: serverTimestamp(),
        });
      } else {
        batch.set(ref, {
          ...emp,
          salonId: SALON_ID,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
      }
    });

    const empOffset = INITIAL_EMPLOYEES.length;
    INITIAL_SERVICES.forEach((srv, i) => {
      const ref = doc(db, 'services', srv.id);
      if (docSnaps[empOffset + i].exists()) {
        batch.update(ref, {
          ...srv,
          salonId: SALON_ID,
          updatedAt: serverTimestamp(),
        });
      } else {
        batch.set(ref, {
          ...srv,
          salonId: SALON_ID,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
      }
    });

    await runFirestoreWrite(batch.commit(), OperationType.WRITE, 'seedStarterSalon');
    try {
      localStorage.setItem(MODERN_CATALOG_SYNC_KEY, '1');
    } catch {
      // Ignore storage errors
    }
  };

  // Optional demo customers, materials, and appointments
  const seedSampleRecords = async () => {
    const batch = writeBatch(db);
    for (const c of INITIAL_CUSTOMERS) {
      const ref = doc(db, 'customers', c.id);
      const exists = customers.some((item) => item.id === c.id);
      if (exists) {
        batch.update(ref, {
          ...c,
          salonId: SALON_ID,
          updatedAt: serverTimestamp(),
        });
      } else {
        batch.set(ref, {
          ...c,
          salonId: SALON_ID,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
      }
    }
    for (const m of INITIAL_MATERIALS) {
      const ref = doc(db, 'materials', m.id);
      const exists = materials.some((item) => item.id === m.id);
      if (exists) {
        batch.update(ref, {
          ...m,
          salonId: SALON_ID,
          updatedAt: serverTimestamp(),
        });
      } else {
        batch.set(ref, {
          ...m,
          salonId: SALON_ID,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
      }
    }
    for (const a of buildInitialAppointments().slice(0, 8)) {
      const { createdAt: _c, updatedAt: _u, ...rest } = a;
      const ref = doc(db, 'appointments', a.id);
      const exists = appointments.some((item) => item.id === a.id);
      if (exists) {
        batch.update(ref, {
          ...rest,
          salonId: SALON_ID,
          updatedAt: serverTimestamp(),
        });
      } else {
        batch.set(ref, {
          ...rest,
          salonId: SALON_ID,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
      }
    }
    await runFirestoreWrite(batch.commit(), OperationType.WRITE, 'seedSampleRecords');
  };

  const exportBackupJson = () => {
    return JSON.stringify(
      {
        exportedAt: new Date().toISOString(),
        salon: settings.salonName,
        appointments,
        customers,
        services: effectiveServices,
        employees: effectiveEmployees,
        materials,
        settings,
      },
      null,
      2
    );
  };

  const csvEscape = (v: string | number) => {
    const s = String(v ?? '').replace(/"/g, '""');
    return `"${s}"`;
  };

  const exportAppointmentsCsv = () => {
    const headers = [
      'ID',
      'Datum',
      'Vrijeme',
      'Trajanje (min)',
      'Klijentica',
      'Telefon',
      'Usluga',
      'Frizerka',
      'Cijena (KM)',
      'Popust (KM)',
      'Konačno (KM)',
      'Plaćeno (KM)',
      'Status usluge',
      'Status naplate',
      'Napomena',
    ];
    const rows = appointments.map((a) => [
      a.id,
      a.date,
      a.startTime,
      a.durationMinutes,
      a.customerName,
      a.customerPhone,
      a.serviceName,
      a.employeeName,
      a.priceBam,
      a.discountBam || 0,
      getAppointmentFinalAmount(a),
      getAppointmentPaidAmount(a),
      a.status,
      getAppointmentPaymentStatus(a),
      a.note,
    ]);
    return [headers, ...rows].map((r) => r.map(csvEscape).join(',')).join('\n');
  };

  const exportCustomersCsv = () => {
    const headers = [
      'ID',
      'Ime',
      'Prezime',
      'Telefon',
      'Prva posjeta',
      'Bodovi lojalnosti',
      'Posebne želje',
      'Napomena',
    ];
    const rows = customers.map((c) => [
      c.id,
      c.firstName,
      c.lastName,
      c.phone,
      c.firstVisitDate,
      c.loyaltyPoints || 0,
      c.preferences || '',
      c.notes,
    ]);
    return [headers, ...rows].map((r) => r.map(csvEscape).join(',')).join('\n');
  };

  const exportTreatmentsCsv = () => {
    const headers = [
      'Termin ID',
      'Datum',
      'Klijentica',
      'Usluga',
      'Vrsta tretmana',
      'Proizvođač',
      'Linija',
      'Šifra nijanse',
      'Formula',
      'Količina farbe (g)',
      'Oksidant',
      'Količina oksidanta',
      'Omjer',
      'Vrijeme djelovanja',
      'Ostali proizvodi',
      'Napomena',
    ];
    const rows: Array<Array<string | number>> = [];
    for (const a of appointments) {
      const formulas =
        a.treatmentFormulas && a.treatmentFormulas.length > 0
          ? a.treatmentFormulas
          : a.treatmentDetails
          ? [a.treatmentDetails]
          : [];
      for (const td of formulas) {
        rows.push([
          a.id,
          a.date,
          a.customerName,
          a.serviceName,
          td.treatmentType || '',
          td.dyeBrand || '',
          td.productLine || '',
          td.colorCode || '',
          td.colorFormula || '',
          td.dyeAmountGrams || '',
          td.developerStrength || '',
          td.developerAmountGrams || '',
          td.mixingRatio || '',
          td.processingTimeMinutes || '',
          td.otherProducts || '',
          td.additionalNotes || '',
        ]);
      }
    }
    return [headers, ...rows].map((r) => r.map(csvEscape).join(',')).join('\n');
  };

  const exportServicesCsv = () => {
    const headers = ['ID', 'Naziv', 'Kategorija', 'Trajanje (min)', 'Cijena (KM)', 'Interval (dani)', 'Aktivna', 'Opis'];
    const rows = effectiveServices.map((s) => [
      s.id,
      s.name,
      s.category,
      s.defaultDurationMinutes,
      s.defaultPriceBam,
      s.recommendedIntervalDays ?? '',
      s.active ? 'Da' : 'Ne',
      s.description || '',
    ]);
    return [headers, ...rows].map((r) => r.map(csvEscape).join(',')).join('\n');
  };

  const exportEmployeesCsv = () => {
    const headers = ['ID', 'Ime', 'Uloga', 'Pozicija', 'Telefon', 'Aktivna'];
    const rows = effectiveEmployees.map((e) => [
      e.id,
      e.name,
      e.role === 'owner' ? 'Vlasnica' : 'Zaposlena',
      e.title,
      e.phone,
      e.active ? 'Da' : 'Ne',
    ]);
    return [headers, ...rows].map((r) => r.map(csvEscape).join(',')).join('\n');
  };

  const exportFinancesCsv = () => {
    const headers = [
      'Termin ID',
      'Datum',
      'Klijentica',
      'Usluga',
      'Frizerka',
      'Osnovna cijena (KM)',
      'Popust (KM)',
      'Konačni račun (KM)',
      'Plaćeno (KM)',
      'Način plaćanja',
    ];
    const rows = appointments
      .filter((a) => a.status !== 'otkazano' && a.status !== 'nije_dosao')
      .map((a) => {
        const finalAmt = getAppointmentFinalAmount(a);
        const paidAmt = getAppointmentPaidAmount(a);
        return [
          a.id,
          a.date,
          a.customerName,
          a.serviceName,
          a.employeeName,
          a.priceBam,
          a.discountBam || 0,
          finalAmt,
          paidAmt,
          a.paymentMethod || 'gotovina',
        ];
      });
    return [headers, ...rows].map((r) => r.map(csvEscape).join(',')).join('\n');
  };

  const exportMaterialsCsv = () => {
    const headers = ['ID', 'Naziv', 'Brend', 'Kategorija', 'Količina', 'Jedinica', 'Minimum', 'Nabavna cijena (KM)', 'Datum nabavke', 'Napomena'];
    const rows = materials.map((m) => [
      m.id,
      m.name,
      m.brand,
      m.category,
      m.quantity,
      m.unit,
      m.minThreshold,
      m.purchasePriceBam ?? '',
      m.lastPurchaseDate || '',
      m.notes || '',
    ]);
    return [headers, ...rows].map((r) => r.map(csvEscape).join(',')).join('\n');
  };

  const previewBackupJson = (jsonText: string): BackupImportPreview => {
    try {
      const parsed = JSON.parse(jsonText);
      if (!Array.isArray(parsed.appointments) || !Array.isArray(parsed.customers)) {
        return {
          ok: false,
          error: 'Neispravan format rezervne kopije.',
          newCustomersCount: 0,
          existingCustomersCount: 0,
          newAppointmentsCount: 0,
          existingAppointmentsCount: 0,
        };
      }
      const existingCustIds = new Set(customers.map((c) => c.id));
      const existingCustPhones = new Set(
        customers.map((c) => normalizePhoneDigits(c.phone)).filter(Boolean)
      );
      const existingAptIds = new Set(appointments.map((a) => a.id));

      let newCustomersCount = 0;
      let existingCustomersCount = 0;
      for (const c of parsed.customers.slice(0, 200)) {
        const isDup =
          existingCustIds.has(c.id) ||
          (c.phone && existingCustPhones.has(normalizePhoneDigits(c.phone)));
        if (isDup) existingCustomersCount += 1;
        else newCustomersCount += 1;
      }

      let newAppointmentsCount = 0;
      let existingAppointmentsCount = 0;
      for (const a of parsed.appointments.slice(0, 200)) {
        if (existingAptIds.has(a.id)) existingAppointmentsCount += 1;
        else newAppointmentsCount += 1;
      }

      return {
        ok: true,
        newCustomersCount,
        existingCustomersCount,
        newAppointmentsCount,
        existingAppointmentsCount,
        parsedData: {
          customers: parsed.customers,
          appointments: parsed.appointments,
        },
      };
    } catch {
      return {
        ok: false,
        error: 'Datoteka nije validan JSON.',
        newCustomersCount: 0,
        existingCustomersCount: 0,
        newAppointmentsCount: 0,
        existingAppointmentsCount: 0,
      };
    }
  };

  const importBackupJson = async (jsonText: string): Promise<{ ok: boolean; error?: string }> => {
    try {
      const parsed = JSON.parse(jsonText);
      if (!Array.isArray(parsed.appointments) || !Array.isArray(parsed.customers)) {
        return { ok: false, error: 'Neispravan format rezervne kopije.' };
      }
      const batch = writeBatch(db);
      for (const c of parsed.customers.slice(0, 100)) {
        const id = clamp(c.id || makeId('cust'), 128);
        const ref = doc(db, 'customers', id);
        const exists = customers.some((item) => item.id === id);
        const baseCustomer: Record<string, unknown> = {
          id,
          salonId: SALON_ID,
          firstName: clamp(c.firstName, 60, 'Klijent'),
          lastName: clamp(c.lastName, 60),
          phone: clamp(c.phone, 40, '065 000 000'),
          notes: clamp(c.notes, 1000),
          firstVisitDate: normalizeDateISO(c.firstVisitDate),
          updatedAt: serverTimestamp(),
        };
        if (c.preferences) baseCustomer.preferences = clamp(c.preferences, 600);
        if (c.birthDate) baseCustomer.birthDate = clamp(c.birthDate, 10);
        if (exists) {
          batch.update(ref, baseCustomer);
        } else {
          batch.set(ref, { ...baseCustomer, loyaltyPoints: 0, createdAt: serverTimestamp() });
        }
      }
      for (const a of parsed.appointments.slice(0, 100)) {
        const id = clamp(a.id || makeId('apt'), 128);
        const ref = doc(db, 'appointments', id);
        const exists = appointments.some((item) => item.id === id);
        const td = sanitizeTreatmentDetails(a.treatmentDetails);
        const docData: Record<string, unknown> = {
          id,
          salonId: SALON_ID,
          customerId: clamp(a.customerId || 'cust-1', 128),
          customerName: clamp(a.customerName, 120, 'Klijent'),
          customerPhone: clamp(a.customerPhone, 40, '065 000 000'),
          date: normalizeDateISO(a.date),
          startTime: normalizeTimeHHMM(a.startTime),
          durationMinutes: Math.max(15, Number(a.durationMinutes || 30)),
          serviceId: clamp(a.serviceId || 'srv-sisanje', 128),
          serviceName: clamp(a.serviceName || 'Šišanje', 240),
          priceBam: Math.max(0, Number(a.priceBam || 0)),
          employeeId: clamp(a.employeeId || 'emp-dragana', 128),
          employeeName: clamp(a.employeeName || 'Dragana', 80),
          status: a.status || 'potvrdjeno',
          note: clamp(a.note, 1000),
          updatedAt: serverTimestamp(),
        };
        if (td) docData.treatmentDetails = td;
        if (exists) {
          batch.update(ref, docData);
        } else {
          batch.set(ref, { ...docData, createdAt: serverTimestamp() });
        }
      }
      await runFirestoreWrite(batch.commit(), OperationType.WRITE, 'importBackupJson');
      return { ok: true };
    } catch {
      return { ok: false, error: 'Datoteka nije validan JSON ili nije uspjelo čuvanje.' };
    }
  };

  const resetDemoData = () => {
    void seedStarterSalon();
    void seedSampleRecords();
  };

  return (
    <SalonContext.Provider
      value={{
        authReady,
        firebaseUser,
        isEmailVerified,
        userProfileReady,
        profileLinkStatus,
        profileLinkError,
        verificationStatusMessage,
        signInWithUsername,
        sendVerificationEmail,
        refreshEmailVerification,
        recheckUserProfile,
        signOutSalon,
        syncError,
        clearSyncError: () => setSyncError(null),
        dataLoading,
        appointments,
        customers,
        services: effectiveServices,
        employees: effectiveEmployees,
        materials,
        settings,
        currentUser,
        isOnline,
        pendingReminderAppointment,
        pendingReminderIsAuto,
        openReminderModalFor: (apt) => {
          setPendingReminderIsAuto(false);
          setPendingReminderAppointment(apt);
        },
        dismissPendingReminder: () => {
          setPendingReminderAppointment(null);
          setPendingReminderIsAuto(false);
        },
        setCurrentUserId,
        findCustomerByPhone,
        addAppointment,
        updateAppointment,
        updateAppointmentStatus,
        startTreatment,
        completeTreatmentAndCheckout,
        recordFollowUpPayment,
        logAppointmentReminder,
        verifyActionPassword,
        deleteAppointment,
        deleteAppointmentsBatch,
        deleteCustomer,
        deleteCustomersBatch,
        addCustomer,
        updateCustomer,
        adjustCustomerLoyaltyPoints,
        redeemCustomerLoyaltyReward,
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
        resetDemoData,
      }}
    >
      {children}
    </SalonContext.Provider>
  );
};

export function useSalon() {
  const ctx = useContext(SalonContext);
  if (!ctx) throw new Error('useSalon must be used inside SalonProvider');
  return ctx;
}
