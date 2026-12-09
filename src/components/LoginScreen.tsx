import React, { useState } from 'react';
import { ShieldCheck } from 'lucide-react';
import { useSalon } from '../context/SalonContext';

export const LoginScreen: React.FC = () => {
  const { signInWithGoogle, authError } = useSalon();
  const [signingIn, setSigningIn] = useState(false);

  const handleLogin = async () => {
    setSigningIn(true);
    try {
      await signInWithGoogle();
    } finally {
      setSigningIn(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#FAF7F2] flex items-center justify-center p-5">
      <div className="w-full max-w-md rounded-3xl bg-white border border-[#221F1D]/8 p-7 sm:p-8 shadow-[0_8px_36px_rgba(34,31,29,0.05)] space-y-6 text-center">
        <div className="mx-auto w-56 h-36 rounded-2xl bg-[#FAF7F2] border border-[#B5915B]/25 overflow-hidden flex items-center justify-center p-2">
          <img
            src="/src/assets/images/dhair_refined_logo_1796822240493.jpg"
            alt="D'Hair Studio logo"
            referrerPolicy="no-referrer"
            className="w-full h-full object-contain"
          />
        </div>

        <div className="space-y-1.5">
          <p className="text-xs font-medium text-[#B5915B]">Banja Luka · Salon Manager</p>
          <h1 className="font-display text-3xl font-semibold text-[#221F1D]">
            Dobrodošla, Dragana
          </h1>
          <p className="text-sm text-[#6E655F]">
            Prijavite se putem Google naloga za sinhronizaciju termina, klijenata i formula boja na svim uređajima.
          </p>
        </div>

        {authError && (
          <div className="rounded-2xl bg-[#FBEAEA] border border-[#F2CACA] p-3 text-xs text-[#9E2F2F] text-left">
            {authError}
          </div>
        )}

        <button
          type="button"
          onClick={handleLogin}
          disabled={signingIn}
          className="w-full min-h-[50px] px-5 rounded-2xl bg-[#221F1D] text-white text-sm font-semibold hover:bg-[#383330] disabled:opacity-60 transition-colors flex items-center justify-center gap-2.5 cursor-pointer"
        >
          <span>{signingIn ? 'Prijava u toku...' : 'Prijava putem Google naloga'}</span>
        </button>

        <div className="flex items-center justify-center gap-2 text-xs text-[#6E655F]">
          <ShieldCheck className="w-4 h-4 text-[#C4797F]" />
          <span>Besplatna Firebase Spark cloud sinhronizacija</span>
        </div>
      </div>
    </div>
  );
};
