import { DeliveryStatus, TrackingEventResponse } from '../../models/delivery.model';

export const UUID_PATTERN =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export const DELIVERY_STATUS_LABELS: Record<DeliveryStatus, string> = {
  PENDING: 'En attente',
  ASSIGNED: 'Assignée',
  PICKED_UP: 'Récupérée',
  IN_TRANSIT: 'En cours de livraison',
  DELIVERED: 'Livrée',
  FAILED: 'Échouée',
  CANCELLED: 'Annulée',
};

export const DELIVERY_STATUS_ICONS: Record<DeliveryStatus, string> = {
  PENDING: 'fa-clock',
  ASSIGNED: 'fa-user-check',
  PICKED_UP: 'fa-box-open',
  IN_TRANSIT: 'fa-truck',
  DELIVERED: 'fa-check-circle',
  FAILED: 'fa-exclamation-triangle',
  CANCELLED: 'fa-times-circle',
};

/**
 * Transitions allowed via PATCH /api/ms4/deliveries/{id}/status.
 * PENDING -> ASSIGNED must go through PATCH /api/ms4/deliveries/{id}/assign.
 */
export const ALLOWED_STATUS_TRANSITIONS: Record<DeliveryStatus, readonly DeliveryStatus[]> = {
  PENDING: ['CANCELLED'],
  ASSIGNED: ['PICKED_UP', 'CANCELLED'],
  PICKED_UP: ['IN_TRANSIT', 'FAILED'],
  IN_TRANSIT: ['DELIVERED', 'FAILED'],
  DELIVERED: [],
  FAILED: [],
  CANCELLED: [],
};

/**
 * Transitions allowed exclusively for TRANSPORTEUR on assigned deliveries.
 * Excludes PENDING, ASSIGNED and CANCELLED (ADMIN-only).
 */
export const TRANSPORTER_STATUS_TRANSITIONS: Record<DeliveryStatus, readonly DeliveryStatus[]> = {
  PENDING: [],
  ASSIGNED: ['PICKED_UP'],
  PICKED_UP: ['IN_TRANSIT', 'FAILED'],
  IN_TRANSIT: ['DELIVERED', 'FAILED'],
  DELIVERED: [],
  FAILED: [],
  CANCELLED: [],
};

export const ALL_DELIVERY_STATUSES: readonly DeliveryStatus[] = [
  'PENDING',
  'ASSIGNED',
  'PICKED_UP',
  'IN_TRANSIT',
  'DELIVERED',
  'FAILED',
  'CANCELLED',
];

export const EDITABLE_DELIVERY_STATUSES: readonly DeliveryStatus[] = [
  'PENDING',
  'ASSIGNED',
];

export const TERMINAL_DELIVERY_STATUSES: readonly DeliveryStatus[] = [
  'DELIVERED',
  'FAILED',
  'CANCELLED',
];

export const ACTIVE_DELIVERY_STATUSES: readonly DeliveryStatus[] = [
  'ASSIGNED',
  'PICKED_UP',
  'IN_TRANSIT',
];

export function getDeliveryStatusLabel(status: DeliveryStatus): string {
  return DELIVERY_STATUS_LABELS[status] ?? status;
}

export function getDeliveryStatusIcon(status: DeliveryStatus): string {
  return DELIVERY_STATUS_ICONS[status] ?? 'fa-circle';
}

export function getAllowedNextStatuses(
  status: DeliveryStatus,
  options?: { excludeAssigned?: boolean }
): DeliveryStatus[] {
  const transitions = [...(ALLOWED_STATUS_TRANSITIONS[status] ?? [])];
  if (options?.excludeAssigned) {
    return transitions.filter((target) => target !== 'ASSIGNED');
  }
  return transitions;
}

export function isTerminalDeliveryStatus(status: DeliveryStatus): boolean {
  return TERMINAL_DELIVERY_STATUSES.includes(status);
}

export function isValidUuid(value: string | null | undefined): boolean {
  return typeof value === 'string' && UUID_PATTERN.test(value.trim());
}

export function formatDeliveryDateTime(value: string | null | undefined): string {
  if (!value || !value.trim()) {
    return 'Non renseignée';
  }
  const date = new Date(value.trim());
  if (Number.isNaN(date.getTime())) {
    return 'Date indisponible';
  }
  return new Intl.DateTimeFormat('fr-TN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(date);
}

export function sortTrackingEventsChronologically(
  events: readonly TrackingEventResponse[]
): TrackingEventResponse[] {
  return [...events].sort((a, b) => {
    const timeA = new Date(a.eventDate).getTime();
    const timeB = new Date(b.eventDate).getTime();
    const validA = !Number.isNaN(timeA);
    const validB = !Number.isNaN(timeB);
    if (validA && validB && timeA !== timeB) {
      return timeA - timeB;
    }
    return a.eventDate.localeCompare(b.eventDate);
  });
}
