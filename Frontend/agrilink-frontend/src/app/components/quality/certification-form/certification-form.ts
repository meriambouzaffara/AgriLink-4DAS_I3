import { Component, inject, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';

import { CertificationService } from '../../../services/certification.service';
import {
  CreateCertificationDTO,
  StatutCertification
} from '../../../models/certification.model';

import { QualityHeader } from '../quality-header/quality-header';
import {
  extractApiErrorMessage,
  getStatutCertificationLabel,
  toDateInput
} from '../quality-labels';

@Component({
  selector: 'app-certification-form',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, QualityHeader],
  templateUrl: './certification-form.html',
  styleUrls: ['../quality-shared.css', './certification-form.css']
})
export class CertificationForm implements OnInit {
  private readonly service = inject(CertificationService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  certificationId = signal<number | null>(null);
  isEditMode = signal(false);
  currentStatut = signal<StatutCertification>('VALIDEE');

  loading = signal(false);
  initialLoading = signal(false);
  error = signal('');
  success = signal('');

  nomCertification = '';
  numeroCertification = '';
  dateDelivrance = '';
  dateExpiration = '';
  statut: Exclude<StatutCertification, 'ARCHIVEE'> = 'VALIDEE';
  documentCertificat = '';
  recolteId = '';
  idResponsable: number | null = null;

  readonly statusLabel = getStatutCertificationLabel;

  ngOnInit(): void {
    const idParam = this.route.snapshot.paramMap.get('id');
    if (idParam) {
      const parsedId = Number(idParam);
      if (!Number.isInteger(parsedId) || parsedId <= 0) {
        this.error.set('Identifiant de certification invalide.');
        return;
      }
      this.certificationId.set(parsedId);
      this.isEditMode.set(true);
      this.loadCertification(parsedId);
    }
  }

  get isEditable(): boolean {
    return !this.isEditMode() || this.currentStatut() !== 'ARCHIVEE';
  }

  private loadCertification(id: number): void {
    this.initialLoading.set(true);
    this.error.set('');

    this.service.getById(id).subscribe({
      next: cert => {
        this.currentStatut.set(cert.statut);
        this.nomCertification = cert.nomCertification;
        this.numeroCertification = cert.numeroCertification;
        this.dateDelivrance = toDateInput(cert.dateDelivrance);
        this.dateExpiration = toDateInput(cert.dateExpiration);
        this.statut = cert.statut === 'EXPIREE' ? 'EXPIREE' : 'VALIDEE';
        this.documentCertificat = cert.documentCertificat;
        this.recolteId = cert.recolteId;
        this.idResponsable = cert.idResponsable;
        this.initialLoading.set(false);
      },
      error: err => {
        this.initialLoading.set(false);
        this.error.set(
          extractApiErrorMessage(err, 'Impossible de charger la certification.')
        );
      }
    });
  }

  submit(): void {
    this.error.set('');
    this.success.set('');

    if (!this.isEditable) {
      this.error.set('Une certification archivée ne peut plus être modifiée.');
      return;
    }

    if (
      !this.nomCertification.trim() ||
      !this.numeroCertification.trim() ||
      !this.dateDelivrance ||
      !this.dateExpiration ||
      !this.documentCertificat.trim() ||
      !this.recolteId.trim() ||
      !this.idResponsable ||
      this.idResponsable < 1
    ) {
      this.error.set('Veuillez remplir tous les champs obligatoires avec des valeurs valides.');
      return;
    }

    if (this.dateExpiration < this.dateDelivrance) {
      this.error.set('La date d’expiration doit être postérieure ou égale à la date de délivrance.');
      return;
    }

    const dto: CreateCertificationDTO = {
      nomCertification: this.nomCertification.trim(),
      numeroCertification: this.numeroCertification.trim(),
      dateDelivrance: this.dateDelivrance,
      dateExpiration: this.dateExpiration,
      statut: this.statut,
      documentCertificat: this.documentCertificat.trim(),
      recolteId: this.recolteId.trim(),
      idResponsable: this.idResponsable
    };

    this.loading.set(true);

    if (this.isEditMode() && this.certificationId() !== null) {
      this.service.update(this.certificationId()!, dto).subscribe({
        next: () => {
          this.loading.set(false);
          this.success.set('Certification mise à jour avec succès.');
          setTimeout(() => {
            this.router.navigate(['/espace-qualite/certifications']);
          }, 900);
        },
        error: err => {
          this.loading.set(false);
          this.error.set(
            extractApiErrorMessage(err, 'Erreur lors de la mise à jour de la certification.')
          );
        }
      });
      return;
    }

    this.service.create(dto).subscribe({
      next: () => {
        this.loading.set(false);
        this.success.set('Certification créée avec succès.');
        setTimeout(() => {
          this.router.navigate(['/espace-qualite/certifications']);
        }, 900);
      },
      error: err => {
        this.loading.set(false);
        this.error.set(
          extractApiErrorMessage(err, 'Erreur lors de la création de la certification.')
        );
      }
    });
  }

  retour(): void {
    this.router.navigate(['/espace-qualite/certifications']);
  }
}
