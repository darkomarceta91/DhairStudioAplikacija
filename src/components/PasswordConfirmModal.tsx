import React, { useEffect, useState } from 'react';
import { Eye, EyeOff, Lock, Trash2, X } from 'lucide-react';
import { useSalon } from '../context/SalonContext';

interface PasswordConfirmModalProps {
  isOpen: boolean;
  title: string;
  description: string;
  confirmLabel?: string;
  extraCheckboxLabel?: string;
  extraCheckboxDefault?: boolean;
  onClose: () => void;
  onConfirmed: (options: { extraChecked: boolean }) => Promise<void>;
}

export const PasswordConfirmModal: React.FC<PasswordConfirmModalProps> = ({
  isOpen,
  title,
  description,
  confirmLabel = 'Potvrdi i obriši',
  extraCheckboxLabel,
  extraCheckboxDefault = true,
  onClose,
  onConfirmed,
}) => {
  const { verifyActionPassword } = useSalon();
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [extraChecked, setExtraChecked] = useState(extraCheckboxDefault);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!isOpen) return;
    setPassword('');
    setShowPassword(false);
    setExtraChecked(extraCheckboxDefault);
    setError(null);
    setSubmitting(false);
  }, [isOpen, extraCheckboxDefault]);

  if (!isOpen) return null;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (submitting) return;
    setError(null);
    setSubmitting(true);
    try {
      await verifyActionPassword(password);
      await onConfirmed({ extraChecked });
      onClose();
    } catch (err) {
      setError(
        err instanceof Error ? err.message : 'Brisanje nije uspjelo. Pokušajte ponovo.'
      );
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-[60] flex items-end sm:items-center justify-center bg-[#141210]/60 backdrop-blur-xs p-0 sm:p-4">
      <div className="w-full sm:max-w-md bg-white rounded-t-3xl sm:rounded-3xl p-5 sm:p-6 shadow-2xl border border-[#C59B43]/35 space-y-4">
        <div className="flex items-start justify-between gap-3">
          <div className="flex items-start gap-3 min-w-0">
            <div className="w-11 h-11 rounded-2xl bg-[#141210] border border-[#C59B43]/50 text-[#E4C67D] flex items-center justify-center shrink-0">
              <Lock className="w-5 h-5" />
            </div>
            <div className="min-w-0">
              <h3 className="font-display text-xl sm:text-2xl font-semibold text-[#141210] leading-tight">
                {title}
              </h3>
              <p className="mt-1 text-xs sm:text-sm text-[#4D463F] break-words">
                {description}
              </p>
            </div>
          </div>

          <button
            type="button"
            disabled={submitting}
            onClick={onClose}
            aria-label="Zatvori"
            className="min-w-[40px] min-h-[40px] rounded-xl bg-[#FAF8F4] flex items-center justify-center text-[#141210] hover:bg-[#F7F1E4] shrink-0 cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="space-y-3.5">
          {extraCheckboxLabel && (
            <label className="flex items-start gap-2.5 rounded-2xl bg-[#FAF8F4] border border-[#C59B43]/25 p-3 cursor-pointer">
              <input
                type="checkbox"
                checked={extraChecked}
                onChange={(e) => setExtraChecked(e.target.checked)}
                disabled={submitting}
                className="w-4 h-4 mt-0.5 accent-[#B5892F] shrink-0"
              />
              <span className="text-xs font-medium text-[#141210]">
                {extraCheckboxLabel}
              </span>
            </label>
          )}

          <div className="space-y-1.5">
            <label
              htmlFor="delete-confirm-password"
              className="block text-xs font-semibold text-[#4D463F]"
            >
              Unesite lozinku naloga za potvrdu
            </label>
            <div className="relative">
              <input
                id="delete-confirm-password"
                type={showPassword ? 'text' : 'password'}
                autoComplete="current-password"
                autoFocus
                required
                value={password}
                onChange={(e) => {
                  setPassword(e.target.value);
                  if (error) setError(null);
                }}
                disabled={submitting}
                placeholder="Vaša lozinka za prijavu..."
                className="w-full min-h-[46px] pl-3.5 pr-11 rounded-xl bg-[#FAF8F4] border border-[#141210]/15 text-sm text-[#141210] focus:outline-none focus:border-[#C59B43]"
              />
              <button
                type="button"
                onClick={() => setShowPassword((v) => !v)}
                aria-label={showPassword ? 'Sakrij lozinku' : 'Prikaži lozinku'}
                className="absolute right-1.5 top-1/2 -translate-y-1/2 w-9 h-9 rounded-lg flex items-center justify-center text-[#6F675E] hover:text-[#141210] cursor-pointer"
              >
                {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
              </button>
            </div>
          </div>

          {error && (
            <div className="rounded-xl bg-[#F5F2ED] border border-[#141210]/25 px-3.5 py-2.5 text-xs font-semibold text-[#141210]">
              {error}
            </div>
          )}

          <div className="flex items-center gap-2.5 pt-1">
            <button
              type="button"
              disabled={submitting}
              onClick={onClose}
              className="min-h-[46px] px-4 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm font-medium text-[#141210] hover:bg-[#F7F1E4] whitespace-nowrap shrink-0 cursor-pointer"
            >
              Odustani
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="flex-1 min-w-0 min-h-[46px] px-4 rounded-xl bg-[#141210] border border-[#C59B43]/50 hover:bg-[#29241F] text-[#FAF8F4] text-sm font-semibold flex items-center justify-center gap-2 whitespace-nowrap disabled:opacity-60 cursor-pointer"
            >
              <Trash2 className="w-4 h-4 text-[#E4C67D] shrink-0" />
              <span className="truncate">
                {submitting ? 'Brisanje...' : confirmLabel}
              </span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
