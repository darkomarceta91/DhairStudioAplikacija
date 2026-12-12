import React from 'react';

interface ErrorBoundaryState {
  hasError: boolean;
  message: string;
}

export class ErrorBoundary extends React.Component<
  { children: React.ReactNode },
  ErrorBoundaryState
> {
  constructor(props: { children: React.ReactNode }) {
    super(props);
    this.state = { hasError: false, message: '' };
  }

  static getDerivedStateFromError(error: Error): ErrorBoundaryState {
    return {
      hasError: true,
      message: error?.message || 'Došlo je do neočekivane greške.',
    };
  }

  render() {
    if (this.state.hasError) {
      let friendly = 'Došlo je do greške u komunikaciji sa bazom podataka.';
      try {
        const parsed = JSON.parse(this.state.message);
        if (parsed?.error) {
          friendly = `Greška (${parsed.operationType || 'firebase'}): ${parsed.error}`;
        }
      } catch {
        friendly = this.state.message;
      }

      return (
        <div className="min-h-screen bg-[#FAF8F4] flex items-center justify-center p-6">
          <div className="max-w-md w-full rounded-3xl bg-white border border-[#C59B43]/35 p-6 text-center space-y-4 shadow-sm">
            <h1 className="font-display text-2xl font-semibold text-[#141210]">
              D&apos;Hair Studio – Obavijest
            </h1>
            <p className="text-sm text-[#6F675E] break-words">{friendly}</p>
            <button
              type="button"
              onClick={() => window.location.reload()}
              className="min-h-[44px] px-5 rounded-xl bg-[#141210] border border-[#C59B43]/50 text-[#FAF8F4] text-sm font-semibold cursor-pointer"
            >
              Osvježi aplikaciju
            </button>
          </div>
        </div>
      );
    }
    return this.props.children;
  }
}
