import {
  DecisionQualite,
  StatutControle,
  TypeControle
} from '../../models/controle-qualite.model';
import { StatutCertification } from '../../models/certification.model';
import { TypeRapport } from '../../models/rapport.model';

export const TYPE_CONTROLE_LABELS: Record<TypeControle, string> = {
  RECEPTION: 'Réception',
  STOCKAGE: 'Stockage',
  AVANT_COMMERCIALISATION: 'Avant commercialisation',
  EXPEDITION: 'Expédition'
};

export const DECISION_QUALITE_LABELS: Record<DecisionQualite, string> = {
  CONFORME: 'Conforme',
  NON_CONFORME: 'Non conforme'
};

export const STATUT_CONTROLE_LABELS: Record<StatutControle, string> = {
  EN_COURS: 'En cours',
  TERMINE: 'Terminé',
  ANNULE: 'Annulé'
};

export const STATUT_CERTIFICATION_LABELS: Record<StatutCertification, string> = {
  VALIDEE: 'Validée',
  EXPIREE: 'Expirée',
  ARCHIVEE: 'Archivée'
};

export const TYPE_RAPPORT_LABELS: Record<TypeRapport, string> = {
  CONTROLE_QUALITE: 'Contrôles qualité',
  CERTIFICATION: 'Certifications'
};

export function getTypeControleLabel(type: TypeControle): string {
  return TYPE_CONTROLE_LABELS[type] ?? type;
}

export function getDecisionLabel(decision: DecisionQualite | null | undefined): string {
  if (!decision) {
    return 'Non renseignée';
  }
  return DECISION_QUALITE_LABELS[decision] ?? decision;
}

export function getStatutControleLabel(statut: StatutControle): string {
  return STATUT_CONTROLE_LABELS[statut] ?? statut;
}

export function getStatutCertificationLabel(statut: StatutCertification): string {
  return STATUT_CERTIFICATION_LABELS[statut] ?? statut;
}

export function getTypeRapportLabel(type: TypeRapport): string {
  return TYPE_RAPPORT_LABELS[type] ?? type;
}

/**
 * Formats an ISO or backend date string to `YYYY-MM-DDTHH:mm` for datetime-local inputs.
 */
export function toDateTimeLocalInput(value: string | null | undefined): string {
  if (!value) {
    return '';
  }
  const normalized = value.trim();
  if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}/.test(normalized)) {
    return normalized.slice(0, 16);
  }
  const date = new Date(normalized);
  if (Number.isNaN(date.getTime())) {
    return '';
  }
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

/**
 * Formats a date string to `YYYY-MM-DD` for date inputs.
 */
export function toDateInput(value: string | null | undefined): string {
  if (!value) {
    return '';
  }
  const normalized = value.trim();
  if (/^\d{4}-\d{2}-\d{2}/.test(normalized)) {
    return normalized.slice(0, 10);
  }
  const date = new Date(normalized);
  if (Number.isNaN(date.getTime())) {
    return '';
  }
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/**
 * Extracts a human-readable error message from Angular HttpErrorResponse or unknown errors.
 */
export function extractApiErrorMessage(err: unknown, fallback: string): string {
  if (!err || typeof err !== 'object') {
    return fallback;
  }
  const httpErr = err as {
    status?: number;
    message?: string;
    error?: unknown;
  };
  if (httpErr.status === 0) {
    return 'Impossible de joindre l’API Gateway (port 9000) ou le microservice MS6 (port 8086). Vérifiez qu’ils sont démarrés.';
  }
  const body = httpErr.error;
  if (typeof body === 'string' && body.trim().length > 0) {
    return body;
  }
  if (body && typeof body === 'object') {
    const payload = body as Record<string, unknown>;
    const msg = payload['message'] ?? payload['detail'] ?? payload['error'];
    if (typeof msg === 'string' && msg.trim().length > 0) {
      return msg;
    }
  }
  return fallback;
}
