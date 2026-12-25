import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { catchError, forkJoin, of } from 'rxjs';
import { AuthService } from '../../../services/auth.service';
import { DeliveryApiService } from '../../../services/delivery-api.service';
import {
  DeliveryResponse,
  DeliveryStatus,
  TrackingEventResponse,
  UpdateDeliveryStatusRequest,
} from '../../../models/delivery.model';
import {
  TRANSPORTER_STATUS_TRANSITIONS,
  formatDeliveryDateTime,
  getDeliveryStatusLabel,
  isTerminalDeliveryStatus,
  isValidUuid,
} from '../../../components/delivery/delivery-labels';
import { DeliveryStatusBadge } from '../../../components/delivery/delivery-status-badge/delivery-status-badge';
import { DeliveryDetails } from '../../../components/delivery/delivery-details/delivery-details';
import { DeliveryTrackingTimeline } from '../../../components/delivery/delivery-tracking-timeline/delivery-tracking-timeline';
import { DeliverySearchForm } from '../../../components/delivery/delivery-search-form/delivery-search-form';
import { DeliveryFeedback } from '../../../components/delivery/delivery-feedback/delivery-feedback';

export type TransporterSearchMode = 'delivery' | 'order';

@Component({
  selector: 'app-transporter-dashboard',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    DeliveryStatusBadge,
    DeliveryDetails,
    DeliveryTrackingTimeline,
    DeliverySearchForm,
    DeliveryFeedback,
  ],
  templateUrl: './transporter-dashboard.html',
  styleUrls: [
    '../../../components/delivery/delivery-shared.css',
    './transporter-dashboard.css',
  ],
})
export class TransporterDashboard implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly authService = inject(AuthService);
  private readonly deliveryApi = inject(DeliveryApiService);

  // Identité authentifiée (UUID Keycloak uniquement, jamais l'ID numérique MS1)
  readonly session = this.authService.session;
  readonly currentRole = this.authService.currentRole;
  readonly transporterUuid = computed<string | null>(() => {
    const keycloakId = this.session()?.keycloakId;
    return isValidUuid(keycloakId) ? keycloakId!.trim() : null;
  });
  readonly transporterName = computed<string>(() => {
    const s = this.session();
    return s?.fullName || s?.username || 'Transporteur AgriLink';
  });

  // Liste réelle des livraisons affectées au transporteur
  readonly deliveries = signal<DeliveryResponse[]>([]);
  readonly listLoading = signal<boolean>(false);
  readonly listError = signal<string | null>(null);

  // Compteur de livraisons actives (ASSIGNED, PICKED_UP, IN_TRANSIT)
  readonly activeCount = signal<number | null>(null);
  readonly countLoading = signal<boolean>(false);
  readonly countError = signal<string | null>(null);

  // Recherche de livraison par UUID
  readonly searchMode = signal<TransporterSearchMode>('delivery');
  readonly searchLoading = signal<boolean>(false);
  readonly searchError = signal<string | null>(null);
  readonly hasSearched = signal<boolean>(false);
  readonly delivery = signal<DeliveryResponse | null>(null);

  // Historique de suivi
  readonly trackingEvents = signal<TrackingEventResponse[]>([]);
  readonly trackingLoading = signal<boolean>(false);
  readonly trackingError = signal<string | null>(null);

  // Mise à jour de statut
  readonly updatingStatus = signal<boolean>(false);
  readonly actionError = signal<string | null>(null);
  readonly actionSuccess = signal<string | null>(null);
  readonly showFailureForm = signal<boolean>(false);

  readonly failureForm = this.fb.nonNullable.group({
    failureReason: ['', [Validators.required, Validators.maxLength(255)]],
  });

  readonly isTerminalStatus = computed<boolean>(() => {
    const current = this.delivery();
    return current ? isTerminalDeliveryStatus(current.status) : false;
  });

  readonly isAssignedToCurrentTransporter = computed<boolean>(() => {
    const current = this.delivery();
    const uuid = this.transporterUuid();
    return (
      !!current &&
      !!uuid &&
      typeof current.transporterId === 'string' &&
      current.transporterId.trim().toLowerCase() === uuid.toLowerCase()
    );
  });

  readonly availableTransitions = computed<DeliveryStatus[]>(() => {
    const current = this.delivery();
    if (!current || !this.isAssignedToCurrentTransporter()) {
      return [];
    }
    return [...(TRANSPORTER_STATUS_TRANSITIONS[current.status] ?? [])];
  });

  readonly nextProgressionStatus = computed<DeliveryStatus | null>(() => {
    return this.availableTransitions().find((status) => status !== 'FAILED') ?? null;
  });

  readonly canMarkFailed = computed<boolean>(() => {
    return this.availableTransitions().includes('FAILED');
  });

  readonly statusLabel = getDeliveryStatusLabel;
  readonly formatDate = formatDeliveryDateTime;

  ngOnInit(): void {
    if (this.transporterUuid()) {
      this.loadActiveCount();
      this.loadAssignedDeliveries();
    } else {
      this.countError.set(
        "Identifiant Keycloak (UUID) du transporteur indisponible dans la session courante. Veuillez vous reconnecter."
      );
    }
  }

  loadActiveCount(): void {
    const uuid = this.transporterUuid();
    if (!uuid) {
      this.countError.set(
        "Impossible de charger le compteur : UUID Keycloak du transporteur introuvable."
      );
      return;
    }

    this.countLoading.set(true);
    this.countError.set(null);

    this.deliveryApi.countActiveDeliveriesByTransporter(uuid).subscribe({
      next: (count) => {
        this.activeCount.set(count);
        this.countLoading.set(false);
      },
      error: (err) => {
        this.countLoading.set(false);
        this.countError.set(
          this.deliveryApi.formatErrorMessage(
            err,
            'Impossible de récupérer le nombre de livraisons actives.'
          )
        );
      },
    });
  }

  loadAssignedDeliveries(): void {
    const uuid = this.transporterUuid();
    if (!uuid) {
      this.listError.set(
        "Impossible de charger vos livraisons : UUID Keycloak du transporteur introuvable."
      );
      return;
    }

    this.listLoading.set(true);
    this.listError.set(null);

    this.deliveryApi.getDeliveriesByTransporterId(uuid).subscribe({
      next: (items) => {
        const assigned = (Array.isArray(items) ? items : []).filter(
          (item) =>
            typeof item.transporterId === 'string' &&
            item.transporterId.trim().toLowerCase() === uuid.toLowerCase()
        );
        this.deliveries.set(assigned);
        this.listLoading.set(false);
      },
      error: (err) => {
        this.listLoading.set(false);
        this.listError.set(
          this.deliveryApi.formatErrorMessage(
            err,
            'Impossible de récupérer la liste de vos livraisons affectées.'
          )
        );
      },
    });
  }

  selectDeliveryFromList(item: DeliveryResponse): void {
    this.hasSearched.set(true);
    this.searchError.set(null);
    this.actionError.set(null);
    this.actionSuccess.set(null);
    this.trackingError.set(null);
    this.showFailureForm.set(false);
    this.failureForm.reset({ failureReason: '' });
    this.delivery.set(item);
    this.loadTracking(item.id);
  }

  setSearchMode(mode: TransporterSearchMode): void {
    if (this.searchMode() === mode) {
      return;
    }
    this.searchMode.set(mode);
    this.searchError.set(null);
  }

  onSearch(uuid: string): void {
    this.hasSearched.set(true);
    this.searchLoading.set(true);
    this.searchError.set(null);
    this.actionError.set(null);
    this.actionSuccess.set(null);
    this.trackingError.set(null);
    this.showFailureForm.set(false);
    this.failureForm.reset({ failureReason: '' });
    this.delivery.set(null);
    this.trackingEvents.set([]);

    const request$ =
      this.searchMode() === 'delivery'
        ? this.deliveryApi.getDeliveryById(uuid)
        : this.deliveryApi.getDeliveryByOrderId(uuid);

    request$.subscribe({
      next: (found) => {
        this.delivery.set(found);
        this.searchLoading.set(false);
        this.loadTracking(found.id);
      },
      error: (err) => {
        this.searchLoading.set(false);
        this.searchError.set(this.deliveryApi.formatErrorMessage(err));
      },
    });
  }

  clearSearch(): void {
    this.hasSearched.set(false);
    this.searchError.set(null);
    this.trackingError.set(null);
    this.actionError.set(null);
    this.actionSuccess.set(null);
    this.showFailureForm.set(false);
    this.failureForm.reset({ failureReason: '' });
    this.delivery.set(null);
    this.trackingEvents.set([]);
  }

  loadTracking(deliveryId: string): void {
    this.trackingLoading.set(true);
    this.trackingError.set(null);

    this.deliveryApi.getDeliveryTracking(deliveryId).subscribe({
      next: (events) => {
        this.trackingEvents.set(events);
        this.trackingLoading.set(false);
      },
      error: (err) => {
        this.trackingLoading.set(false);
        this.trackingEvents.set([]);
        this.trackingError.set(
          this.deliveryApi.formatErrorMessage(
            err,
            "Impossible de charger l'historique de suivi de cette livraison."
          )
        );
      },
    });
  }

  triggerStatusTransition(targetStatus: DeliveryStatus): void {
    if (this.updatingStatus() || !this.availableTransitions().includes(targetStatus)) {
      return;
    }

    if (targetStatus === 'FAILED') {
      this.actionError.set(null);
      this.actionSuccess.set(null);
      this.showFailureForm.set(true);
      this.failureForm.reset({ failureReason: '' });
      return;
    }

    const current = this.delivery();
    if (!current) {
      return;
    }

    const label = getDeliveryStatusLabel(targetStatus);
    const confirmationMessage =
      targetStatus === 'DELIVERED'
        ? `Confirmez-vous que la livraison ${current.id} a été remise au client (${label}) ? Cette action est définitive.`
        : `Confirmer le passage de la livraison au statut « ${label} » ?`;

    if (!window.confirm(confirmationMessage)) {
      return;
    }

    this.executeStatusUpdate(current.id, { status: targetStatus });
  }

  cancelFailureForm(): void {
    this.showFailureForm.set(false);
    this.failureForm.reset({ failureReason: '' });
    this.actionError.set(null);
  }

  submitFailureStatus(): void {
    if (this.updatingStatus() || !this.canMarkFailed()) {
      return;
    }

    const reason = this.failureForm.controls.failureReason.value.trim();
    this.failureForm.controls.failureReason.setValue(reason);

    if (!reason) {
      this.failureForm.controls.failureReason.setErrors({ required: true });
      this.failureForm.markAllAsTouched();
      return;
    }

    if (this.failureForm.invalid) {
      this.failureForm.markAllAsTouched();
      return;
    }

    const current = this.delivery();
    if (!current) {
      return;
    }

    const confirmed = window.confirm(
      `Confirmer le signalement d'échec pour la livraison ${current.id} ? Ce statut est terminal.`
    );
    if (!confirmed) {
      return;
    }

    this.executeStatusUpdate(current.id, {
      status: 'FAILED',
      failureReason: reason,
    });
  }

  getActionButtonLabel(status: DeliveryStatus): string {
    switch (status) {
      case 'PICKED_UP':
        return 'Confirmer la prise en charge (Récupérée)';
      case 'IN_TRANSIT':
        return "Démarrer l'acheminement (En cours de livraison)";
      case 'DELIVERED':
        return 'Confirmer la livraison effectuée (Livrée)';
      case 'FAILED':
        return 'Signaler un échec de livraison';
      default:
        return getDeliveryStatusLabel(status);
    }
  }

  getActionButtonIcon(status: DeliveryStatus): string {
    switch (status) {
      case 'PICKED_UP':
        return 'fa-box-open';
      case 'IN_TRANSIT':
        return 'fa-truck';
      case 'DELIVERED':
        return 'fa-check-circle';
      case 'FAILED':
        return 'fa-exclamation-triangle';
      default:
        return 'fa-arrow-right';
    }
  }

  private executeStatusUpdate(
    deliveryId: string,
    request: UpdateDeliveryStatusRequest
  ): void {
    this.updatingStatus.set(true);
    this.actionError.set(null);
    this.actionSuccess.set(null);

    this.deliveryApi.updateDeliveryStatus(deliveryId, request).subscribe({
      next: (updated) => {
        this.showFailureForm.set(false);
        this.failureForm.reset({ failureReason: '' });
        this.loadAssignedDeliveries();
        this.refreshAfterStatusUpdate(updated.id, updated.status);
      },
      error: (err) => {
        this.updatingStatus.set(false);
        this.actionError.set(this.deliveryApi.formatErrorMessage(err));
      },
    });
  }

  private refreshAfterStatusUpdate(deliveryId: string, newStatus: DeliveryStatus): void {
    const transporterUuid = this.transporterUuid();

    forkJoin({
      delivery: this.deliveryApi.getDeliveryById(deliveryId).pipe(
        catchError((err) => {
          this.actionError.set(
            this.deliveryApi.formatErrorMessage(
              err,
              'Statut mis à jour, mais impossible de recharger les détails de la livraison.'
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
              "Statut mis à jour, mais impossible de recharger l'historique de suivi."
            )
          );
          return of(null);
        })
      ),
      activeCount: transporterUuid
        ? this.deliveryApi.countActiveDeliveriesByTransporter(transporterUuid).pipe(
            catchError((err) => {
              this.countError.set(
                this.deliveryApi.formatErrorMessage(
                  err,
                  'Impossible de rafraîchir le compteur de livraisons actives.'
                )
              );
              return of(null);
            })
          )
        : of(null),
    }).subscribe({
      next: ({ delivery, tracking, activeCount }) => {
        if (delivery !== null) {
          this.delivery.set(delivery);
        }
        if (tracking !== null) {
          this.trackingEvents.set(tracking);
        }
        if (activeCount !== null) {
          this.activeCount.set(activeCount);
          this.countError.set(null);
        }
        this.updatingStatus.set(false);
        this.actionSuccess.set(
          `Statut de la livraison mis à jour avec succès : ${getDeliveryStatusLabel(newStatus)}.`
        );
      },
      error: () => {
        this.updatingStatus.set(false);
      },
    });
  }
}
