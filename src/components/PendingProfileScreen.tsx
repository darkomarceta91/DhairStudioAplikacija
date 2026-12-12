import React, { useState } from 'react';

interface PendingProfileScreenProps {
  uid: string;
  email: string | null;
  salonId: string;
  status: 'missing_profile' | 'inactive' | 'wrong_salon' | 'error' | 'idle';
  errorMessage: string | null;
  onRecheck: () => Promise<{ ok: boolean; message: string }>;
  onSignOut: () => Promise<void>;
}

export const PendingProfileScreen: React.FC<PendingProfileScreenProps> = ({
  uid,
  email,
  salonId,
  status,
  errorMessage,
  onRecheck,
  onSignOut,
}) => {
  const [checking, setChecking] = useState(false);
  const [feedback, setFeedback] = useState<string | null>(errorMessage);

  const handleRecheck = async () => {
    setChecking(true);
    setFeedback(null);
    try {
      const res = await onRecheck();
      if (!res.ok) {
        setFeedback(res.message);
      }
    } finally {
      setChecking(false);
    }
  };

  const displayError = feedback || errorMessage;

  return (
    <div className="min-h-screen bg-[#FAF8F4] text-[#141210] flex items-center justify-center p-4 sm:p-6">
      <div className="w-full max-w-lg rounded-3xl bg-white border border-[#C59B43]/30 shadow-[0_12px_36px_rgba(20,18,16,0.06)] p-6 sm:p-8 space-y-5">
        <div className="flex flex-col items-center text-center space-y-3">
          <img
            src="/src/assets/images/dhair_refined_logo_1796822240493.jpg"
            alt="D'Hair Studio"
            referrerPolicy="no-referrer"
            className="w-20 h-16 rounded-2xl object-contain bg-[#FAF8F4] border border-[#C59B43]/40 p-1"
          />
          <div>
            <h1 className="font-display text-2xl font-semibold text-[#141210]">
              Povezivanje profila salona
            </h1>
            <p className="text-xs text-[#7A5A1B] font-medium mt-1">
              D&apos;Hair Studio · Administratorska autorizacija
            </p>
          </div>
        </div>

        {displayError && (
          <div className="rounded-2xl bg-[#F5F2ED] border border-[#141210]/20 px-4 py-3 text-xs font-semibold text-[#141210]">
            {displayError}
          </div>
        )}

        <div className="rounded-2xl bg-[#FAF8F4] border border-[#141210]/10 p-4 text-xs text-[#4D463F] space-y-2">
          <p className="font-semibold text-[#141210]">
            E-mail adresa je verifikovana, ali klijent ne dodjeljuje sam sebi ulogu vlasnika.
          </p>
          {status === 'missing_profile' ? (
            <>
              <p>
                Administrator treba u Firebase Firestore konzoli kreirati dokument korisničkog
                profila na putanji:
              </p>
              <p className="font-mono text-[11px] bg-white border border-[#141210]/10 rounded-xl px-3 py-2 text-[#141210] break-all">
                users/{uid}
              </p>
              <div className="text-[11px] text-[#6F675E] space-y-0.5 pt-1">
                <p>Obavezna polja dokumenta:</p>
                <p className="font-mono text-[#141210]">uid: {uid}</p>
                <p className="font-mono text-[#141210]">email: {email || 'draganamarceta1996@gmail.com'}</p>
                <p className="font-mono text-[#141210]">name: Dragana</p>
                <p className="font-mono text-[#141210]">role: owner</p>
                <p className="font-mono text-[#141210]">salonId: {salonId}</p>
                <p className="font-mono text-[#141210]">active: true</p>
              </div>
            </>
          ) : (
            <p>
              Provjerite u Firebase Firestore konzoli da dokument{' '}
              <span className="font-mono text-[#141210]">users/{uid}</span> ima{' '}
              <span className="font-mono text-[#141210]">salonId: {salonId}</span>,{' '}
              <span className="font-mono text-[#141210]">active: true</span> i{' '}
              <span className="font-mono text-[#141210]">role: owner</span>.
            </p>
          )}
        </div>

        <div className="space-y-2.5">
          <button
            type="button"
            disabled={checking}
            onClick={() => void handleRecheck()}
            className="w-full min-h-[48px] px-4 rounded-2xl bg-[#141210] border border-[#C59B43]/50 text-[#FAF8F4] text-sm font-semibold hover:bg-[#29241F] disabled:opacity-60 transition-colors cursor-pointer"
          >
            {checking ? 'Provjera pristupa...' : 'Provjeri pristup ponovo'}
          </button>

          <button
            type="button"
            disabled={checking}
            onClick={() => void onSignOut()}
            className="w-full min-h-[42px] px-4 rounded-2xl text-xs font-medium text-[#6F675E] hover:text-[#141210] cursor-pointer"
          >
            Odjavi se
          </button>
        </div>
      </div>
    </div>
  );
};
