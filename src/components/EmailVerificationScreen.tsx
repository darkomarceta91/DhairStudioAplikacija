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
    <div className="min-h-screen bg-[#FAF8F4] text-[#141210] flex items-center justify-center p-4 sm:p-6">
      <div className="w-full max-w-md rounded-3xl bg-white border border-[#C59B43]/30 shadow-[0_12px_36px_rgba(20,18,16,0.06)] p-6 sm:p-8 space-y-5">
        <div className="flex flex-col items-center text-center space-y-3">
          <img
            src="/src/assets/images/dhair_refined_logo_1796822240493.jpg"
            alt="D'Hair Studio"
            referrerPolicy="no-referrer"
            className="w-20 h-16 rounded-2xl object-contain bg-[#FAF8F4] border border-[#C59B43]/40 p-1"
          />
          <div>
            <h1 className="font-display text-2xl font-semibold text-[#141210]">
              Potvrda e-mail adrese
            </h1>
            <p className="text-xs text-[#7A5A1B] font-medium mt-1">
              D&apos;Hair Studio · Zaštita pristupa salonu
            </p>
          </div>
        </div>

        <div className="rounded-2xl bg-[#FAF8F4] border border-[#141210]/10 p-4 text-xs sm:text-sm text-[#4D463F] space-y-1.5">
          <p>
            E-mail adresa ovog Firebase naloga
            {email ? (
              <>
                {' '}
                (<span className="font-semibold text-[#141210]">{email}</span>)
              </>
            ) : null}{' '}
            još nije verifikovana.
          </p>
          <p className="text-xs text-[#6F675E]">
            Otvorite verifikacioni link u e-mail sandučetu, a zatim dodirnite{' '}
            <span className="font-semibold text-[#141210]">Provjeri verifikaciju</span>.
          </p>
        </div>

        {activeFeedback && (
          <div
            className={`rounded-2xl border px-4 py-3 text-xs font-medium ${
              activeFeedback.type === 'error'
                ? 'bg-[#F5F2ED] border-[#141210]/20 text-[#141210]'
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
            className="w-full min-h-[48px] px-4 rounded-2xl bg-[#141210] border border-[#C59B43]/50 text-[#FAF8F4] text-sm font-semibold hover:bg-[#29241F] disabled:opacity-60 transition-colors cursor-pointer"
          >
            {busyAction === 'check' ? 'Provjeravanje...' : 'Provjeri verifikaciju'}
          </button>

          <button
            type="button"
            disabled={busyAction !== null}
            onClick={() => void handleResend()}
            className="w-full min-h-[48px] px-4 rounded-2xl bg-[#F7F1E4] border border-[#DEC68E] text-[#141210] text-sm font-semibold hover:bg-[#EFE4CC] disabled:opacity-60 transition-colors cursor-pointer"
          >
            {busyAction === 'resend'
              ? 'Slanje e-maila...'
              : 'Pošalji ponovo verifikacioni email'}
          </button>

          <button
            type="button"
            disabled={busyAction !== null}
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
