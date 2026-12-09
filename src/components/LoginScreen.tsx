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
    <div className="min-h-screen bg-[#FAF7F2] text-[#221F1D] flex items-center justify-center p-4 sm:p-6">
      <div className="w-full max-w-md rounded-3xl bg-white border border-[#221F1D]/8 shadow-sm p-6 sm:p-8 space-y-6">
        <div className="flex flex-col items-center text-center space-y-3">
          <img
            src="/src/assets/images/dhair_refined_logo_1796822240493.jpg"
            alt="D'Hair Studio"
            referrerPolicy="no-referrer"
            className="w-20 h-16 rounded-2xl object-contain bg-[#FAF7F2] border border-[#B5915B]/25 p-1"
          />
          <div>
            <h1 className="font-display text-2xl sm:text-3xl font-semibold text-[#221F1D]">
              D&apos;Hair Studio
            </h1>
            <p className="text-xs text-[#6E655F] mt-1">Salon Manager · Banja Luka</p>
          </div>
        </div>

        <form onSubmit={handleSubmit} className="space-y-4">
          <div className="space-y-1.5">
            <label
              htmlFor="login-username"
              className="block text-xs font-semibold text-[#57514C]"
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
              className="w-full min-h-[48px] px-4 rounded-2xl bg-[#FAF7F2] border border-[#221F1D]/12 text-sm text-[#221F1D] focus:outline-none focus:border-[#C4797F]"
            />
          </div>

          <div className="space-y-1.5">
            <label
              htmlFor="login-password"
              className="block text-xs font-semibold text-[#57514C]"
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
              className="w-full min-h-[48px] px-4 rounded-2xl bg-[#FAF7F2] border border-[#221F1D]/12 text-sm text-[#221F1D] focus:outline-none focus:border-[#C4797F]"
            />
          </div>

          {error && (
            <div className="rounded-2xl bg-[#FBEAEA] border border-[#F2CACA] px-4 py-3 text-xs font-medium text-[#9E2F2F]">
              {error}
            </div>
          )}

          <button
            type="submit"
            disabled={submitting}
            className="w-full min-h-[48px] px-4 rounded-2xl bg-[#C4797F] text-white text-sm font-semibold hover:bg-[#b56a70] disabled:opacity-60 transition-colors cursor-pointer"
          >
            {submitting ? 'Prijavljivanje...' : 'Prijavi se'}
          </button>
        </form>
      </div>
    </div>
  );
};
