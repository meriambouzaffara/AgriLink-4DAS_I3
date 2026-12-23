import { Component, computed, inject, OnDestroy, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';

import { CertificationService } from '../../../services/certification.service';
import {
  CertificationDTO,
  StatutCertification
} from '../../../models/certification.model';

import { QualityHeader } from '../quality-header/quality-header';
import {
  extractApiErrorMessage,
  getStatutCertificationLabel
} from '../quality-labels';

@Component({
  selector: 'app-certifications',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, QualityHeader],
  templateUrl: './certifications.html',
  styleUrls: ['../quality-shared.css', './certifications.css']
})
export class Certifications implements OnInit, OnDestroy {
  private readonly service = inject(CertificationService);
  private readonly sanitizer = inject(DomSanitizer);

  certifications = signal<CertificationDTO[]>([]);
  loading = signal(false);
  actionLoadingId = signal<number | null>(null);
  errorMessage = signal('');
  successMessage = signal('');

  // Recherche et filtres
  searchTerm = signal('');
  statusFilter = signal<'TOUS' | StatutCertification>('TOUS');
  apiFilterLabel = signal('');
  harvestSearchTerm = signal('');

  // Modale détails
  selectedCertification = signal<CertificationDTO | null>(null);
  detailLoading = signal(false);
  documentActionId = signal<number | null>(null);
  previewUrl = signal<SafeResourceUrl | null>(null);
  previewType = signal('');
  private rawPreviewUrl: string | null = null;

  readonly statusLabel = getStatutCertificationLabel;

  filteredCertifications = computed(() => {
    const search = this.searchTerm().trim().toLowerCase();
    const status = this.statusFilter();

    return this.certifications().filter(cert => {
      const matchesSearch =
        !search ||
        String(cert.idCertification).includes(search) ||
        cert.nomCertification.toLowerCase().includes(search) ||
        cert.numeroCertification.toLowerCase().includes(search) ||
        cert.recolteId.toLowerCase().includes(search);

      const matchesStatus = status === 'TOUS' || cert.statut === status;
      return matchesSearch && matchesStatus;
    });
  });

  ngOnInit(): void {
    this.loadAll();
  }

  ngOnDestroy(): void {
    this.releasePreviewUrl();
  }

  loadAll(): void {
    this.loading.set(true);
    this.errorMessage.set('');
    this.apiFilterLabel.set('');

    this.service.getAll().subscribe({
      next: data => {
        this.certifications.set(data);
        this.loading.set(false);
      },
      error: err => {
        this.errorMessage.set(
          extractApiErrorMessage(err, 'Impossible de charger les certifications.')
        );
        this.loading.set(false);
      }
    });
  }

  searchByNameApi(): void {
    const query = this.searchTerm().trim();
    if (!query) {
      this.loadAll();
      return;
    }

    this.loading.set(true);
    this.errorMessage.set('');
    this.service.searchByName(query).subscribe({
      next: data => {
        this.certifications.set(data);
        this.apiFilterLabel.set(`Recherche par nom : « ${query} »`);
        this.loading.set(false);
      },
      error: err => {
        this.errorMessage.set(
          extractApiErrorMessage(err, 'Erreur lors de la recherche par nom.')
        );
        this.loading.set(false);
      }
    });
  }

  filterByHarvestApi(): void {
    const recolteId = this.harvestSearchTerm().trim();
    if (!recolteId) {
      this.loadAll();
      return;
    }

    this.loading.set(true);
    this.errorMessage.set('');
    this.service.getByHarvest(recolteId).subscribe({
      next: data => {
        this.certifications.set(data);
        this.apiFilterLabel.set(`Récolte : ${recolteId}`);
        this.loading.set(false);
      },
      error: err => {
        this.errorMessage.set(
          extractApiErrorMessage(err, 'Erreur lors du filtrage par récolte.')
        );
        this.loading.set(false);
      }
    });
  }

  resetAllFilters(): void {
    this.searchTerm.set('');
    this.harvestSearchTerm.set('');
    this.statusFilter.set('TOUS');
    this.loadAll();
  }

  openDetails(cert: CertificationDTO): void {
    this.releasePreviewUrl();
    this.selectedCertification.set(cert);
    this.detailLoading.set(true);

    this.service.getById(cert.idCertification).subscribe({
      next: fresh => {
        this.selectedCertification.set(fresh);
        this.detailLoading.set(false);
      },
      error: () => {
        this.detailLoading.set(false);
      }
    });
  }

  closeDetails(): void {
    this.selectedCertification.set(null);
    this.releasePreviewUrl();
  }

  consultDocument(cert: CertificationDTO): void {
    this.errorMessage.set('');
    if (!cert.documentTeleverse) {
      if (this.isExternalUrl(cert.documentCertificat)) window.open(cert.documentCertificat!, '_blank', 'noopener,noreferrer');
      else this.errorMessage.set('Cette certification ne possède pas de document consultable.');
      return;
    }
    this.openDetails(cert);
    this.documentActionId.set(cert.idCertification);
    this.service.getDocument(cert.idCertification).subscribe({
      next: blob => {
        this.releasePreviewUrl();
        this.rawPreviewUrl = URL.createObjectURL(blob);
        this.previewUrl.set(this.sanitizer.bypassSecurityTrustResourceUrl(this.rawPreviewUrl));
        this.previewType.set(blob.type || cert.documentTypeMime || 'application/octet-stream');
        this.documentActionId.set(null);
      },
      error: () => {
        this.documentActionId.set(null);
        this.errorMessage.set('Impossible de consulter le document. Vérifiez vos droits ou réessayez.');
      }
    });
  }

  downloadDocument(cert: CertificationDTO): void {
    if (!cert.documentTeleverse) {
      if (this.isExternalUrl(cert.documentCertificat)) window.open(cert.documentCertificat!, '_blank', 'noopener,noreferrer');
      else this.errorMessage.set('Aucun document enregistré pour cette certification.');
      return;
    }
    this.documentActionId.set(cert.idCertification);
    this.service.downloadDocument(cert.idCertification).subscribe({
      next: blob => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = cert.documentNomOriginal || `certification-${cert.idCertification}`;
        link.click();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
        this.documentActionId.set(null);
      },
      error: () => {
        this.documentActionId.set(null);
        this.errorMessage.set('Impossible de télécharger le document. Vérifiez vos droits ou réessayez.');
      }
    });
  }

  formatFileSize(size: number | null | undefined): string {
    if (size == null) return 'Taille inconnue';
    return size < 1024 * 1024 ? `${(size / 1024).toFixed(0)} Ko` : `${(size / (1024 * 1024)).toFixed(2)} Mo`;
  }

  private releasePreviewUrl(): void {
    if (this.rawPreviewUrl) URL.revokeObjectURL(this.rawPreviewUrl);
    this.rawPreviewUrl = null;
    this.previewUrl.set(null);
    this.previewType.set('');
  }

  changeStatus(
    cert: CertificationDTO,
    targetStatus: Exclude<StatutCertification, 'ARCHIVEE'>
  ): void {
    if (cert.statut === 'ARCHIVEE' || cert.statut === targetStatus) {
      return;
    }

    const label = this.statusLabel(targetStatus);
    const confirmed = window.confirm(
      `Voulez-vous passer la certification « ${cert.nomCertification} » au statut « ${label} » ?`
    );
    if (!confirmed) {
      return;
    }

    this.errorMessage.set('');
    this.successMessage.set('');
    this.actionLoadingId.set(cert.idCertification);

    this.service.changeStatus(cert.idCertification, targetStatus).subscribe({
      next: updated => {
        this.actionLoadingId.set(null);
        this.successMessage.set(
          `Statut de la certification #${updated.idCertification} mis à jour (${label}).`
        );
        if (this.selectedCertification()?.idCertification === updated.idCertification) {
          this.selectedCertification.set(updated);
        }
        this.loadAll();
      },
      error: err => {
        this.actionLoadingId.set(null);
        this.errorMessage.set(
          extractApiErrorMessage(err, 'Impossible de modifier le statut de la certification.')
        );
      }
    });
  }

  archiveCertification(cert: CertificationDTO): void {
    if (cert.statut === 'ARCHIVEE') {
      return;
    }

    const confirmed = window.confirm(
      `Voulez-vous archiver la certification « ${cert.nomCertification} » (${cert.numeroCertification}) ? Une certification archivée ne peut plus être modifiée.`
    );
    if (!confirmed) {
      return;
    }

    this.errorMessage.set('');
    this.successMessage.set('');
    this.actionLoadingId.set(cert.idCertification);

    this.service.archive(cert.idCertification).subscribe({
      next: res => {
        this.actionLoadingId.set(null);
        this.successMessage.set(
          res?.message || `Certification #${cert.idCertification} archivée avec succès.`
        );
        if (this.selectedCertification()?.idCertification === cert.idCertification) {
          this.closeDetails();
        }
        this.loadAll();
      },
      error: err => {
        this.actionLoadingId.set(null);
        this.errorMessage.set(
          extractApiErrorMessage(err, 'Erreur lors de l’archivage de la certification.')
        );
      }
    });
  }

  isExternalUrl(value: string | null | undefined): boolean {
    if (!value) {
      return false;
    }
    return /^https?:\/\//i.test(value.trim());
  }
}
