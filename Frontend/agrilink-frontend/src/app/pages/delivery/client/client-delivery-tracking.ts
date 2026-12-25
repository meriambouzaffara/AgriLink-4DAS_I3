import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute } from '@angular/router';
import { catchError, forkJoin, of } from 'rxjs';
import { AuthService } from '../../../services/auth.service';
import { DeliveryApiService } from '../../../services/delivery-api.service';
import {
  DeliveryResponse,
  TrackingEventResponse,
} from '../../../models/delivery.model';
import {
  formatDeliveryDateTime,
  isValidUuid,
} from '../../../components/delivery/delivery-labels';
import { DeliveryStatusBadge } from '../../../components/delivery/delivery-status-badge/delivery-status-badge';
import { DeliveryDetails } from '../../../components/delivery/delivery-details/delivery-details';
import { DeliveryTrackingTimeline } from '../../../components/delivery/delivery-tracking-timeline/delivery-tracking-timeline';
import { DeliverySearchForm } from '../../../components/delivery/delivery-search-form/delivery-search-form';
import { DeliveryFeedback } from '../../../components/delivery/delivery-feedback/delivery-feedback';

const NEUTRAL_ACCESS_MESSAGE =
  "Aucune livraison accessible n'a été trouvée pour cette commande avec votre compte.";

@Component({
  selector: 'app-client-delivery-tracking',
  standalone: true,
  imports: [
    CommonModule,
    DeliveryStatusBadge,
    DeliveryDetails,
    DeliveryTrackingTimeline,
    DeliverySearchForm,
    DeliveryFeedback,
  ],
  templateUrl: './client-delivery-tracking.html',
  styleUrls: [
    '../../../components/delivery/delivery-shared.css',
    './client-delivery-tracking.css',
  ],
})
export class ClientDeliveryTracking implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly authService = inject(AuthService);
  private readonly deliveryApi = inject(DeliveryApiService);

  // Identité du client connecté (UUID Keycloak uniquement, jamais l'ID numérique MS1)
  readonly session = this.authService.session;
  readonly clientUuid = computed<string | null>(() => {
    const keycloakId = this.session()?.keycloakId;
    return isValidUuid(keycloakId) ? keycloakId!.trim() : null;
  });
  readonly clientName = computed<string>(() => {
    const s = this.session();
    return s?.fullName || s?.username || 'Client AgriLink';
  });

  // Liste des livraisons du client authentifié
  readonly deliveries = signal<DeliveryResponse[]>([]);
  readonly listLoading = signal<boolean>(false);
  readonly listError = signal<string | null>(null);

  // Recherche par UUID de commande
  readonly initialOrderId = signal<string>('');
  readonly lastSearchedOrderId = signal<string | null>(null);
  readonly hasSearched = signal<boolean>(false);
  readonly searchLoading = signal<boolean>(false);
  readonly searchError = signal<string | null>(null);
  readonly delivery = signal<DeliveryResponse | null>(null);

  // Historique de suivi
  readonly trackingEvents = signal<TrackingEventResponse[]>([]);
  readonly trackingLoading = signal<boolean>(false);
  readonly trackingError = signal<string | null>(null);

  // Confirmation de réception client (IN_TRANSIT -> DELIVERED)
  readonly confirming = signal<boolean>(false);
  readonly confirmError = signal<string | null>(null);
  readonly confirmSuccess = signal<string | null>(null);

  readonly canConfirmReception = computed<boolean>(() => {
    const current = this.delivery();
    const uuid = this.clientUuid();
    return (
      !!current &&
      !!uuid &&
      current.status === 'IN_TRANSIT' &&
      this.isOwnedByClient(current, uuid)
    );
  });

  readonly formatDate = formatDeliveryDateTime;

  ngOnInit(): void {
    const uuid = this.clientUuid();
    if (!uuid) {
      return;
    }

    this.loadClientDeliveries();

    const orderIdParam = this.route.snapshot.queryParamMap.get('orderId');
    if (orderIdParam && isValidUuid(orderIdParam)) {
      const normalized = orderIdParam.trim();
      this.initialOrderId.set(normalized);
      this.onSearch(normalized);
    }
  }

  loadClientDeliveries(): void {
    const uuid = this.clientUuid();
    if (!uuid) {
      this.listError.set(
        'Session client invalide : identifiant Keycloak (UUID) introuvable. Veuillez vous reconnecter.'
      );
      return;
    }

    this.listLoading.set(true);
    this.listError.set(null);

    this.deliveryApi.getDeliveriesByClientId(uuid).subscribe({
      next: (items) => {
        const ownedItems = (Array.isArray(items) ? items : []).filter((item) =>
          this.isOwnedByClient(item, uuid)
        );
        this.deliveries.set(ownedItems);
        this.listLoading.set(false);
      },
      error: (err) => {
        this.listLoading.set(false);
        this.listError.set(
          this.deliveryApi.formatErrorMessage(
            err,
            'Impossible de récupérer la liste de vos livraisons.'
          )
        );
      },
    });
  }

  selectDeliveryFromList(item: DeliveryResponse): void {
    const uuid = this.clientUuid();
    if (!uuid || !this.isOwnedByClient(item, uuid)) {
      this.clearDisplayedDelivery();
      this.searchError.set(NEUTRAL_ACCESS_MESSAGE);
      return;
    }
    this.hasSearched.set(true);
    this.lastSearchedOrderId.set(item.orderId);
    this.searchError.set(null);
    this.confirmError.set(null);
    this.confirmSuccess.set(null);
    this.delivery.set(item);
    this.loadTracking(item.id);
  }

  onSearch(orderId: string): void {
    const clientUuid = this.clientUuid();
    if (!clientUuid) {
      this.clearDisplayedDelivery();
      this.searchError.set(
        'Session client invalide : identifiant Keycloak (UUID) introuvable. Veuillez vous reconnecter.'
      );
      return;
    }

    const normalizedOrderId = orderId.trim();
    if (!isValidUuid(normalizedOrderId)) {
      this.clearDisplayedDelivery();
      this.searchError.set("L'identifiant de commande saisi n'est pas un UUID valide.");
      return;
    }

    this.hasSearched.set(true);
    this.lastSearchedOrderId.set(normalizedOrderId);
    this.confirmError.set(null);
    this.confirmSuccess.set(null);
    this.fetchAndVerifyDelivery(normalizedOrderId);
  }

  refreshDelivery(): void {
    const current = this.delivery();
    const orderId = this.lastSearchedOrderId();
    if ((!current && !orderId) || this.searchLoading() || !this.clientUuid()) {
      return;
    }
    if (orderId) {
      this.fetchAndVerifyDelivery(orderId);
    } else if (current) {
      this.refreshAfterAction(current.id);
    }
  }

  clearSearch(): void {
    this.hasSearched.set(false);
    this.lastSearchedOrderId.set(null);
    this.initialOrderId.set('');
    this.searchError.set(null);
    this.confirmError.set(null);
    this.confirmSuccess.set(null);
    this.clearDisplayedDelivery();
  }

  confirmDeliveryReception(): void {
    const current = this.delivery();
    if (!current || !this.canConfirmReception() || this.confirming()) {
      return;
    }

    const confirmed = window.confirm(
      `Confirmez-vous avoir bien reçu la livraison de la commande ${current.orderId} ? Cette action passera définitivement la livraison au statut « Livrée ».`
    );
    if (!confirmed) {
      return;
    }

    this.confirming.set(true);
    this.confirmError.set(null);
    this.confirmSuccess.set(null);

    this.deliveryApi.confirmReception(current.id).subscribe({
      next: (updated) => {
        this.loadClientDeliveries();
        this.refreshAfterAction(updated.id, () => {
          this.confirming.set(false);
          this.confirmSuccess.set(
            'Réception confirmée avec succès. Votre livraison est désormais au statut « Livrée ».'
          );
        });
      },
      error: (err) => {
        this.confirming.set(false);
        this.confirmError.set(this.deliveryApi.formatErrorMessage(err));
      },
    });
  }

  private fetchAndVerifyDelivery(orderId: string): void {
    this.clearDisplayedDelivery();
    this.searchLoading.set(true);
    this.searchError.set(null);

    this.deliveryApi.getDeliveryByOrderId(orderId).subscribe({
      next: (found) => {
        const currentClientUuid = this.clientUuid();
        if (!currentClientUuid || !this.isOwnedByClient(found, currentClientUuid)) {
          this.clearDisplayedDelivery();
          this.searchLoading.set(false);
          this.searchError.set(NEUTRAL_ACCESS_MESSAGE);
          return;
        }

        this.delivery.set(found);
        this.searchLoading.set(false);
        this.loadTracking(found.id);
      },
      error: (err) => {
        this.clearDisplayedDelivery();
        this.searchLoading.set(false);
        this.searchError.set(this.deliveryApi.formatErrorMessage(err));
      },
    });
  }

  private refreshAfterAction(deliveryId: string, onComplete?: () => void): void {
    this.trackingLoading.set(true);
    this.trackingError.set(null);

    forkJoin({
      delivery: this.deliveryApi.getDeliveryById(deliveryId).pipe(
        catchError((err) => {
          this.searchError.set(
            this.deliveryApi.formatErrorMessage(
              err,
              'Impossible de recharger les détails de votre livraison.'
            )
          );
          return of(null);
        })
      ),
      tracking: this.deliveryApi.getDeliveryTracking(deliveryId).pipe(
        catchError((err) => {
          this.trackingError.set(
            this.deliveryApi.formatErrorMessage(
              err,
              "Impossible de recharger l'historique de suivi de cette livraison."
            )
          );
          return of(null);
        })
      ),
    }).subscribe({
      next: ({ delivery, tracking }) => {
        const currentUuid = this.clientUuid();
        if (delivery !== null && currentUuid && this.isOwnedByClient(delivery, currentUuid)) {
          this.delivery.set(delivery);
        }
        if (tracking !== null) {
          this.trackingEvents.set(tracking);
        }
        this.trackingLoading.set(false);
        onComplete?.();
      },
      error: () => {
        this.trackingLoading.set(false);
        onComplete?.();
      },
    });
  }

  private loadTracking(deliveryId: string): void {
    this.trackingLoading.set(true);
    this.trackingError.set(null);
    this.trackingEvents.set([]);

    this.deliveryApi.getDeliveryTracking(deliveryId).subscribe({
      next: (events) => {
        this.trackingEvents.set(events);
        this.trackingLoading.set(false);
      },
      error: (err) => {
        this.trackingEvents.set([]);
        this.trackingLoading.set(false);
        this.trackingError.set(
          this.deliveryApi.formatErrorMessage(
            err,
            "Impossible de charger l'historique de suivi de cette livraison."
          )
        );
      },
    });
  }

  private isOwnedByClient(delivery: DeliveryResponse, clientUuid: string): boolean {
    return (
      typeof delivery.clientId === 'string' &&
      delivery.clientId.trim().toLowerCase() === clientUuid.trim().toLowerCase()
    );
  }

  private clearDisplayedDelivery(): void {
    this.delivery.set(null);
    this.trackingEvents.set([]);
    this.trackingLoading.set(false);
    this.trackingError.set(null);
  }
}
