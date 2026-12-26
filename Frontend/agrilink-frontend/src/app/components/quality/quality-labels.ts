import {
  DecisionQualite,
  StatutControle,
  TypeControle
} from '../../models/controle-qualite.model';
import { StatutCertification } from '../../models/certification.model';
import { TypeRapport } from '../../models/rapport.model';
import { StatutSuiviQualite } from '../../models/suivi-recolte.model';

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

export const STATUT_SUIVI_LABELS: Record<StatutSuiviQualite, string> = {
  EN_ATTENTE_CONTROLE: 'En attente de contrôle',
  CONTROLE_EN_COURS: 'Contrôle en cours',
  CONTROLE_TERMINE: 'Contrôle terminé',
  EN_ATTENTE_RECEPTION: 'En attente : Réception',
  RECEPTION_EN_COURS: 'Réception en cours',
  RECEPTION_NON_CONFORME: 'Réception non conforme',
  EN_ATTENTE_STOCKAGE: 'En attente : Stockage',
  STOCKAGE_EN_COURS: 'Stockage en cours',
  STOCKAGE_NON_CONFORME: 'Stockage non conforme',
  EN_ATTENTE_AVANT_COMMERCIALISATION: 'En attente : Avant vente',
  AVANT_COMMERCIALISATION_EN_COURS: 'Avant vente en cours',
  AVANT_COMMERCIALISATION_NON_CONFORME: 'Avant vente non conforme',
  EN_ATTENTE_EXPEDITION: 'En attente : Expédition',
  EXPEDITION_EN_COURS: 'Expédition en cours',
  EXPEDITION_NON_CONFORME: 'Expédition non conforme',
  QUALITE_VALIDEE: 'Qualité validée'
};

export function getStatutSuiviLabel(statut: StatutSuiviQualite): string {
  return STATUT_SUIVI_LABELS[statut] ?? statut;
}

export function isSuiviControlled(statut: StatutSuiviQualite): boolean {
  return statut !== 'EN_ATTENTE_CONTROLE' && statut !== 'EN_ATTENTE_RECEPTION';
}

export function getStatutSuiviTone(statut: StatutSuiviQualite): 'waiting' | 'progress' | 'danger' | 'validated' {
  if (statut === 'QUALITE_VALIDEE' || statut === 'CONTROLE_TERMINE') {
    return 'validated';
  }
  if (statut.endsWith('_NON_CONFORME')) {
    return 'danger';
  }
  if (statut.endsWith('_EN_COURS')) {
    return 'progress';
  }
  return 'waiting';
}

export function getNextControlTypeForSuivi(statut: StatutSuiviQualite): TypeControle | null {
  switch (statut) {
    case 'EN_ATTENTE_CONTROLE':
    case 'EN_ATTENTE_RECEPTION':
    case 'RECEPTION_NON_CONFORME':
      return 'RECEPTION';
    case 'EN_ATTENTE_STOCKAGE':
    case 'STOCKAGE_NON_CONFORME':
      return 'STOCKAGE';
    case 'EN_ATTENTE_AVANT_COMMERCIALISATION':
    case 'AVANT_COMMERCIALISATION_NON_CONFORME':
      return 'AVANT_COMMERCIALISATION';
    case 'EN_ATTENTE_EXPEDITION':
    case 'EXPEDITION_NON_CONFORME':
      return 'EXPEDITION';
    default:
      return null;
  }
}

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
