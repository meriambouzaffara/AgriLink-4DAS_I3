import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { of, throwError } from 'rxjs';
import { HttpErrorResponse } from '@angular/common/http';
import { AdminDeliveryManagement } from './admin/admin-delivery-management';
import { ClientDeliveryTracking } from './client/client-delivery-tracking';
import { TransporterDashboard } from './transporter/transporter-dashboard';
import { DeliveryTrackingTimeline } from '../../components/delivery/delivery-tracking-timeline/delivery-tracking-timeline';
import { AuthService } from '../../services/auth.service';
import { DeliveryApiService } from '../../services/delivery-api.service';
import { DeliveryResponse, TrackingEventResponse } from '../../models/delivery.model';
import { AuthSession, UserRole } from '../../models/user.model';

const ADMIN_ID = '00000000-0000-4000-8000-000000000001';
const CLIENT_ID = 'aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee';
const OTHER_CLIENT_ID = 'ffffffff-bbbb-cccc-dddd-eeeeeeeeeeee';
const TRANSPORTER_ID = 'e4427809-d82a-4b0b-bb95-878c62c40ae5';
const OTHER_TRANSPORTER_ID = '11111111-d82a-4b0b-bb95-878c62c40ae5';
const DELIVERY_ID = '76b1d0e3-ad40-46e3-b3b9-c78d40a4e155';
const ORDER_ID = '11111111-2222-3333-4444-555555555555';

function makeSession(role: UserRole, keycloakId: string): AuthSession {
  return {
    accessToken: 'mock-jwt',
    expiresAt: Date.now() + 60_000,
    keycloakId,
    username: role.toLowerCase(),
    roles: [role],
    primaryRole: role,
  };
}

function makeDelivery(overrides: Partial<DeliveryResponse> = {}): DeliveryResponse {
  return {
    id: DELIVERY_ID,
    orderId: ORDER_ID,
    clientId: CLIENT_ID,
    transporterId: null,
    deliveryAddress: '15 Avenue Habib Bourguiba, Tunis',
    expectedDeliveryDate: '2099-12-25T14:00:00',
    status: 'PENDING',
    createdAt: '2026-12-19T10:00:00',
    updatedAt: '2026-12-19T10:00:00',
    deliveredAt: null,
    failureReason: null,
    ...overrides,
  };
}

function makeApiMock() {
  return {
    getAllDeliveries: vi.fn().mockReturnValue(of([])),
    getDeliveriesByClientId: vi.fn().mockReturnValue(of([])),
    getDeliveriesByTransporterId: vi.fn().mockReturnValue(of([])),
    getDeliveryById: vi.fn().mockReturnValue(of(makeDelivery())),
    getDeliveryByOrderId: vi.fn().mockReturnValue(of(makeDelivery())),
    getDeliveryTracking: vi.fn().mockReturnValue(of([])),
    createDelivery: vi.fn().mockReturnValue(of(makeDelivery())),
    assignTransporter: vi.fn().mockReturnValue(of(makeDelivery({ status: 'ASSIGNED', transporterId: TRANSPORTER_ID }))),
    updateDeliveryInfo: vi.fn().mockReturnValue(of(makeDelivery({ deliveryAddress: 'Sfax Centre' }))),
    updateDeliveryStatus: vi.fn().mockReturnValue(of(makeDelivery({ status: 'CANCELLED' }))),
    confirmReception: vi.fn().mockReturnValue(of(makeDelivery({ status: 'DELIVERED', deliveredAt: '2026-12-20T15:00:00' }))),
    countActiveDeliveriesByTransporter: vi.fn().mockReturnValue(of(0)),
    formatErrorMessage: vi.fn((err: unknown, fallback = 'Erreur') =>
      err instanceof HttpErrorResponse && err.error?.message ? String(err.error.message) : fallback
    ),
  };
}

describe('MS4 Frontend Pages & Timeline', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('AdminDeliveryManagement loads global list, computes stats, filters, assigns, edits, and cancels', () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    const pending = makeDelivery({ id: DELIVERY_ID, status: 'PENDING' });
    const inTransit = makeDelivery({
      id: '86b1d0e3-ad40-46e3-b3b9-c78d40a4e155',
      orderId: '22222222-2222-3333-4444-555555555555',
      status: 'IN_TRANSIT',
      transporterId: TRANSPORTER_ID,
      deliveryAddress: 'Sousse Corniche',
    });

    const api = makeApiMock();
    api.getAllDeliveries.mockReturnValue(of([pending, inTransit]));
    api.countActiveDeliveriesByTransporter.mockReturnValue(of(1));

    const auth = {
      session: signal(makeSession('ADMIN', ADMIN_ID)),
      hasAnyRole: vi.fn((roles: UserRole[]) => roles.includes('ADMIN')),
    };

    TestBed.configureTestingModule({
      imports: [AdminDeliveryManagement],
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: DeliveryApiService, useValue: api },
      ],
    });

    const fixture = TestBed.createComponent(AdminDeliveryManagement);
    const component = fixture.componentInstance;
    fixture.detectChanges();

    expect(api.getAllDeliveries).toHaveBeenCalledTimes(1);
    expect(component.statusCounts()['ALL']).toBe(2);
    expect(component.statusCounts()['PENDING']).toBe(1);
    expect(component.statusCounts()['IN_TRANSIT']).toBe(1);

    component.setStatusFilter('IN_TRANSIT');
    expect(component.filteredDeliveries().length).toBe(1);
    expect(component.filteredDeliveries()[0].id).toBe(inTransit.id);

    component.resetFilters();
    component.selectDeliveryFromList(pending);
    expect(component.canAssignTransporter()).toBe(true);
    expect(component.canEditDelivery()).toBe(true);
    // PENDING -> ASSIGNED excluded from generic /status transitions
    expect(component.adminAllowedTransitions()).toEqual(['CANCELLED']);

    // Edit delivery info
    component.editForm.patchValue({ deliveryAddress: 'Sfax Centre' });
    component.submitUpdateDeliveryInfo();
    expect(api.updateDeliveryInfo).toHaveBeenCalledWith(pending.id, {
      deliveryAddress: 'Sfax Centre',
    });

    // Assign transporter
    component.assignForm.patchValue({ transporterId: TRANSPORTER_ID });
    component.submitAssignTransporter();
    expect(api.assignTransporter).toHaveBeenCalledWith(pending.id, {
      transporterId: TRANSPORTER_ID,
    });

    // Cancel delivery (ADMIN only)
    component.delivery.set(pending);
    component.triggerAdminStatusTransition('CANCELLED');
    expect(api.updateDeliveryStatus).toHaveBeenCalledWith(pending.id, {
      status: 'CANCELLED',
    });
  });

  it('AdminDeliveryManagement displays error state when global listing fails', () => {
    const api = makeApiMock();
    api.getAllDeliveries.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 403, error: { message: 'Accès refusé' } }))
    );
    const auth = {
      session: signal(makeSession('ADMIN', ADMIN_ID)),
      hasAnyRole: vi.fn((roles: UserRole[]) => roles.includes('ADMIN')),
    };

    TestBed.configureTestingModule({
      imports: [AdminDeliveryManagement],
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: DeliveryApiService, useValue: api },
      ],
    });

    const fixture = TestBed.createComponent(AdminDeliveryManagement);
    fixture.detectChanges();
    expect(fixture.componentInstance.listError()).toBe('Accès refusé');
  });

  it('ClientDeliveryTracking loads own list, blocks foreign delivery, and confirms reception only when IN_TRANSIT', () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    const ownInTransit = makeDelivery({
      status: 'IN_TRANSIT',
      clientId: CLIENT_ID,
      transporterId: TRANSPORTER_ID,
    });
    const foreign = makeDelivery({ clientId: OTHER_CLIENT_ID, status: 'IN_TRANSIT' });
    const delivered = makeDelivery({
      status: 'DELIVERED',
      clientId: CLIENT_ID,
      transporterId: TRANSPORTER_ID,
      deliveredAt: '2026-12-20T15:00:00',
    });

    const api = makeApiMock();
    api.getDeliveriesByClientId.mockReturnValue(of([ownInTransit, foreign]));
    api.getDeliveryById.mockReturnValue(of(delivered));
    api.confirmReception.mockReturnValue(of(delivered));

    const auth = {
      session: signal(makeSession('CLIENT', CLIENT_ID)),
    };

    TestBed.configureTestingModule({
      imports: [ClientDeliveryTracking],
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: DeliveryApiService, useValue: api },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap({}) } } },
      ],
    });

    const fixture = TestBed.createComponent(ClientDeliveryTracking);
    const component = fixture.componentInstance;
    fixture.detectChanges();

    // Only own delivery is retained
    expect(api.getDeliveriesByClientId).toHaveBeenCalledWith(CLIENT_ID);
    expect(component.deliveries().length).toBe(1);

    component.selectDeliveryFromList(ownInTransit);
    expect(component.canConfirmReception()).toBe(true);

    component.confirmDeliveryReception();
    expect(api.confirmReception).toHaveBeenCalledWith(ownInTransit.id);
    expect(component.delivery()?.status).toBe('DELIVERED');
    expect(component.canConfirmReception()).toBe(false);
    expect(component.confirmSuccess()).toContain('Réception confirmée');

    // Foreign search result must be rejected silently with neutral error
    api.getDeliveryByOrderId.mockReturnValue(of(foreign));
    component.onSearch(ORDER_ID);
    expect(component.delivery()).toBeNull();
    expect(component.searchError()).toContain('Aucune livraison accessible');
  });

  it('TransporterDashboard loads assigned deliveries + active count, forbids CANCELLED, and requires failureReason', () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    const assigned = makeDelivery({ status: 'ASSIGNED', transporterId: TRANSPORTER_ID });
    const other = makeDelivery({
      id: '99b1d0e3-ad40-46e3-b3b9-c78d40a4e155',
      status: 'IN_TRANSIT',
      transporterId: OTHER_TRANSPORTER_ID,
    });
    const inTransit = makeDelivery({ status: 'IN_TRANSIT', transporterId: TRANSPORTER_ID });

    const api = makeApiMock();
    api.countActiveDeliveriesByTransporter.mockReturnValue(of(2));
    api.getDeliveriesByTransporterId.mockReturnValue(of([assigned, other]));
    api.updateDeliveryStatus.mockReturnValue(of(inTransit));
    api.getDeliveryById.mockReturnValue(of(inTransit));

    const auth = {
      session: signal(makeSession('TRANSPORTEUR', TRANSPORTER_ID)),
      currentRole: signal<UserRole | null>('TRANSPORTEUR'),
    };

    TestBed.configureTestingModule({
      imports: [TransporterDashboard],
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: DeliveryApiService, useValue: api },
      ],
    });

    const fixture = TestBed.createComponent(TransporterDashboard);
    const component = fixture.componentInstance;
    fixture.detectChanges();

    expect(api.countActiveDeliveriesByTransporter).toHaveBeenCalledWith(TRANSPORTER_ID);
    expect(api.getDeliveriesByTransporterId).toHaveBeenCalledWith(TRANSPORTER_ID);
    expect(component.activeCount()).toBe(2);
    expect(component.deliveries().length).toBe(1);

    component.selectDeliveryFromList(assigned);
    expect(component.availableTransitions()).toEqual(['PICKED_UP']);
    expect(component.availableTransitions()).not.toContain('CANCELLED');

    // IN_TRANSIT enables FAILED with mandatory failureReason
    component.selectDeliveryFromList(inTransit);
    expect(component.canMarkFailed()).toBe(true);
    component.triggerStatusTransition('FAILED');
    expect(component.showFailureForm()).toBe(true);

    component.failureForm.patchValue({ failureReason: '   ' });
    component.submitFailureStatus();
    expect(api.updateDeliveryStatus).not.toHaveBeenCalled();

    component.failureForm.patchValue({ failureReason: 'Client absent' });
    component.submitFailureStatus();
    expect(api.updateDeliveryStatus).toHaveBeenCalledWith(inTransit.id, {
      status: 'FAILED',
      failureReason: 'Client absent',
    });
  });

  it('DeliveryTrackingTimeline renders null updatedBy safely as initial system event', () => {
    const events: TrackingEventResponse[] = [
      {
        id: '1',
        status: 'PENDING',
        eventDate: '2026-12-20T10:00:00',
        description: 'Livraison créée',
        updatedBy: null,
      },
      {
        id: '2',
        status: 'ASSIGNED',
        eventDate: '2026-12-20T11:00:00',
        description: 'Transporteur affecté',
        updatedBy: ADMIN_ID,
      },
    ];

    TestBed.configureTestingModule({
      imports: [DeliveryTrackingTimeline],
    });

    const fixture = TestBed.createComponent(DeliveryTrackingTimeline);
    fixture.componentRef.setInput('events', events);
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Système (création initiale)');
    expect(text).toContain(ADMIN_ID);
  });
});
