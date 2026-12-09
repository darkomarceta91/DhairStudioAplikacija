import React, { useState } from 'react';

interface EmailVerificationScreenProps {
  email: string | null;
  statusMessage: string | null;
  onResend: () => Promise<{ ok: boolean; message: string }>;
  onCheckVerification: () => Promise<{ verified: boolean; message: string }>;
  onSignOut: () => Promise<void>;
}

export const EmailVerificationScreen: React.FC<EmailVerificationScreenProps> = ({
  email,
  statusMessage,
  onResend,
  onCheckVerification,
  onSignOut,
}) => {
  const [busyAction, setBusyAction] = useState<'resend' | 'check' | null>(null);
  const [feedback, setFeedback] = useState<{ type: 'info' | 'error'; text: string } | null>(
    statusMessage ? { type: 'info', text: statusMessage } : null
  );

  const handleResend = async () => {
    setBusyAction('resend');
    setFeedback(null);
    try {
      const res = await onResend();
      setFeedback({ type: res.ok ? 'info' : 'error', text: res.message });
    } finally {
      setBusyAction(null);
    }
  };

  const handleCheck = async () => {
    setBusyAction('check');
    setFeedback(null);
    try {
      const res = await onCheckVerification();
      if (!res.verified) {
        setFeedback({ type: 'error', text: res.message });
      }
    } finally {
      setBusyAction(null);
    }
  };

  const activeFeedback =
    feedback || (statusMessage ? { type: 'info' as const, text: statusMessage } : null);

  return (
    <div className="min-h-screen bg-[#FAF7F2] text-[#221F1D] flex items-center justify-center p-4 sm:p-6">
      <div className="w-full max-w-md rounded-3xl bg-white border border-[#221F1D]/8 shadow-sm p-6 sm:p-8 space-y-5">
        <div className="flex flex-col items-center text-center space-y-3">
          <img
            src="/src/assets/images/dhair_refined_logo_1796822240493.jpg"
            alt="D'Hair Studio"
            referrerPolicy="no-referrer"
            className="w-20 h-16 rounded-2xl object-contain bg-[#FAF7F2] border border-[#B5915B]/25 p-1"
          />
          <div>
            <h1 className="font-display text-2xl font-semibold text-[#221F1D]">
              Potvrda e-mail adrese
            </h1>
            <p className="text-xs text-[#6E655F] mt-1">
              D&apos;Hair Studio · Zaštita pristupa salonu
            </p>
          </div>
        </div>

        <div className="rounded-2xl bg-[#FAF7F2] border border-[#221F1D]/8 p-4 text-xs sm:text-sm text-[#57514C] space-y-1.5">
          <p>
            E-mail adresa ovog Firebase naloga
            {email ? (
              <>
                {' '}
                (<span className="font-semibold text-[#221F1D]">{email}</span>)
              </>
            ) : null}{' '}
            još nije verifikovana.
          </p>
          <p className="text-xs text-[#6E655F]">
            Otvorite verifikacioni link u e-mail sandučetu, a zatim dodirnite{' '}
            <span className="font-semibold text-[#221F1D]">Provjeri verifikaciju</span>.
          </p>
        </div>

        {activeFeedback && (
          <div
            className={`rounded-2xl border px-4 py-3 text-xs font-medium ${
              activeFeedback.type === 'error'
                ? 'bg-[#FBEAEA] border-[#F2CACA] text-[#9E2F2F]'
                : 'bg-[#E7F4ED] border-[#BFE2CE] text-[#1E6E46]'
            }`}
          >
            {activeFeedback.text}
          </div>
        )}

        <div className="space-y-2.5">
          <button
            type="button"
            disabled={busyAction !== null}
            onClick={() => void handleCheck()}
            className="w-full min-h-[48px] px-4 rounded-2xl bg-[#C4797F] text-white text-sm font-semibold hover:bg-[#b56a70] disabled:opacity-60 transition-colors cursor-pointer"
          >
            {busyAction === 'check' ? 'Provjeravanje...' : 'Provjeri verifikaciju'}
          </button>

          <button
            type="button"
            disabled={busyAction !== null}
            onClick={() => void handleResend()}
            className="w-full min-h-[48px] px-4 rounded-2xl bg-[#FAF7F2] border border-[#221F1D]/15 text-[#221F1D] text-sm font-semibold hover:bg-[#F3EDE3] disabled:opacity-60 transition-colors cursor-pointer"
          >
            {busyAction === 'resend'
              ? 'Slanje e-maila...'
              : 'Pošalji ponovo verifikacioni email'}
          </button>

          <button
            type="button"
            disabled={busyAction !== null}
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
