import React, { useEffect, useState } from 'react';
import { Copy, MessageCircle, MessageSquare, PhoneCall, Send, X } from 'lucide-react';
import { useSalon } from '../context/SalonContext';
import { Appointment, MessagingChannel } from '../types/salon';
import { formatDateDMY, getAppointmentServicesLabel } from '../utils/formatters';
import {
  buildAppointmentMessage,
  buildFormalSalonMessage,
  buildSmsUrl,
  buildViberUrl,
  buildWhatsAppUrl,
  MESSAGE_TEMPLATE_LABELS,
  MessageTemplateType,
} from '../utils/messaging';

interface ReminderSendModalProps {
  isOpen: boolean;
  appointment?: Appointment | null;
  customerFallback?: {
    name: string;
    phone: string;
  } | null;
  initialTemplate?: MessageTemplateType;
  isAutoReminder?: boolean;
  onClose: () => void;
  onNotify: (msg: string) => void;
}

export const ReminderSendModal: React.FC<ReminderSendModalProps> = ({
  isOpen,
  appointment,
  customerFallback,
  initialTemplate = 'podsjetnik',
  isAutoReminder = false,
  onClose,
  onNotify,
}) => {
  const { logAppointmentReminder } = useSalon();
  const [templateType, setTemplateType] = useState<MessageTemplateType>(initialTemplate);
  const [messageText, setMessageText] = useState('');
  const [copied, setCopied] = useState(false);

  const phone = appointment?.customerPhone || customerFallback?.phone || '';
  const customerName = appointment?.customerName || customerFallback?.name || '';

  useEffect(() => {
    if (!isOpen) return;
    setTemplateType(initialTemplate);
    setCopied(false);
    if (appointment) {
      setMessageText(buildAppointmentMessage(initialTemplate, appointment));
      if (isAutoReminder) {
        void logAppointmentReminder(appointment.id, {
          notificationShownAt: new Date().toISOString(),
          statusLabel: 'Notifikacija prikazana',
        });
      }
    } else {
      setMessageText(
        buildFormalSalonMessage(initialTemplate, {
          customerName: customerFallback?.name,
        })
      );
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [isOpen, appointment?.id, customerFallback?.name, initialTemplate]);

  if (!isOpen || (!appointment && !customerFallback)) return null;

  const handleTemplateChange = (next: MessageTemplateType) => {
    setTemplateType(next);
    if (appointment) {
      setMessageText(buildAppointmentMessage(next, appointment));
    } else {
      setMessageText(
        buildFormalSalonMessage(next, {
          customerName: customerFallback?.name,
        })
      );
    }
  };

  const handleCopyFallback = async () => {
    const combined = `${phone}\n\n${messageText}`;
    try {
      await navigator.clipboard.writeText(combined);
      setCopied(true);
      onNotify('Broj telefona i tekst poruke su kopirani.');
    } catch {
      onNotify('Označite i kopirajte tekst ručno ako preglednik blokira clipboard.');
    }
  };

  const openChannel = async (channel: Exclude<MessagingChannel, 'preskoceno'>) => {
    const url =
      channel === 'viber'
        ? buildViberUrl(phone, messageText)
        : channel === 'whatsapp'
        ? buildWhatsAppUrl(phone, messageText)
        : buildSmsUrl(phone, messageText);

    if (appointment) {
      await logAppointmentReminder(appointment.id, {
        selectedChannel: channel,
        appOpenedAt: new Date().toISOString(),
        statusLabel: 'Aplikacija otvorena · Slanje nije potvrđeno',
      });
    }

    // Copy text silently as backup for Viber when draft intent isn't supported on some devices
    if (channel === 'viber') {
      try {
        await navigator.clipboard.writeText(messageText);
      } catch {
        // Ignore clipboard errors
      }
    }

    const link = document.createElement('a');
    link.href = url;
    if (channel === 'whatsapp') {
      link.target = '_blank';
      link.rel = 'noopener noreferrer';
    }
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);

    const channelLabel =
      channel === 'viber' ? 'Viber' : channel === 'whatsapp' ? 'WhatsApp' : 'SMS';
    onNotify(
      `Otvoren ${channelLabel} sa pripremljenom porukom. Potvrdite slanje u aplikaciji.`
    );
    onClose();
  };

  const handleSkip = async () => {
    if (appointment) {
      await logAppointmentReminder(appointment.id, {
        selectedChannel: 'preskoceno',
        statusLabel: 'Preskočeno slanje',
      });
    }
    onClose();
  };

  return (
    <div className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#141210]/50 backdrop-blur-xs p-0 sm:p-4">
      <div className="w-full sm:max-w-lg max-h-[92vh] bg-[#FAF8F4] rounded-t-3xl sm:rounded-3xl shadow-2xl border border-[#C59B43]/30 flex flex-col overflow-hidden">
        <div className="px-5 py-4 bg-white border-b border-[#C59B43]/20 flex items-center justify-between shrink-0">
          <div className="min-w-0">
            <p className="text-xs font-semibold text-[#7A5A1B]">
              {isAutoReminder
                ? 'Podsjetnik 60 min prije termina'
                : 'Slanje poruke klijentici'}
            </p>
            <h2 className="font-display text-2xl font-semibold text-[#141210] truncate">
              {customerName || 'Klijentica'}
            </h2>
            {appointment && (
              <p className="text-xs text-[#6F675E] tabular-nums">
                {formatDateDMY(appointment.date)} u {appointment.startTime} ·{' '}
                {getAppointmentServicesLabel(appointment)}
              </p>
            )}
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Zatvori"
            className="min-w-[44px] min-h-[44px] rounded-xl bg-[#FAF8F4] border border-[#141210]/10 flex items-center justify-center text-[#141210] hover:bg-[#F7F1E4] cursor-pointer"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <div className="flex-1 overflow-y-auto p-5 space-y-4">
          {isAutoReminder && appointment && (
            <div className="rounded-2xl bg-[#F7F1E4] border border-[#DEC68E] p-3.5 text-sm text-[#7A5A1B]">
              <p className="font-semibold text-[#141210]">D’Hair Studio – Termin za sat vremena!</p>
              <p className="mt-0.5 text-xs">
                Klijentica {appointment.customerName} dolazi u {appointment.startTime}{' '}
                časova na {getAppointmentServicesLabel(appointment)}. Želite li poslati
                podsjetnik klijentici?
              </p>
            </div>
          )}

          {/* Template selector */}
          <div className="space-y-1.5">
            <label className="block text-xs font-medium text-[#6F675E]">
              Vrsta poruke
            </label>
            <div className="flex flex-wrap gap-1.5">
              {(Object.keys(MESSAGE_TEMPLATE_LABELS) as MessageTemplateType[]).map(
                (key) => (
                  <button
                    key={key}
                    type="button"
                    onClick={() => handleTemplateChange(key)}
                    className={`min-h-[36px] px-3 rounded-xl text-xs font-medium border transition-colors cursor-pointer ${
                      templateType === key
                        ? 'bg-[#141210] border-[#C59B43]/50 text-[#E4C67D]'
                        : 'bg-white border-[#141210]/12 text-[#4D463F] hover:bg-[#F7F1E4]'
                    }`}
                  >
                    {MESSAGE_TEMPLATE_LABELS[key]}
                  </button>
                )
              )}
            </div>
          </div>

          {/* Editable message */}
          <div className="rounded-2xl bg-white border border-[#141210]/10 p-4 space-y-2">
            <div className="flex items-center justify-between text-xs text-[#6F675E]">
              <span>Broj: <strong className="text-[#141210] tabular-nums">{phone}</strong></span>
              <button
                type="button"
                onClick={handleCopyFallback}
                className="inline-flex items-center gap-1 font-semibold text-[#7A5A1B] hover:text-[#141210] cursor-pointer"
              >
                <Copy className="w-3.5 h-3.5" />
                {copied ? 'Kopirano' : 'Kopiraj tekst i broj'}
              </button>
            </div>
            <textarea
              rows={7}
              value={messageText}
              onChange={(e) => setMessageText(e.target.value)}
              className="w-full px-3.5 py-2.5 rounded-xl bg-[#FAF8F4] border border-[#141210]/12 text-sm text-[#141210] leading-relaxed focus:outline-none focus:border-[#C59B43]"
            />
            <p className="text-[11px] text-[#6F675E]">
              Poruku možete prilagoditi prije slanja. Aplikacija nikada ne šalje poruke bez Vaše potvrde.
            </p>
          </div>

          {/* 3 Large Channel Buttons */}
          <div className="space-y-2.5">
            <button
              type="button"
              onClick={() => openChannel('viber')}
              className="w-full min-h-[52px] px-5 rounded-2xl bg-[#7360F2] text-white text-sm font-semibold hover:opacity-95 flex items-center justify-center gap-2.5 cursor-pointer"
            >
              <PhoneCall className="w-5 h-5" />
              Pošalji putem Vibera
            </button>

            <button
              type="button"
              onClick={() => openChannel('whatsapp')}
              className="w-full min-h-[52px] px-5 rounded-2xl bg-[#25D366] text-[#111B21] text-sm font-semibold hover:opacity-95 flex items-center justify-center gap-2.5 cursor-pointer"
            >
              <MessageCircle className="w-5 h-5" />
              Pošalji putem WhatsAppa
            </button>

            <button
              type="button"
              onClick={() => openChannel('sms')}
              className="w-full min-h-[52px] px-5 rounded-2xl bg-[#141210] border border-[#C59B43]/55 text-[#FAF8F4] text-sm font-semibold hover:bg-[#29241F] flex items-center justify-center gap-2.5 cursor-pointer"
            >
              <MessageSquare className="w-5 h-5 text-[#E4C67D]" />
              Pošalji SMS
            </button>

            <button
              type="button"
              onClick={handleSkip}
              className="w-full min-h-[44px] px-4 rounded-xl bg-white border border-[#141210]/12 text-xs font-semibold text-[#6F675E] hover:text-[#141210] flex items-center justify-center gap-1.5 cursor-pointer"
            >
              <Send className="w-3.5 h-3.5 opacity-60" />
              Preskoči slanje
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
