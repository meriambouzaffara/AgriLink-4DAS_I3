import { Component, inject, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';

import { ControleQualiteService } from '../../../services/controle-qualite.service';
import {
  CreateControleQualiteDTO,
  DecisionQualite,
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

  dateControle = '';
  typeControle: TypeControle = 'RECEPTION';
  decision: DecisionQualite | '' = '';
  recolteId = '';
  idResponsable: number | null = null;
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
    }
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
        this.idResponsable = control.idResponsable;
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

    if (!this.dateControle || !this.recolteId.trim() || !this.idResponsable || this.idResponsable < 1) {
      this.error.set('Veuillez remplir tous les champs obligatoires avec des valeurs valides.');
      return;
    }

    this.loading.set(true);

    if (this.isEditMode() && this.controlId() !== null) {
      const dto: UpdateControleQualiteDTO = {
        dateControle: this.dateControle,
        typeControle: this.typeControle,
        decision: this.decision || null,
        observations: this.observations.trim() || null,
        recolteId: this.recolteId.trim(),
        idResponsable: this.idResponsable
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
      typeControle: this.typeControle,
      decision: this.decision || null,
      recolteId: this.recolteId.trim(),
      idResponsable: this.idResponsable,
      observations: this.observations.trim() || null
    };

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
