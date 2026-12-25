import {
  ALLOWED_STATUS_TRANSITIONS,
  EDITABLE_DELIVERY_STATUSES,
  TRANSPORTER_STATUS_TRANSITIONS,
  getDeliveryStatusLabel,
  isTerminalDeliveryStatus,
  isValidUuid,
  sortTrackingEventsChronologically,
} from './delivery-labels';

describe('delivery-labels helpers & lifecycle', () => {
  it('should enforce exact status transition matrix matching MS4 backend', () => {
    // PENDING -> ASSIGNED must use /assign, not /status
    expect(ALLOWED_STATUS_TRANSITIONS.PENDING).toEqual(['CANCELLED']);
    expect(ALLOWED_STATUS_TRANSITIONS.ASSIGNED).toEqual(['PICKED_UP', 'CANCELLED']);
    expect(ALLOWED_STATUS_TRANSITIONS.PICKED_UP).toEqual(['IN_TRANSIT', 'FAILED']);
    expect(ALLOWED_STATUS_TRANSITIONS.IN_TRANSIT).toEqual(['DELIVERED', 'FAILED']);
    expect(ALLOWED_STATUS_TRANSITIONS.DELIVERED).toEqual([]);
    expect(ALLOWED_STATUS_TRANSITIONS.FAILED).toEqual([]);
    expect(ALLOWED_STATUS_TRANSITIONS.CANCELLED).toEqual([]);
  });

  it('should forbid CANCELLED, PENDING and ASSIGNED for transporters', () => {
    expect(TRANSPORTER_STATUS_TRANSITIONS.PENDING).toEqual([]);
    expect(TRANSPORTER_STATUS_TRANSITIONS.ASSIGNED).toEqual(['PICKED_UP']);
    expect(TRANSPORTER_STATUS_TRANSITIONS.PICKED_UP).toEqual(['IN_TRANSIT', 'FAILED']);
    expect(TRANSPORTER_STATUS_TRANSITIONS.IN_TRANSIT).toEqual(['DELIVERED', 'FAILED']);
    expect(TRANSPORTER_STATUS_TRANSITIONS.DELIVERED).toEqual([]);
    expect(TRANSPORTER_STATUS_TRANSITIONS.FAILED).toEqual([]);
    expect(TRANSPORTER_STATUS_TRANSITIONS.CANCELLED).toEqual([]);
  });

  it('should mark editable and terminal statuses accurately', () => {
    expect(EDITABLE_DELIVERY_STATUSES).toEqual(['PENDING', 'ASSIGNED']);
    expect(isTerminalDeliveryStatus('DELIVERED')).toBe(true);
    expect(isTerminalDeliveryStatus('FAILED')).toBe(true);
    expect(isTerminalDeliveryStatus('CANCELLED')).toBe(true);
    expect(isTerminalDeliveryStatus('PENDING')).toBe(false);
    expect(isTerminalDeliveryStatus('IN_TRANSIT')).toBe(false);
  });

  it('should validate Keycloak UUIDs and reject numeric MS1 IDs', () => {
    expect(isValidUuid('76b1d0e3-ad40-46e3-b3b9-c78d40a4e155')).toBe(true);
    expect(isValidUuid('  76b1d0e3-ad40-46e3-b3b9-c78d40a4e155  ')).toBe(true);
    expect(isValidUuid('42')).toBe(false);
    expect(isValidUuid('')).toBe(false);
    expect(isValidUuid(null)).toBe(false);
    expect(getDeliveryStatusLabel('IN_TRANSIT')).toBe('En cours de livraison');
  });

  it('should sort tracking events chronologically even with null updatedBy', () => {
    const sorted = sortTrackingEventsChronologically([
      {
        id: '2',
        status: 'ASSIGNED',
        eventDate: '2026-12-20T12:00:00',
        description: 'Affectée',
        updatedBy: 'e4427809-d82a-4b0b-bb95-878c62c40ae5',
      },
      {
        id: '1',
        status: 'PENDING',
        eventDate: '2026-12-20T10:00:00',
        description: 'Créée',
        updatedBy: null,
      },
    ]);

    expect(sorted.map((e) => e.status)).toEqual(['PENDING', 'ASSIGNED']);
    expect(sorted[0].updatedBy).toBeNull();
  });
});
