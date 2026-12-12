import React, { useState } from 'react';

interface LoginScreenProps {
  onSignIn: (username: string, password: string) => Promise<{ ok: boolean; error?: string }>;
}

export const LoginScreen: React.FC<LoginScreenProps> = ({ onSignIn }) => {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);

    if (!username.trim() || !password) {
      setError('Unesite korisničko ime i lozinku.');
      return;
    }

    setSubmitting(true);
    try {
      const result = await onSignIn(username, password);
      if (!result.ok) {
        setError(result.error || 'Prijava nije uspjela.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#FAF8F4] text-[#141210] flex items-center justify-center p-4 sm:p-6">
      <div className="w-full max-w-md rounded-3xl bg-white border border-[#C59B43]/30 shadow-[0_12px_36px_rgba(20,18,16,0.06)] p-6 sm:p-8 space-y-6">
        <div className="flex flex-col items-center text-center space-y-3">
          <img
            src="/src/assets/images/dhair_refined_logo_1796822240493.jpg"
            alt="D'Hair Studio"
            referrerPolicy="no-referrer"
            className="w-20 h-16 rounded-2xl object-contain bg-[#FAF8F4] border border-[#C59B43]/40 p-1"
          />
          <div>
            <h1 className="font-display text-2xl sm:text-3xl font-semibold text-[#141210]">
              D&apos;Hair Studio
            </h1>
            <p className="text-xs text-[#7A5A1B] font-medium mt-1">
              Salon Manager · Banja Luka
            </p>
          </div>
        </div>

        <form onSubmit={handleSubmit} className="space-y-4">
          <div className="space-y-1.5">
            <label
              htmlFor="login-username"
              className="block text-xs font-semibold text-[#4D463F]"
            >
              Korisničko ime
            </label>
            <input
              id="login-username"
              type="text"
              autoComplete="username"
              autoCapitalize="none"
              autoCorrect="off"
              spellCheck={false}
              value={username}
              onChange={(e) => {
                setUsername(e.target.value);
                if (error) setError(null);
              }}
              disabled={submitting}
              placeholder="Unesite korisničko ime"
              className="w-full min-h-[48px] px-4 rounded-2xl bg-[#FAF8F4] border border-[#141210]/15 text-sm text-[#141210] focus:outline-none focus:border-[#C59B43]"
            />
          </div>

          <div className="space-y-1.5">
            <label
              htmlFor="login-password"
              className="block text-xs font-semibold text-[#4D463F]"
            >
              Lozinka
            </label>
            <input
              id="login-password"
              type="password"
              autoComplete="current-password"
              value={password}
              onChange={(e) => {
                setPassword(e.target.value);
                if (error) setError(null);
              }}
              disabled={submitting}
              placeholder="Unesite lozinku"
              className="w-full min-h-[48px] px-4 rounded-2xl bg-[#FAF8F4] border border-[#141210]/15 text-sm text-[#141210] focus:outline-none focus:border-[#C59B43]"
            />
          </div>

          {error && (
            <div className="rounded-2xl bg-[#F5F2ED] border border-[#141210]/20 px-4 py-3 text-xs font-semibold text-[#141210]">
              {error}
            </div>
          )}

          <button
            type="submit"
            disabled={submitting}
            className="w-full min-h-[48px] px-4 rounded-2xl bg-[#141210] border border-[#C59B43]/50 text-[#FAF8F4] text-sm font-semibold hover:bg-[#29241F] disabled:opacity-60 transition-colors cursor-pointer"
          >
            {submitting ? 'Prijavljivanje...' : 'Prijavi se'}
          </button>
        </form>
      </div>
    </div>
  );
};
