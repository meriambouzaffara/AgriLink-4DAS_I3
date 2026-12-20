import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import { Complaint, ComplaintMessage, ComplaintStatus } from '../../models/customer-relations.model';
import { OrderResponse } from '../../models/order.model';
import { AuthService } from '../../services/auth.service';
import { CustomerRelationsApiService } from '../../services/customer-relations-api.service';
import { OrderApiService } from '../../services/order-api.service';

function errorText(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    switch (error.status) {
      case 400: return 'Vérifiez les champs saisis et l’état de la réclamation.';
      case 401: return 'Votre session a expiré. Reconnectez-vous.';
      case 403: return 'Vous ne pouvez pas accéder à cette ressource.';
      case 404: return 'Commande ou réclamation introuvable pour ce compte.';
      case 503: case 0: return 'Service temporairement indisponible. Réessayez dans un instant.';
    }
  }
  return error instanceof Error && !(error instanceof HttpErrorResponse)
    ? error.message : 'La demande a échoué. Veuillez réessayer.';
}

@Component({
  standalone: true,
  imports: [DatePipe, FormsModule, RouterLink],
  templateUrl: './complaints.html',
  styleUrl: './complaints.css',
})
export class Complaints {
  readonly auth = inject(AuthService);
  private readonly api = inject(CustomerRelationsApiService);
  private readonly ordersApi = inject(OrderApiService);
  private readonly requestedId = inject(ActivatedRoute).snapshot.queryParamMap.get('commandeId');
  private threadRequest?: Subscription;

  readonly labels: Record<ComplaintStatus, string> = {
    OPEN: 'Ouverte', IN_PROGRESS: 'En cours', RESOLVED: 'Résolue', CLOSED: 'Clôturée',
  };
  readonly orders = signal<OrderResponse[] | null>(null);
  readonly complaints = signal<Complaint[] | null>(null);
  readonly selected = signal<Complaint | null>(null);
  readonly messages = signal<ComplaintMessage[] | null>(null);
  readonly orderError = signal('');
  readonly listError = signal('');
  readonly formError = signal('');
  readonly threadError = signal('');
  readonly creating = signal(false);
  readonly sending = signal(false);
  commandeId = '';
  sujet = '';
  description = '';
  contenu = '';

  constructor() {
    if (this.auth.isAuthenticated()) {
      this.loadOrders();
      this.loadList();
    }
  }

  loadOrders() {
    this.orderError.set('');
    this.ordersApi.getCustomerOrders().subscribe({
      next: orders => {
        this.orders.set(orders);
        if (this.requestedId && orders.some(o => String(o.id) === this.requestedId)) {
          this.commandeId = this.requestedId;
        } else if (this.requestedId) {
          this.formError.set('Cette commande ne figure pas dans votre historique.');
        }
      },
      error: e => this.orderError.set(errorText(e)),
    });
  }

  loadList() {
    this.listError.set('');
    this.api.mine().subscribe({
      next: list => this.complaints.set(list),
      error: e => this.listError.set(errorText(e)),
    });
  }

  create() {
    if (this.creating()) return;
    const sujet = this.sujet.trim(), description = this.description.trim();
    if (!this.orders()?.some(o => String(o.id) === this.commandeId)) {
      return this.formError.set('Sélectionnez une de vos commandes.');
    }
    if (sujet.length < 3 || sujet.length > 150) {
      return this.formError.set('Le sujet doit contenir entre 3 et 150 caractères.');
    }
    if (description.length < 10 || description.length > 4000) {
      return this.formError.set('La description doit contenir entre 10 et 4 000 caractères.');
    }
    this.formError.set('');
    this.creating.set(true);
    this.api.create({ commandeId: this.commandeId, sujet, description }).subscribe({
      next: complaint => {
        this.creating.set(false);
        this.sujet = this.description = this.commandeId = '';
        this.complaints.update(list => [complaint, ...(list ?? [])]);
        this.select(complaint);
      },
      error: e => {
        this.creating.set(false);
        this.formError.set(errorText(e));
      },
    });
  }

  select(complaint: Complaint) {
    if (this.selected()?._id !== complaint._id) this.contenu = '';
    this.selected.set(complaint);
    this.threadRequest?.unsubscribe();
    this.messages.set(null);
    this.threadError.set('');
    this.threadRequest = this.api.messages(complaint._id).subscribe({
      next: items => this.messages.set(items.sort((a, b) => Date.parse(a.dateEnvoi) - Date.parse(b.dateEnvoi))),
      error: e => this.threadError.set(errorText(e)),
    });
  }

  send(complaint: Complaint) {
    if (this.sending() || complaint.statut === 'CLOSED') return;
    const text = this.contenu.trim();
    if (!text || text.length > 2000) {
      return this.threadError.set('Le message doit contenir entre 1 et 2 000 caractères.');
    }
    this.sending.set(true);
    this.threadError.set('');
    this.api.send(complaint._id, text).subscribe({
      next: () => {
        this.sending.set(false);
        this.contenu = '';
        this.select(complaint);
      },
      error: e => {
        this.sending.set(false);
        this.threadError.set(errorText(e));
      },
    });
  }
}
