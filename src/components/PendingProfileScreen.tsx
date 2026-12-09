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
    <div className="min-h-screen bg-[#FAF7F2] text-[#221F1D] flex items-center justify-center p-4 sm:p-6">
      <div className="w-full max-w-lg rounded-3xl bg-white border border-[#221F1D]/8 shadow-sm p-6 sm:p-8 space-y-5">
        <div className="flex flex-col items-center text-center space-y-3">
          <img
            src="/src/assets/images/dhair_refined_logo_1796822240493.jpg"
            alt="D'Hair Studio"
            referrerPolicy="no-referrer"
            className="w-20 h-16 rounded-2xl object-contain bg-[#FAF7F2] border border-[#B5915B]/25 p-1"
          />
          <div>
            <h1 className="font-display text-2xl font-semibold text-[#221F1D]">
              Povezivanje profila salona
            </h1>
            <p className="text-xs text-[#6E655F] mt-1">
              D&apos;Hair Studio · Administratorska autorizacija
            </p>
          </div>
        </div>

        {displayError && (
          <div className="rounded-2xl bg-[#FBEAEA] border border-[#F2CACA] px-4 py-3 text-xs font-medium text-[#9E2F2F]">
            {displayError}
          </div>
        )}

        <div className="rounded-2xl bg-[#FAF7F2] border border-[#221F1D]/8 p-4 text-xs text-[#57514C] space-y-2">
          <p className="font-semibold text-[#221F1D]">
            E-mail adresa je verifikovana, ali klijent ne dodjeljuje sam sebi ulogu vlasnika.
          </p>
          {status === 'missing_profile' ? (
            <>
              <p>
                Administrator treba u Firebase Firestore konzoli kreirati dokument korisničkog
                profila na putanji:
              </p>
              <p className="font-mono text-[11px] bg-white border border-[#221F1D]/10 rounded-xl px-3 py-2 text-[#221F1D] break-all">
                users/{uid}
              </p>
              <div className="text-[11px] text-[#6E655F] space-y-0.5 pt-1">
                <p>Obavezna polja dokumenta:</p>
                <p className="font-mono text-[#221F1D]">uid: {uid}</p>
                <p className="font-mono text-[#221F1D]">email: {email || 'draganamarceta1996@gmail.com'}</p>
                <p className="font-mono text-[#221F1D]">name: Dragana</p>
                <p className="font-mono text-[#221F1D]">role: owner</p>
                <p className="font-mono text-[#221F1D]">salonId: {salonId}</p>
                <p className="font-mono text-[#221F1D]">active: true</p>
              </div>
            </>
          ) : (
            <p>
              Provjerite u Firebase Firestore konzoli da dokument{' '}
              <span className="font-mono text-[#221F1D]">users/{uid}</span> ima{' '}
              <span className="font-mono text-[#221F1D]">salonId: {salonId}</span>,{' '}
              <span className="font-mono text-[#221F1D]">active: true</span> i{' '}
              <span className="font-mono text-[#221F1D]">role: owner</span>.
            </p>
          )}
        </div>

        <div className="space-y-2.5">
          <button
            type="button"
            disabled={checking}
            onClick={() => void handleRecheck()}
            className="w-full min-h-[48px] px-4 rounded-2xl bg-[#C4797F] text-white text-sm font-semibold hover:bg-[#b56a70] disabled:opacity-60 transition-colors cursor-pointer"
          >
            {checking ? 'Provjera pristupa...' : 'Provjeri pristup ponovo'}
          </button>

          <button
            type="button"
            disabled={checking}
            onClick={() => void onSignOut()}
            className="w-full min-h-[42px] px-4 rounded-2xl text-xs font-medium text-[#6E655F] hover:text-[#221F1D] cursor-pointer"
          >
            Odjavi se
          </button>
        </div>
      </div>
    </div>
  );
};
