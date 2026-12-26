import { Component, inject, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';

import { ControleQualiteService } from '../../../services/controle-qualite.service';
import {
  CreateControleQualiteDTO,
  DecisionQualite,
  RecolteDisponibleDTO,
  StatutControle,
  TypeControle,
  UpdateControleQualiteDTO
} from '../../../models/controle-qualite.model';

import { QualityHeader } from '../quality-header/quality-header';
import {
  extractApiErrorMessage,
  getStatutControleLabel,
  getTypeControleLabel,
  toDateTimeLocalInput
} from '../quality-labels';

@Component({
  selector: 'app-quality-control-form',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, QualityHeader],
  templateUrl: './quality-control-form.html',
  styleUrls: ['../quality-shared.css', './quality-control-form.css']
})
export class QualityControlForm implements OnInit {
  private readonly service = inject(ControleQualiteService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  controlId = signal<number | null>(null);
  isEditMode = signal(false);
  currentStatut = signal<StatutControle>('EN_COURS');

  loading = signal(false);
  initialLoading = signal(false);
  error = signal('');
  success = signal('');

  availableHarvests = signal<RecolteDisponibleDTO[]>([]);
  harvestsLoading = signal(false);
  harvestsError = signal('');

  dateControle = '';
  typeControle: TypeControle | '' = '';
  decision: DecisionQualite | '' = '';
  recolteId = '';
  observations = '';

  readonly typesControle: TypeControle[] = [
    'RECEPTION',
    'STOCKAGE',
    'AVANT_COMMERCIALISATION',
    'EXPEDITION'
  ];

  readonly typeLabel = getTypeControleLabel;
  readonly statusLabel = getStatutControleLabel;

  ngOnInit(): void {
    const idParam = this.route.snapshot.paramMap.get('id');
    if (idParam) {
      const parsedId = Number(idParam);
      if (!Number.isInteger(parsedId) || parsedId <= 0) {
        this.error.set('Identifiant de contrôle invalide.');
        return;
      }
      this.controlId.set(parsedId);
      this.isEditMode.set(true);
      this.loadControl(parsedId);
      return;
    }

    const queryType = this.route.snapshot.queryParamMap?.get('typeControle') as TypeControle | null;
    const queryRecolteId = this.route.snapshot.queryParamMap?.get('recolteId')?.trim() ?? '';
    if (queryType && this.typesControle.includes(queryType)) {
      this.typeControle = queryType;
      if (queryRecolteId) {
        this.recolteId = queryRecolteId;
      }
      this.loadAvailableHarvests(queryType);
    } else if (queryRecolteId) {
      this.recolteId = queryRecolteId;
    }
  }

  onTypeControleChange(): void {
    this.recolteId = '';
    this.availableHarvests.set([]);
    this.harvestsError.set('');
    this.harvestsLoading.set(false);
    if (this.typeControle) this.loadAvailableHarvests(this.typeControle);
  }

  loadAvailableHarvests(type: TypeControle): void {
    this.harvestsLoading.set(true);
    this.harvestsError.set('');

    this.service.getAvailableHarvests(type).subscribe({
      next: harvests => {
        if (this.typeControle !== type) return;
        this.availableHarvests.set(harvests);
        if (this.recolteId && !harvests.some(h => h.id === this.recolteId)) {
          this.recolteId = '';
        }
        this.harvestsLoading.set(false);
      },
      error: err => {
        if (this.typeControle !== type) return;
        this.harvestsLoading.set(false);
        this.availableHarvests.set([]);
        this.harvestsError.set(
          extractApiErrorMessage(err, 'Impossible de charger la liste des récoltes non contrôlées.')
        );
      }
    });
  }

  selectedHarvest(): RecolteDisponibleDTO | undefined {
    return this.availableHarvests().find(harvest => harvest.id === this.recolteId);
  }

  formatHarvestLabel(recolte: RecolteDisponibleDTO): string {
    const desc = recolte.description?.trim();
    const parts: string[] = [];
    parts.push(desc ? desc : 'Récolte');
    if (recolte.quantiteTotale != null) {
      parts.push(`${recolte.quantiteTotale} kg`);
    }
    if (recolte.dateRecolte) {
      parts.push(`du ${recolte.dateRecolte}`);
    }
    return `${parts.join(' · ')} (${recolte.id})`;
  }

  get isEditable(): boolean {
    return !this.isEditMode() || this.currentStatut() === 'EN_COURS';
  }

  private loadControl(id: number): void {
    this.initialLoading.set(true);
    this.error.set('');

    this.service.getById(id).subscribe({
      next: control => {
        this.currentStatut.set(control.statut);
        this.dateControle = toDateTimeLocalInput(control.dateControle);
        this.typeControle = control.typeControle;
        this.decision = control.decision ?? '';
        this.recolteId = control.recolteId;
        this.observations = control.observations ?? '';
        this.initialLoading.set(false);
      },
      error: err => {
        this.initialLoading.set(false);
        this.error.set(
          extractApiErrorMessage(err, 'Impossible de charger le contrôle qualité.')
        );
      }
    });
  }

  submit(): void {
    this.error.set('');
    this.success.set('');

    if (!this.isEditable) {
      this.error.set(
        'Ce contrôle n’est plus au statut « En cours » et ne peut pas être modifié.'
      );
      return;
    }

    if (!this.dateControle || !this.recolteId.trim() || !this.typeControle) {
      this.error.set('Veuillez remplir tous les champs obligatoires avec des valeurs valides.');
      return;
    }

    const uuidRegex = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
    if (!uuidRegex.test(this.recolteId.trim())) {
      this.error.set('L’identifiant de la récolte doit être un UUID valide.');
      return;
    }

    this.loading.set(true);

    if (this.isEditMode() && this.controlId() !== null) {
      const dto: UpdateControleQualiteDTO = {
        dateControle: this.dateControle,
        typeControle: this.typeControle as TypeControle,
        decision: this.decision || null,
        observations: this.observations.trim() || null,
        recolteId: this.recolteId.trim()
      };

      this.service.update(this.controlId()!, dto).subscribe({
        next: () => {
          this.loading.set(false);
          this.success.set('Contrôle qualité mis à jour avec succès.');
          setTimeout(() => {
            this.router.navigate(['/espace-qualite/controles']);
          }, 900);
        },
        error: err => {
          this.loading.set(false);
          this.error.set(
            extractApiErrorMessage(err, 'Erreur lors de la mise à jour du contrôle.')
          );
        }
      });
      return;
    }

    const dto: CreateControleQualiteDTO = {
      dateControle: this.dateControle,
      typeControle: this.typeControle as TypeControle,
      decision: null,
      recolteId: this.recolteId.trim(),
      observations: this.observations.trim() || null
    };

    if (this.selectedHarvest()?.mesuresCorrectivesRequises && !this.observations.trim()) {
      this.loading.set(false);
      this.error.set('Renseignez les mesures correctives dans les observations avant cette nouvelle tentative.');
      return;
    }

    this.service.create(dto).subscribe({
      next: () => {
        this.loading.set(false);
        this.success.set('Contrôle qualité créé avec succès.');
        setTimeout(() => {
          this.router.navigate(['/espace-qualite/controles']);
        }, 900);
      },
      error: err => {
        this.loading.set(false);
        this.error.set(
          extractApiErrorMessage(err, 'Erreur lors de la création du contrôle.')
        );
      }
    });
  }

  retour(): void {
    this.router.navigate(['/espace-qualite/controles']);
  }
}
