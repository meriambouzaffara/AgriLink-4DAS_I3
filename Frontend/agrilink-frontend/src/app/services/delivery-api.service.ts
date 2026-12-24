import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable } from 'rxjs';
import { DELIVERY_API_CONFIG } from '../config/delivery-api.config';
import {
  ApiErrorResponse,
  AssignTransporterRequest,
  CreateDeliveryRequest,
  DeliveryResponse,
  TrackingEventResponse,
  UpdateDeliveryInfoRequest,
  UpdateDeliveryStatusRequest,
} from '../models/delivery.model';

@Injectable({
  providedIn: 'root',
})
export class DeliveryApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = DELIVERY_API_CONFIG.baseUrl;

  createDelivery(request: CreateDeliveryRequest): Observable<DeliveryResponse> {
    return this.http.post<DeliveryResponse>(this.baseUrl, request);
  }

  getAllDeliveries(): Observable<DeliveryResponse[]> {
    return this.http.get<DeliveryResponse[]>(this.baseUrl);
  }

  getDeliveriesByClientId(clientId: string): Observable<DeliveryResponse[]> {
    return this.http.get<DeliveryResponse[]>(
      `${this.baseUrl}/client/${encodeURIComponent(clientId.trim())}`
    );
  }

  getDeliveriesByTransporterId(transporterId: string): Observable<DeliveryResponse[]> {
    return this.http.get<DeliveryResponse[]>(
      `${this.baseUrl}/transporter/${encodeURIComponent(transporterId.trim())}`
    );
  }

  updateDeliveryInfo(
    deliveryId: string,
    request: UpdateDeliveryInfoRequest
  ): Observable<DeliveryResponse> {
    return this.http.patch<DeliveryResponse>(
      `${this.baseUrl}/${encodeURIComponent(deliveryId.trim())}`,
      request
    );
  }

  assignTransporter(
    deliveryId: string,
    request: AssignTransporterRequest
  ): Observable<DeliveryResponse> {
    return this.http.patch<DeliveryResponse>(
      `${this.baseUrl}/${encodeURIComponent(deliveryId.trim())}/assign`,
      request
    );
  }

  updateDeliveryStatus(
    deliveryId: string,
    request: UpdateDeliveryStatusRequest
  ): Observable<DeliveryResponse> {
    return this.http.patch<DeliveryResponse>(
      `${this.baseUrl}/${encodeURIComponent(deliveryId.trim())}/status`,
      request
    );
  }

  confirmReception(deliveryId: string): Observable<DeliveryResponse> {
    return this.http.patch<DeliveryResponse>(
      `${this.baseUrl}/${encodeURIComponent(deliveryId.trim())}/confirm-reception`,
      {}
    );
  }

  getDeliveryById(deliveryId: string): Observable<DeliveryResponse> {
    return this.http.get<DeliveryResponse>(
      `${this.baseUrl}/${encodeURIComponent(deliveryId.trim())}`
    );
  }

  getDeliveryByOrderId(orderId: string): Observable<DeliveryResponse> {
    return this.http.get<DeliveryResponse>(
      `${this.baseUrl}/order/${encodeURIComponent(orderId.trim())}`
    );
  }

  getDeliveryTracking(deliveryId: string): Observable<TrackingEventResponse[]> {
    return this.http.get<TrackingEventResponse[]>(
      `${this.baseUrl}/${encodeURIComponent(deliveryId.trim())}/tracking`
    );
  }

  countActiveDeliveriesByTransporter(transporterId: string): Observable<number> {
    return this.http.get<number>(
      `${this.baseUrl}/transporter/${encodeURIComponent(transporterId.trim())}/active-count`
    );
  }

  formatErrorMessage(
    err: unknown,
    fallback = 'Une erreur est survenue lors de la communication avec le service de livraison (MS4).'
  ): string {
    if (!(err instanceof HttpErrorResponse)) {
      return fallback;
    }

    const apiError =
      typeof err.error === 'object' && err.error !== null
        ? (err.error as Partial<ApiErrorResponse> & { detail?: unknown })
        : null;

    const backendMessage =
      apiError && typeof apiError.message === 'string' && apiError.message.trim()
        ? apiError.message.trim()
        : apiError && typeof apiError.detail === 'string' && apiError.detail.trim()
          ? apiError.detail.trim()
          : typeof err.error === 'string' && err.error.trim()
            ? err.error.trim()
            : '';

    const validationSummary = this.formatValidationErrors(apiError?.validationErrors);
    const detailedBadRequest =
      validationSummary && backendMessage
        ? `${backendMessage} (${validationSummary})`
        : validationSummary || backendMessage;

    switch (err.status) {
      case 0:
        return "Impossible de joindre l'API Gateway (port 9000) ou le service de livraison MS4 (port 8084).";
      case 400:
        return (
          detailedBadRequest ||
          'Requête invalide : vérifiez les identifiants UUID, les champs saisis ou la transition demandée.'
        );
      case 401:
        return (
          backendMessage ||
          'Session expirée ou non authentifiée pour accéder au service de livraison (MS4).'
        );
      case 403:
        return (
          backendMessage ||
          "Accès refusé : vous n'avez pas les autorisations nécessaires pour cette opération de livraison."
        );
      case 404:
        return backendMessage || 'Livraison introuvable pour cet identifiant.';
      case 405:
        return backendMessage || 'Méthode HTTP non autorisée pour cet endpoint de livraison.';
      case 409:
        return (
          backendMessage ||
          'Conflit métier : une livraison existe déjà pour cette commande ou cette opération est impossible dans cet état.'
        );
      case 500:
        return (
          backendMessage ||
          'Erreur interne du service de livraison (MS4). Veuillez réessayer plus tard.'
        );
      case 503:
        return (
          backendMessage ||
          'Le service utilisateur (MS1) est temporairement indisponible pour valider cette opération.'
        );
      default:
        return backendMessage || fallback;
    }
  }

  private formatValidationErrors(validationErrors?: Record<string, string>): string {
    if (!validationErrors || typeof validationErrors !== 'object') {
      return '';
    }
    const entries = Object.entries(validationErrors).filter(
      ([field, msg]) => field.trim().length > 0 && typeof msg === 'string' && msg.trim().length > 0
    );
    return entries.map(([field, msg]) => `${field}: ${msg.trim()}`).join(' ; ');
  }
}
