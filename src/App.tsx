import React, { useState } from 'react';
import {
  BarChart3,
  CalendarDays,
  LayoutGrid,
  Package,
  Plus,
  Scissors,
  Sparkles,
  UserCheck,
  Users,
  WifiOff,
} from 'lucide-react';
import { SalonProvider, useSalon } from './context/SalonContext';
import { TodayScreen } from './components/TodayScreen';
import { CalendarScreen } from './components/CalendarScreen';
import { CustomersScreen } from './components/CustomersScreen';
import { MoreScreen } from './components/MoreScreen';
import {
  AddAppointmentModal,
  AppointmentModalPrefill,
} from './components/AddAppointmentModal';
import { AppointmentDetailSheet } from './components/AppointmentDetailSheet';
import { CompleteCheckoutModal } from './components/CompleteCheckoutModal';
import { ReminderSendModal } from './components/ReminderSendModal';
import { LoginScreen } from './components/LoginScreen';
import { EmailVerificationScreen } from './components/EmailVerificationScreen';
import { PendingProfileScreen } from './components/PendingProfileScreen';
import { ErrorBoundary } from './components/ErrorBoundary';
import { Appointment, Customer, MainTab, MoreSection } from './types/salon';
import { addDaysISO, getTodayISO } from './utils/formatters';

function SalonAppShell() {
  const {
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
    isOnline,
    appointments,
    syncError,
    clearSyncError,
    pendingReminderAppointment,
    pendingReminderIsAuto,
    dismissPendingReminder,
  } = useSalon();

  const [activeTab, setActiveTab] = useState<MainTab>('danas');
  const [moreSection, setMoreSection] = useState<MoreSection>('menu');
  const [selectedCustomerId, setSelectedCustomerId] = useState<string | null>(null);

  const [addModalOpen, setAddModalOpen] = useState(false);
  const [editingAppointment, setEditingAppointment] = useState<Appointment | null>(null);
  const [modalPrefill, setModalPrefill] = useState<AppointmentModalPrefill>({});

  const [selectedAppointmentId, setSelectedAppointmentId] = useState<string | null>(null);
  const selectedAppointment =
    appointments.find((a) => a.id === selectedAppointmentId) || null;

  const [checkoutAppointmentId, setCheckoutAppointmentId] = useState<string | null>(null);
  const checkoutAppointment =
    appointments.find((a) => a.id === checkoutAppointmentId) || null;

  const [toast, setToast] = useState<string | null>(null);

  if (!authReady) {
    return (
      <div className="min-h-screen bg-[#FAF8F4] flex items-center justify-center p-6">
        <p className="font-display text-2xl text-[#141210]">Učitavanje salona...</p>
      </div>
    );
  }

  if (!firebaseUser || firebaseUser.isAnonymous) {
    return <LoginScreen onSignIn={signInWithUsername} />;
  }

  if (!isEmailVerified) {
    return (
      <EmailVerificationScreen
        email={firebaseUser.email}
        statusMessage={verificationStatusMessage}
        onResend={sendVerificationEmail}
        onCheckVerification={refreshEmailVerification}
        onSignOut={signOutSalon}
      />
    );
  }

  if (!userProfileReady) {
    return (
      <PendingProfileScreen
        uid={firebaseUser.uid}
        email={firebaseUser.email}
        salonId="dhair-banjaluka"
        status={profileLinkStatus === 'ready' ? 'error' : profileLinkStatus}
        errorMessage={profileLinkError}
        onRecheck={recheckUserProfile}
        onSignOut={signOutSalon}
      />
    );
  }

  const showToast = (msg: string) => {
    setToast(msg);
    window.setTimeout(() => {
      setToast((cur) => (cur === msg ? null : cur));
    }, 3400);
  };

  const openNewAppointment = (prefill?: AppointmentModalPrefill) => {
    setEditingAppointment(null);
    setModalPrefill(prefill || { date: getTodayISO() });
    setAddModalOpen(true);
  };

  const openEditAppointment = (apt: Appointment) => {
    setEditingAppointment(apt);
    setModalPrefill({});
    setAddModalOpen(true);
  };

  const openCopyAppointment = (apt: Appointment) => {
    setEditingAppointment(null);
    setModalPrefill({
      date: getTodayISO(),
      startTime: apt.startTime,
      employeeId: apt.employeeId,
      customerId: apt.customerId,
      customerName: apt.customerName,
      customerPhone: apt.customerPhone,
      services: apt.services,
      note: apt.note,
      treatmentFormulas: apt.treatmentFormulas,
    });
    setAddModalOpen(true);
  };

  const openRepeatAppointment = (apt: Appointment, daysAhead: number) => {
    setEditingAppointment(null);
    setModalPrefill({
      date: addDaysISO(apt.date, daysAhead),
      startTime: apt.startTime,
      employeeId: apt.employeeId,
      customerId: apt.customerId,
      customerName: apt.customerName,
      customerPhone: apt.customerPhone,
      services: apt.services,
      note: apt.note,
      treatmentFormulas: apt.treatmentFormulas,
    });
    setAddModalOpen(true);
  };

  const openNewAppointmentForCustomer = (c: Customer, suggestedDate?: string) => {
    setEditingAppointment(null);
    setModalPrefill({
      date: suggestedDate || getTodayISO(),
      customerId: c.id,
      customerName: `${c.firstName} ${c.lastName}`.trim(),
      customerPhone: c.phone,
    });
    setAddModalOpen(true);
  };

  // All 8 Main Sections for Desktop Navigation (Section 17)
  const desktopNavItems: Array<{ id: MainTab; label: string; icon: React.ReactNode }> = [
    { id: 'danas', label: 'Danas', icon: <Sparkles className="w-5 h-5" /> },
    { id: 'kalendar', label: 'Kalendar', icon: <CalendarDays className="w-5 h-5" /> },
    { id: 'klijenti', label: 'Klijenti', icon: <Users className="w-5 h-5" /> },
    { id: 'usluge', label: 'Usluge', icon: <Scissors className="w-5 h-5" /> },
    { id: 'zaposlene', label: 'Zaposleni', icon: <UserCheck className="w-5 h-5" /> },
    { id: 'zalihe', label: 'Zalihe', icon: <Package className="w-5 h-5" /> },
    { id: 'statistika', label: 'Statistika', icon: <BarChart3 className="w-5 h-5" /> },
    { id: 'vise', label: 'Više', icon: <LayoutGrid className="w-5 h-5" /> },
  ];

  // Clean 5-item Mobile Bottom Navigation (Više gives direct access to Usluge, Zaposleni, Zalihe, Finansije, Lojalnost, Postavke)
  const mobileNavItems: Array<{ id: MainTab; label: string; icon: React.ReactNode }> = [
    { id: 'danas', label: 'Danas', icon: <Sparkles className="w-5 h-5" /> },
    { id: 'kalendar', label: 'Kalendar', icon: <CalendarDays className="w-5 h-5" /> },
    { id: 'klijenti', label: 'Klijenti', icon: <Users className="w-5 h-5" /> },
    { id: 'statistika', label: 'Statistika', icon: <BarChart3 className="w-5 h-5" /> },
    { id: 'vise', label: 'Više', icon: <LayoutGrid className="w-5 h-5" /> },
  ];

  const handleTabChange = (tab: MainTab) => {
    setActiveTab(tab);
    if (tab === 'vise') {
      setMoreSection('menu');
    }
    if (tab !== 'klijenti') {
      setSelectedCustomerId(null);
    }
  };

  return (
    <div className="min-h-screen bg-[#FAF8F4] text-[#141210] flex flex-col lg:flex-row">
      {/* Desktop Sidebar Rail */}
      <aside className="hidden lg:flex lg:flex-col lg:w-64 lg:shrink-0 bg-white border-r border-[#C59B43]/25 p-5 justify-between sticky top-0 h-screen overflow-y-auto">
        <div className="space-y-5">
          <div className="flex items-center gap-3 px-1">
            <img
              src="/src/assets/images/dhair_refined_logo_1796822240493.jpg"
              alt="D'Hair Studio"
              referrerPolicy="no-referrer"
              className="w-14 h-11 rounded-xl object-contain bg-[#FAF8F4] border border-[#C59B43]/35 p-0.5"
            />
            <div className="min-w-0">
              <p className="font-display text-xl font-semibold text-[#141210] leading-tight truncate">
                D&apos;Hair Studio
              </p>
              <p className="text-xs text-[#6F675E] truncate">Salon Manager · Banja Luka</p>
            </div>
          </div>

          <button
            type="button"
            onClick={() => openNewAppointment({ date: getTodayISO() })}
            className="w-full min-h-[48px] px-4 rounded-2xl bg-[#141210] text-[#FAF8F4] border border-[#C59B43]/50 text-sm font-semibold hover:bg-[#29241F] transition-colors flex items-center justify-center gap-2 shadow-sm cursor-pointer"
          >
            <Plus className="w-5 h-5 text-[#E4C67D]" />
            <span>Novi termin</span>
          </button>

          <nav className="space-y-1">
            {desktopNavItems.map((item) => {
              const active = activeTab === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => handleTabChange(item.id)}
                  className={`w-full min-h-[44px] px-3.5 rounded-xl flex items-center gap-3 text-sm font-medium transition-colors cursor-pointer ${
                    active
                      ? 'bg-[#141210] text-[#E4C67D] font-semibold shadow-xs'
                      : 'text-[#4D463F] hover:bg-[#F7F1E4] hover:text-[#141210]'
                  }`}
                >
                  {item.icon}
                  <span>{item.label}</span>
                </button>
              );
            })}
          </nav>
        </div>

        <div className="pt-4 border-t border-[#C59B43]/20 text-xs text-[#6F675E] px-1">
          <p>Interni sistem salona</p>
          <p className="mt-0.5">24h · BAM (KM) · Offline spremno</p>
        </div>
      </aside>

      {/* Main Content Area */}
      <main className="flex-1 min-w-0">

        {!isOnline && (
          <div className="bg-[#F7F1E4] border-b border-[#DEC68E] px-4 py-2 text-xs font-medium text-[#7A5A1B] flex items-center justify-center gap-2">
            <WifiOff className="w-4 h-4" />
            <span>Offline način rada — svi unosi se čuvaju lokalno na uređaju.</span>
          </div>
        )}

        {syncError && (
          <div className="bg-[#141210] border-b border-[#C59B43]/40 px-4 py-2.5 text-xs font-medium text-[#E4C67D] flex items-center justify-between gap-3">
            <span className="break-words">{syncError}</span>
            <button
              type="button"
              onClick={clearSyncError}
              className="px-2.5 py-1 rounded-lg bg-white text-[#141210] font-semibold shrink-0 cursor-pointer"
            >
              Zatvori
            </button>
          </div>
        )}

        <div className="max-w-6xl mx-auto px-4 sm:px-6 lg:px-8 pt-5">
          {activeTab === 'danas' && (
            <TodayScreen
              onNewAppointment={openNewAppointment}
              onSelectAppointment={(apt) => setSelectedAppointmentId(apt.id)}
              onEditAppointment={openEditAppointment}
              onOpenCustomer={(custId) => {
                setSelectedCustomerId(custId);
                setActiveTab('klijenti');
              }}
              onCompleteAndCheckout={(apt) => setCheckoutAppointmentId(apt.id)}
              onNotify={showToast}
            />
          )}

          {activeTab === 'kalendar' && (
            <CalendarScreen
              onNewAppointment={openNewAppointment}
              onSelectAppointment={(apt) => setSelectedAppointmentId(apt.id)}
              onOpenScheduleSettings={() => {
                setActiveTab('vise');
                setMoreSection('postavke');
              }}
            />
          )}

          {activeTab === 'klijenti' && (
            <CustomersScreen
              selectedCustomerId={selectedCustomerId}
              onSelectCustomer={setSelectedCustomerId}
              onNewAppointmentForCustomer={openNewAppointmentForCustomer}
              onNotify={showToast}
            />
          )}

          {activeTab === 'usluge' && (
            <MoreScreen
              section="usluge"
              showBackToMenu={false}
              onChangeSection={(s) => {
                setActiveTab('vise');
                setMoreSection(s);
              }}
              onNotify={showToast}
            />
          )}

          {activeTab === 'zaposlene' && (
            <MoreScreen
              section="osoblje"
              showBackToMenu={false}
              onChangeSection={(s) => {
                setActiveTab('vise');
                setMoreSection(s);
              }}
              onNotify={showToast}
            />
          )}

          {activeTab === 'zalihe' && (
            <MoreScreen
              section="materijali"
              showBackToMenu={false}
              onChangeSection={(s) => {
                setActiveTab('vise');
                setMoreSection(s);
              }}
              onNotify={showToast}
            />
          )}

          {activeTab === 'statistika' && (
            <MoreScreen
              section="analitika"
              showBackToMenu={false}
              onChangeSection={(s) => {
                setActiveTab('vise');
                setMoreSection(s);
              }}
              onNotify={showToast}
            />
          )}

          {activeTab === 'vise' && (
            <MoreScreen
              section={moreSection}
              showBackToMenu={true}
              onChangeSection={setMoreSection}
              onNotify={showToast}
            />
          )}
        </div>
      </main>

      {/* Mobile Fixed Bottom Navigation Bar */}
      <nav className="lg:hidden fixed bottom-0 left-0 right-0 z-40 bg-white/95 backdrop-blur-md border-t border-[#C59B43]/25 pb-safe">
        <div className="grid grid-cols-5 h-16 items-center">
          {mobileNavItems.map((item) => {
            const active =
              activeTab === item.id ||
              (item.id === 'vise' &&
                (activeTab === 'usluge' ||
                  activeTab === 'zaposlene' ||
                  activeTab === 'zalihe'));
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => handleTabChange(item.id)}
                className={`h-full flex flex-col items-center justify-center gap-1 transition-colors cursor-pointer relative ${
                  active ? 'text-[#141210]' : 'text-[#6F675E]'
                }`}
              >
                {active && (
                  <span className="absolute top-0 left-1/2 -translate-x-1/2 w-8 h-0.5 rounded-full bg-[#C59B43]" />
                )}
                <span className={active ? 'text-[#B5892F]' : 'text-[#6F675E]'}>
                  {item.icon}
                </span>
                <span
                  className={`text-[11px] leading-none ${
                    active ? 'font-bold text-[#141210]' : 'font-medium'
                  }`}
                >
                  {item.label}
                </span>
              </button>
            );
          })}
        </div>
      </nav>

      {/* Modals & Sheets */}
      <AddAppointmentModal
        isOpen={addModalOpen}
        editingAppointment={editingAppointment}
        prefill={modalPrefill}
        onClose={() => setAddModalOpen(false)}
        onSaved={showToast}
      />

      <AppointmentDetailSheet
        appointment={selectedAppointment}
        onClose={() => setSelectedAppointmentId(null)}
        onEdit={openEditAppointment}
        onCopy={openCopyAppointment}
        onRepeat={openRepeatAppointment}
        onCompleteAndCheckout={(apt) => {
          setSelectedAppointmentId(null);
          setCheckoutAppointmentId(apt.id);
        }}
        onOpenCustomer={(custId) => {
          setSelectedCustomerId(custId);
          setActiveTab('klijenti');
        }}
        onNotify={showToast}
      />

      <CompleteCheckoutModal
        appointment={checkoutAppointment}
        onClose={() => setCheckoutAppointmentId(null)}
        onCompleted={(msg) => showToast(msg)}
        onBookNextVisit={(nextPrefill) => {
          const apt = checkoutAppointment;
          openNewAppointment({
            date: nextPrefill.date,
            employeeId: nextPrefill.employeeId,
            customerId: apt?.customerId,
            customerName: apt?.customerName,
            customerPhone: apt?.customerPhone,
            services: apt?.services,
          });
        }}
      />

      <ReminderSendModal
        isOpen={Boolean(pendingReminderAppointment)}
        appointment={pendingReminderAppointment}
        initialTemplate="podsjetnik"
        isAutoReminder={pendingReminderIsAuto}
        onClose={dismissPendingReminder}
        onNotify={showToast}
      />

      {/* Toast Feedback */}
      {toast && (
        <div className="fixed top-4 left-1/2 -translate-x-1/2 z-50 px-4 py-2.5 rounded-2xl bg-[#141210] border border-[#C59B43]/50 text-[#FAF8F4] text-xs sm:text-sm font-medium shadow-xl">
          {toast}
        </div>
      )}
    </div>
  );
}

export default function App() {
  return (
    <SalonProvider>
      <ErrorBoundary>
        <SalonAppShell />
      </ErrorBoundary>
    </SalonProvider>
  );
}
