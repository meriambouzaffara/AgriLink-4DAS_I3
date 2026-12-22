import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';

import { ControleQualiteService } from '../../../services/controle-qualite.service';
import {
  ControleQualiteDTO,
  StatutControle,
  TypeControle
} from '../../../models/controle-qualite.model';

import { QualityHeader } from '../quality-header/quality-header';
import {
  extractApiErrorMessage,
  getDecisionLabel,
  getStatutControleLabel,
  getTypeControleLabel
} from '../quality-labels';

@Component({
  selector: 'app-quality-controls',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, QualityHeader],
  templateUrl: './quality-controls.html',
  styleUrls: ['../quality-shared.css', './quality-controls.css']
})
export class QualityControls implements OnInit {
  private readonly service = inject(ControleQualiteService);

  responsableLabel(control: ControleQualiteDTO): string {
    const nom = [control.responsableFirstName, control.responsableLastName]
      .filter(part => !!part?.trim())
      .join(' ');
    return nom || (control.idResponsable != null ? `#${control.idResponsable}` : 'Non renseigné');
  }

  controls = signal<ControleQualiteDTO[]>([]);
  loading = signal(false);
  actionLoadingId = signal<number | null>(null);
  errorMessage = signal('');
  successMessage = signal('');

  // Filtres
  searchTerm = signal('');
  statusFilter = signal<'TOUS' | StatutControle>('TOUS');
  typeFilter = signal<'TOUS' | TypeControle>('TOUS');
  decisionFilter = signal<'TOUS' | 'CONFORME' | 'NON_CONFORME' | 'NON_RENSEIGNEE'>('TOUS');

  // Modale de détails
  selectedControl = signal<ControleQualiteDTO | null>(null);
  detailLoading = signal(false);

  // Historique par récolte
  historyRecolteId = signal('');
  historyControls = signal<ControleQualiteDTO[]>([]);
  historyLoading = signal(false);
  historyError = signal('');
  historyQueried = signal(false);

  readonly typesControle: TypeControle[] = [
    'RECEPTION',
    'STOCKAGE',
    'AVANT_COMMERCIALISATION',
    'EXPEDITION'
  ];

  readonly typeLabel = getTypeControleLabel;
  readonly decisionLabel = getDecisionLabel;
  readonly statusLabel = getStatutControleLabel;

  filteredControls = computed(() => {
    const search = this.searchTerm().trim().toLowerCase();
    const status = this.statusFilter();
    const type = this.typeFilter();
    const decision = this.decisionFilter();

    return this.controls().filter(control => {
      const matchesSearch =
        !search ||
        String(control.idControle).includes(search) ||
        control.typeControle.toLowerCase().includes(search) ||
        this.typeLabel(control.typeControle).toLowerCase().includes(search) ||
        control.recolteId.toLowerCase().includes(search) ||
        (control.observations ?? '').toLowerCase().includes(search);

      const matchesStatus = status === 'TOUS' || control.statut === status;
      const matchesType = type === 'TOUS' || control.typeControle === type;

      let matchesDecision = true;
      if (decision === 'NON_RENSEIGNEE') {
        matchesDecision = !control.decision;
      } else if (decision !== 'TOUS') {
        matchesDecision = control.decision === decision;
      }

      return matchesSearch && matchesStatus && matchesType && matchesDecision;
    });
  });

  ngOnInit(): void {
    this.loadControls();
  }

  loadControls(): void {
    this.loading.set(true);
    this.errorMessage.set('');

    this.service.getAll().subscribe({
      next: data => {
        this.controls.set(data);
        this.loading.set(false);
      },
      error: error => {
        console.error('Erreur chargement contrôles:', error);
        this.errorMessage.set(
          extractApiErrorMessage(
            error,
            'Impossible de charger les contrôles qualité. Vérifiez la connexion au serveur.'
          )
        );
        this.loading.set(false);
      }
    });
  }

  resetFilters(): void {
    this.searchTerm.set('');
    this.statusFilter.set('TOUS');
    this.typeFilter.set('TOUS');
    this.decisionFilter.set('TOUS');
  }

  openDetails(control: ControleQualiteDTO): void {
    this.selectedControl.set(control);
    this.detailLoading.set(true);

    this.service.getById(control.idControle).subscribe({
      next: fresh => {
        this.selectedControl.set(fresh);
        this.detailLoading.set(false);
      },
      error: () => {
        this.detailLoading.set(false);
      }
    });
  }

  closeDetails(): void {
    this.selectedControl.set(null);
  }

  finalizeControl(control: ControleQualiteDTO): void {
    if (control.statut !== 'EN_COURS') {
      return;
    }

    const warning = !control.decision
      ? ' Attention : aucune décision qualité n’est encore renseignée.'
      : '';
    const confirmed = window.confirm(
      `Voulez-vous finaliser le contrôle #${control.idControle} (statut Terminé) ?${warning} Une fois terminé, il ne pourra plus être modifié.`
    );
    if (!confirmed) {
      return;
    }

    this.errorMessage.set('');
    this.successMessage.set('');
    this.actionLoadingId.set(control.idControle);

    this.service.changeStatus(control.idControle, 'TERMINE').subscribe({
      next: updated => {
        this.actionLoadingId.set(null);
        this.successMessage.set(
          `Le contrôle #${updated.idControle} a été finalisé avec succès.`
        );
        if (this.selectedControl()?.idControle === updated.idControle) {
          this.selectedControl.set(updated);
        }
        this.loadControls();
        if (this.historyQueried() && this.historyRecolteId().trim() === updated.recolteId) {
          this.loadHarvestHistory(updated.recolteId);
        }
      },
      error: error => {
        this.actionLoadingId.set(null);
        this.errorMessage.set(
          extractApiErrorMessage(error, 'Impossible de finaliser ce contrôle.')
        );
      }
    });
  }

  cancelControl(id: number): void {
    const confirmed = window.confirm(
      `Voulez-vous vraiment annuler le contrôle numéro ${id} ? Cette action est définitive.`
    );
    if (!confirmed) {
      return;
    }

    this.errorMessage.set('');
    this.successMessage.set('');
    this.actionLoadingId.set(id);

    this.service.cancel(id).subscribe({
      next: response => {
        this.actionLoadingId.set(null);
        this.successMessage.set(
          response?.message || `Le contrôle #${id} a été annulé avec succès.`
        );
        if (this.selectedControl()?.idControle === id) {
          this.closeDetails();
        }
        this.loadControls();
      },
      error: error => {
        this.actionLoadingId.set(null);
        console.error('Erreur annulation:', error);
        this.errorMessage.set(
          extractApiErrorMessage(error, 'Une erreur est survenue lors de l’annulation.')
        );
      }
    });
  }

  loadHarvestHistory(recolteId?: string): void {
    const targetId = (recolteId ?? this.historyRecolteId()).trim();
    this.historyError.set('');

    if (!targetId) {
      this.historyError.set('Veuillez saisir un identifiant de récolte (UUID).');
      return;
    }

    this.historyRecolteId.set(targetId);
    this.historyLoading.set(true);
    this.historyQueried.set(true);

    this.service.getHistory(targetId).subscribe({
      next: items => {
        const sorted = [...items].sort(
          (a, b) => new Date(b.dateControle).getTime() - new Date(a.dateControle).getTime()
        );
        this.historyControls.set(sorted);
        this.historyLoading.set(false);
      },
      error: error => {
        this.historyLoading.set(false);
        this.historyControls.set([]);
        this.historyError.set(
          extractApiErrorMessage(
            error,
            'Impossible de charger l’historique de cette récolte.'
          )
        );
      }
    });
  }

  clearHistory(): void {
    this.historyRecolteId.set('');
    this.historyControls.set([]);
    this.historyError.set('');
    this.historyQueried.set(false);
  }
}
