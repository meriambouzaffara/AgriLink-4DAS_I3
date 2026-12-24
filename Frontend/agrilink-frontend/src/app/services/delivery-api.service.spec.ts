import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { DeliveryApiService } from './delivery-api.service';
import {
  AssignTransporterRequest,
  CreateDeliveryRequest,
  DeliveryResponse,
  TrackingEventResponse,
  UpdateDeliveryStatusRequest,
} from '../models/delivery.model';

describe('DeliveryApiService', () => {
  let service: DeliveryApiService;
  let httpMock: HttpTestingController;

  const deliveryId = '76b1d0e3-ad40-46e3-b3b9-c78d40a4e155';
  const orderId = '11111111-2222-3333-4444-555555555555';
  const clientId = 'aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee';
  const transporterId = 'e4427809-d82a-4b0b-bb95-878c62c40ae5';

  const sampleDelivery: DeliveryResponse = {
    id: deliveryId,
    orderId,
    clientId,
    transporterId: null,
    deliveryAddress: '15 Avenue Habib Bourguiba, Tunis',
    expectedDeliveryDate: '2026-12-25T14:00:00',
    status: 'PENDING',
    createdAt: '2026-12-19T10:00:00',
    updatedAt: '2026-12-19T10:00:00',
    deliveredAt: null,
    failureReason: null,
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(DeliveryApiService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should create a delivery via POST /api/ms4/deliveries', () => {
    const request: CreateDeliveryRequest = {
      orderId,
      clientId,
      deliveryAddress: '15 Avenue Habib Bourguiba, Tunis',
      expectedDeliveryDate: '2026-12-25T14:00:00',
    };
    let result: DeliveryResponse | undefined;

    service.createDelivery(request).subscribe((res) => {
      result = res;
    });

    const req = httpMock.expectOne('/api/ms4/deliveries');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual(request);
    req.flush(sampleDelivery);

    expect(result).toEqual(sampleDelivery);
  });

  it('should assign a transporter via PATCH /api/ms4/deliveries/{id}/assign', () => {
    const request: AssignTransporterRequest = { transporterId };
    const assigned: DeliveryResponse = {
      ...sampleDelivery,
      transporterId,
      status: 'ASSIGNED',
    };
    let result: DeliveryResponse | undefined;

    service.assignTransporter(deliveryId, request).subscribe((res) => {
      result = res;
    });

    const req = httpMock.expectOne(`/api/ms4/deliveries/${deliveryId}/assign`);
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual(request);
    req.flush(assigned);

    expect(result).toEqual(assigned);
  });

  it('should update delivery status via PATCH /api/ms4/deliveries/{id}/status', () => {
    const request: UpdateDeliveryStatusRequest = {
      status: 'FAILED',
      failureReason: 'Client absent lors du passage',
    };
    const failed: DeliveryResponse = {
      ...sampleDelivery,
      transporterId,
      status: 'FAILED',
      failureReason: 'Client absent lors du passage',
    };
    let result: DeliveryResponse | undefined;

    service.updateDeliveryStatus(deliveryId, request).subscribe((res) => {
      result = res;
    });

    const req = httpMock.expectOne(`/api/ms4/deliveries/${deliveryId}/status`);
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual(request);
    req.flush(failed);

    expect(result).toEqual(failed);
  });

  it('should get a delivery by UUID via GET /api/ms4/deliveries/{id}', () => {
    let result: DeliveryResponse | undefined;

    service.getDeliveryById(deliveryId).subscribe((res) => {
      result = res;
    });

    const req = httpMock.expectOne(`/api/ms4/deliveries/${deliveryId}`);
    expect(req.request.method).toBe('GET');
    req.flush(sampleDelivery);

    expect(result).toEqual(sampleDelivery);
  });

  it('should get a delivery by order UUID via GET /api/ms4/deliveries/order/{orderId}', () => {
    let result: DeliveryResponse | undefined;

    service.getDeliveryByOrderId(orderId).subscribe((res) => {
      result = res;
    });

    const req = httpMock.expectOne(`/api/ms4/deliveries/order/${orderId}`);
    expect(req.request.method).toBe('GET');
    req.flush(sampleDelivery);

    expect(result).toEqual(sampleDelivery);
  });

  it('should get tracking history via GET /api/ms4/deliveries/{id}/tracking', () => {
    const events: TrackingEventResponse[] = [
      {
        id: '22222222-3333-4444-5555-666666666666',
        status: 'PENDING',
        eventDate: '2026-12-19T10:00:00',
        description: "Livraison créée et en attente d'affectation d'un transporteur",
        updatedBy: null,
      },
      {
        id: '33333333-4444-5555-6666-777777777777',
        status: 'ASSIGNED',
        eventDate: '2026-12-19T10:15:00',
        description: 'Transporteur affecté à la livraison',
        updatedBy: transporterId,
      },
    ];
    let result: TrackingEventResponse[] | undefined;

    service.getDeliveryTracking(deliveryId).subscribe((res) => {
      result = res;
    });

    const req = httpMock.expectOne(`/api/ms4/deliveries/${deliveryId}/tracking`);
    expect(req.request.method).toBe('GET');
    req.flush(events);

    expect(result).toEqual(events);
  });

  it('should get active delivery count via GET /api/ms4/deliveries/transporter/{transporterId}/active-count', () => {
    let result: number | undefined;

    service.countActiveDeliveriesByTransporter(transporterId).subscribe((count) => {
      result = count;
    });

    const req = httpMock.expectOne(
      `/api/ms4/deliveries/transporter/${transporterId}/active-count`
    );
    expect(req.request.method).toBe('GET');
    req.flush(2);

    expect(result).toBe(2);
  });

  it('should propagate HTTP 404 and format French error message preserving backend message', () => {
    let capturedError: HttpErrorResponse | undefined;

    service.getDeliveryById(deliveryId).subscribe({
      error: (err: HttpErrorResponse) => {
        capturedError = err;
      },
    });

    const req = httpMock.expectOne(`/api/ms4/deliveries/${deliveryId}`);
    req.flush(
      {
        status: 404,
        error: 'Not Found',
        message: `Livraison introuvable avec l'identifiant : ${deliveryId}`,
      },
      { status: 404, statusText: 'Not Found' }
    );

    expect(capturedError?.status).toBe(404);
    expect(service.formatErrorMessage(capturedError)).toBe(
      `Livraison introuvable avec l'identifiant : ${deliveryId}`
    );
  });

  it('should format HTTP 400 validation errors with validationErrors details', () => {
    let capturedError: HttpErrorResponse | undefined;

    service
      .createDelivery({
        orderId,
        clientId,
        deliveryAddress: '',
        expectedDeliveryDate: '2026-12-25T14:00:00',
      })
      .subscribe({
        error: (err: HttpErrorResponse) => {
          capturedError = err;
        },
      });

    const req = httpMock.expectOne('/api/ms4/deliveries');
    req.flush(
      {
        status: 400,
        error: 'Bad Request',
        message: 'Erreurs de validation sur les données envoyées',
        validationErrors: {
          deliveryAddress: "L'adresse de livraison est obligatoire",
        },
      },
      { status: 400, statusText: 'Bad Request' }
    );

    expect(capturedError?.status).toBe(400);
    expect(service.formatErrorMessage(capturedError)).toBe(
      "Erreurs de validation sur les données envoyées (deliveryAddress: L'adresse de livraison est obligatoire)"
    );
  });

  it('should format HTTP 0, 401, 403, 409, and 500 error responses clearly in French', () => {
    const networkErr = new HttpErrorResponse({ status: 0, statusText: 'Unknown Error' });
    const unauthErr = new HttpErrorResponse({ status: 401, statusText: 'Unauthorized' });
    const forbiddenErr = new HttpErrorResponse({ status: 403, statusText: 'Forbidden' });
    const conflictErr = new HttpErrorResponse({
      status: 409,
      statusText: 'Conflict',
      error: { message: 'Une livraison existe déjà pour la commande' },
    });
    const serverErr = new HttpErrorResponse({ status: 500, statusText: 'Internal Server Error' });

    expect(service.formatErrorMessage(networkErr)).toContain('API Gateway');
    expect(service.formatErrorMessage(unauthErr)).toContain('authentifi');
    expect(service.formatErrorMessage(forbiddenErr)).toContain('Accès refusé');
    expect(service.formatErrorMessage(conflictErr)).toBe(
      'Une livraison existe déjà pour la commande'
    );
    expect(service.formatErrorMessage(serverErr)).toContain('Erreur interne');
  });

  it('should propagate HTTP 409 via HttpTestingController on transporter assignment conflict', () => {
    let capturedError: HttpErrorResponse | undefined;

    service.assignTransporter(deliveryId, { transporterId }).subscribe({
      error: (err: HttpErrorResponse) => {
        capturedError = err;
      },
    });

    const req = httpMock.expectOne(`/api/ms4/deliveries/${deliveryId}/assign`);
    expect(req.request.method).toBe('PATCH');
    req.flush(
      {
        status: 409,
        error: 'Conflict',
        message: "Impossible d'affecter un transporteur : la livraison est actuellement au statut ASSIGNED",
      },
      { status: 409, statusText: 'Conflict' }
    );

    expect(capturedError?.status).toBe(409);
    expect(service.formatErrorMessage(capturedError)).toBe(
      "Impossible d'affecter un transporteur : la livraison est actuellement au statut ASSIGNED"
    );
  });

  it('should propagate HTTP 400 via HttpTestingController on invalid status transition', () => {
    let capturedError: HttpErrorResponse | undefined;

    service.updateDeliveryStatus(deliveryId, { status: 'DELIVERED' }).subscribe({
      error: (err: HttpErrorResponse) => {
        capturedError = err;
      },
    });

    const req = httpMock.expectOne(`/api/ms4/deliveries/${deliveryId}/status`);
    expect(req.request.method).toBe('PATCH');
    req.flush(
      {
        status: 400,
        error: 'Bad Request',
        message: 'Transition de statut non autorisée : PENDING -> DELIVERED',
      },
      { status: 400, statusText: 'Bad Request' }
    );

    expect(capturedError?.status).toBe(400);
    expect(service.formatErrorMessage(capturedError)).toBe(
      'Transition de statut non autorisée : PENDING -> DELIVERED'
    );
  });

  it('should trim whitespace around UUID path parameters', () => {
    service.getDeliveryById(`  ${deliveryId}  `).subscribe();
    const byIdReq = httpMock.expectOne(`/api/ms4/deliveries/${deliveryId}`);
    expect(byIdReq.request.method).toBe('GET');
    byIdReq.flush(sampleDelivery);

    service.getDeliveryByOrderId(`\t${orderId}\n`).subscribe();
    const byOrderReq = httpMock.expectOne(`/api/ms4/deliveries/order/${orderId}`);
    expect(byOrderReq.request.method).toBe('GET');
    byOrderReq.flush(sampleDelivery);

    service.countActiveDeliveriesByTransporter(` ${transporterId} `).subscribe();
    const countReq = httpMock.expectOne(
      `/api/ms4/deliveries/transporter/${transporterId}/active-count`
    );
    expect(countReq.request.method).toBe('GET');
    countReq.flush(1);
  });

  it('should return French fallback message for non-HTTP errors', () => {
    expect(service.formatErrorMessage(new Error('boom'))).toBe(
      'Une erreur est survenue lors de la communication avec le service de livraison (MS4).'
    );
    expect(service.formatErrorMessage('unexpected', 'Message personnalisé')).toBe(
      'Message personnalisé'
    );
  });

  it('should list all deliveries via GET /api/ms4/deliveries (including empty list)', () => {
    let result: DeliveryResponse[] | undefined;

    service.getAllDeliveries().subscribe((items) => {
      result = items;
    });

    const req = httpMock.expectOne('/api/ms4/deliveries');
    expect(req.request.method).toBe('GET');
    req.flush([sampleDelivery]);
    expect(result).toEqual([sampleDelivery]);

    service.getAllDeliveries().subscribe((items) => {
      result = items;
    });
    const emptyReq = httpMock.expectOne('/api/ms4/deliveries');
    emptyReq.flush([]);
    expect(result).toEqual([]);
  });

  it('should list client deliveries via GET /api/ms4/deliveries/client/{clientId}', () => {
    let result: DeliveryResponse[] | undefined;

    service.getDeliveriesByClientId(` ${clientId} `).subscribe((items) => {
      result = items;
    });

    const req = httpMock.expectOne(`/api/ms4/deliveries/client/${clientId}`);
    expect(req.request.method).toBe('GET');
    req.flush([sampleDelivery]);
    expect(result).toEqual([sampleDelivery]);
  });

  it('should list transporter deliveries via GET /api/ms4/deliveries/transporter/{transporterId}', () => {
    const assigned: DeliveryResponse = { ...sampleDelivery, transporterId, status: 'ASSIGNED' };
    let result: DeliveryResponse[] | undefined;

    service.getDeliveriesByTransporterId(` ${transporterId} `).subscribe((items) => {
      result = items;
    });

    const req = httpMock.expectOne(`/api/ms4/deliveries/transporter/${transporterId}`);
    expect(req.request.method).toBe('GET');
    req.flush([assigned]);
    expect(result).toEqual([assigned]);
  });

  it('should update delivery info via PATCH /api/ms4/deliveries/{id}', () => {
    const payload = {
      deliveryAddress: 'Nouvelle adresse, Sfax',
      expectedDeliveryDate: '2026-12-28T10:00:00',
    };
    const updated: DeliveryResponse = { ...sampleDelivery, ...payload };
    let result: DeliveryResponse | undefined;

    service.updateDeliveryInfo(deliveryId, payload).subscribe((res) => {
      result = res;
    });

    const req = httpMock.expectOne(`/api/ms4/deliveries/${deliveryId}`);
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual(payload);
    req.flush(updated);
    expect(result).toEqual(updated);
  });

  it('should confirm client reception via PATCH /api/ms4/deliveries/{id}/confirm-reception', () => {
    const delivered: DeliveryResponse = {
      ...sampleDelivery,
      status: 'DELIVERED',
      deliveredAt: '2026-12-20T15:00:00',
    };
    let result: DeliveryResponse | undefined;

    service.confirmReception(deliveryId).subscribe((res) => {
      result = res;
    });

    const req = httpMock.expectOne(`/api/ms4/deliveries/${deliveryId}/confirm-reception`);
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({});
    req.flush(delivered);
    expect(result).toEqual(delivered);
  });

  it('should format HTTP 405, 409 invalid transition, and 503 MS1 unavailable messages', () => {
    const methodErr = new HttpErrorResponse({ status: 405, statusText: 'Method Not Allowed' });
    const unavailableErr = new HttpErrorResponse({
      status: 503,
      statusText: 'Service Unavailable',
    });

    expect(service.formatErrorMessage(methodErr)).toContain('non autorisée');
    expect(service.formatErrorMessage(unavailableErr)).toContain('MS1');

    let capturedError: HttpErrorResponse | undefined;
    service.updateDeliveryStatus(deliveryId, { status: 'ASSIGNED' }).subscribe({
      error: (err: HttpErrorResponse) => {
        capturedError = err;
      },
    });
    const req = httpMock.expectOne(`/api/ms4/deliveries/${deliveryId}/status`);
    req.flush(
      {
        status: 409,
        error: 'Conflict',
        message: 'Transition de statut non autorisée : PENDING -> ASSIGNED',
      },
      { status: 409, statusText: 'Conflict' }
    );
    expect(capturedError?.status).toBe(409);
    expect(service.formatErrorMessage(capturedError)).toBe(
      'Transition de statut non autorisée : PENDING -> ASSIGNED'
    );
  });
});
