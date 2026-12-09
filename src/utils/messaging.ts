import { Appointment } from '../types/salon';
import { formatDateDMY, getAppointmentServicesLabel, normalizePhoneDigits } from './formatters';

export type MessageTemplateType =
  | 'podsjetnik'
  | 'potvrda'
  | 'promjena'
  | 'otkazivanje'
  | 'zahvalnica'
  | 'naredna_posjeta';

export const MESSAGE_TEMPLATE_LABELS: Record<MessageTemplateType, string> = {
  podsjetnik: 'Podsjetnik za dolazak',
  potvrda: 'Potvrda zakazanog termina',
  promjena: 'Obavještenje o promjeni termina',
  otkazivanje: 'Obavještenje o otkazivanju',
  zahvalnica: 'Zahvalnica nakon posjete',
  naredna_posjeta: 'Podsjetnik za narednu posjetu',
};

function getGreetingName(fullName?: string): string {
  const trimmed = (fullName || '').trim();
  if (!trimmed || trimmed.toLowerCase() === 'klijent' || trimmed.toLowerCase() === 'klijentica') {
    return 'Poštovani';
  }
  const firstName = trimmed.split(/\s+/)[0];
  return `Poštovana ${firstName}`;
}

export function buildFormalSalonMessage(
  type: MessageTemplateType,
  opts: {
    customerName?: string;
    date?: string;
    startTime?: string;
    serviceNames?: string;
    suggestedDate?: string;
  }
): string {
  const greeting = getGreetingName(opts.customerName);
  const dateStr = opts.date ? formatDateDMY(opts.date) : 'danas';
  const timeStr = opts.startTime || '10:00';
  const serviceStr = opts.serviceNames || 'frizerske usluge';

  switch (type) {
    case 'podsjetnik':
      return `${greeting},

Ljubazno Vas podsjećamo da imate zakazan termin u D’Hair Studio danas u ${timeStr} časova za uslugu ${serviceStr}.

Radujemo se Vašem dolasku!

Srdačan pozdrav,
D’Hair Studio`;

    case 'potvrda':
      return `${greeting},

Potvrđujemo Vaš termin u D’Hair Studio dana ${dateStr}. u ${timeStr} časova za uslugu ${serviceStr}.

Radujemo se Vašem dolasku!

Srdačan pozdrav,
D’Hair Studio`;

    case 'promjena':
      return `${greeting},

Obavještavamo Vas o promjeni termina u D’Hair Studio. Vaš novi termin je dana ${dateStr}. u ${timeStr} časova za uslugu ${serviceStr}.

Molimo Vas da nam javite ako Vam vrijeme odgovara.

Srdačan pozdrav,
D’Hair Studio`;

    case 'otkazivanje':
      return `${greeting},

Obavještavamo Vas da je Vaš termin u D’Hair Studio zakazan za ${dateStr}. u ${timeStr} časova (${serviceStr}) otkazan.

Slobodno nam se javite za dogovor novog termina.

Srdačan pozdrav,
D’Hair Studio`;

    case 'zahvalnica':
      return `${greeting},

Hvala Vam što ste danas posjetili D’Hair Studio! Nadamo se da ste zadovoljni uslugom (${serviceStr}) i jedva čekamo Vaš ponovni dolazak.

Srdačan pozdrav,
D’Hair Studio`;

    case 'naredna_posjeta':
      return `${greeting},

Želimo Vas podsjetiti da je uskoro idealno vrijeme za Vašu narednu posjetu u D’Hair Studio${
        opts.suggestedDate ? ` (preporučeni datum oko ${formatDateDMY(opts.suggestedDate)}.)` : ''
      } za održavanje usluge ${serviceStr}.

Javite nam se za rezervaciju termina!

Srdačan pozdrav,
D’Hair Studio`;
  }
}

export function buildAppointmentMessage(
  type: MessageTemplateType,
  apt: Appointment
): string {
  return buildFormalSalonMessage(type, {
    customerName: apt.customerName,
    date: apt.date,
    startTime: apt.startTime,
    serviceNames: getAppointmentServicesLabel(apt),
    suggestedDate: apt.nextVisitSuggestedDate,
  });
}

export function buildWhatsAppUrl(phone: string, text: string): string {
  const digits = normalizePhoneDigits(phone);
  const encoded = encodeURIComponent(text);
  return digits
    ? `https://wa.me/${digits}?text=${encoded}`
    : `https://wa.me/?text=${encoded}`;
}

export function buildViberUrl(phone: string, text: string): string {
  const digits = normalizePhoneDigits(phone);
  const encoded = encodeURIComponent(text);
  if (digits) {
    return `viber://chat?number=%2B${digits}&draft=${encoded}`;
  }
  return `viber://forward?text=${encoded}`;
}

export function buildSmsUrl(phone: string, text: string): string {
  const digits = normalizePhoneDigits(phone);
  const target = digits ? `+${digits}` : phone.replace(/\s+/g, '');
  const encoded = encodeURIComponent(text);
  return `sms:${target}?body=${encoded}`;
}
