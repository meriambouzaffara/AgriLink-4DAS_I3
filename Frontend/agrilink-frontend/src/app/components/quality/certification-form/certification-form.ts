import { Component, inject, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';

import { CertificationService } from '../../../services/certification.service';
import {
  CreateCertificationDTO,
  RecolteCertificationDTO,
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
  selectedDocument = signal<File | null>(null);
  documentError = signal('');
  availableHarvests = signal<RecolteCertificationDTO[]>([]);
  harvestsLoading = signal(false);
  harvestsError = signal('');
  harvestSearch = signal('');

  nomCertification = '';
  numeroCertification = '';
  dateDelivrance = '';
  dateExpiration = '';
  statut: Exclude<StatutCertification, 'ARCHIVEE'> = 'VALIDEE';
  recolteId = '';
  documentNomOriginal = '';
  documentTypeMime = '';
  documentTailleOctets = 0;
  legacyDocumentReference = '';

  readonly maxDocumentSize = 10 * 1024 * 1024;

  readonly statusLabel = getStatutCertificationLabel;

  filteredHarvests(): RecolteCertificationDTO[] {
    const query = this.harvestSearch().trim().toLowerCase();
    if (!query) return this.availableHarvests();
    return this.availableHarvests().filter(harvest =>
      [harvest.description, harvest.id, harvest.quantiteTotale, harvest.dateRecolte]
        .some(value => String(value ?? '').toLowerCase().includes(query))
    );
  }

  hasSelectedHarvest(): boolean {
    return this.availableHarvests().some(harvest => harvest.id === this.recolteId);
  }

  ngOnInit(): void {
    this.loadHarvests();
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
      return;
    }

    const queryRecolteId = this.route.snapshot.queryParamMap?.get('recolteId')?.trim();
    if (queryRecolteId) {
      this.recolteId = queryRecolteId;
    }
  }

  loadHarvests(): void {
    this.harvestsLoading.set(true);
    this.harvestsError.set('');
    this.service.getHarvests().subscribe({
      next: harvests => {
        this.availableHarvests.set(harvests ?? []);
        this.harvestsLoading.set(false);
      },
      error: err => {
        this.availableHarvests.set([]);
        this.harvestsLoading.set(false);
        this.harvestsError.set(
          extractApiErrorMessage(err, 'Impossible de récupérer les récoltes depuis MS2. Vérifiez que MS2 est disponible puis réessayez.')
        );
      }
    });
  }

  formatHarvestLabel(harvest: RecolteCertificationDTO): string {
    const parts = [harvest.description?.trim() || 'Récolte'];
    if (harvest.quantiteTotale != null) parts.push(`${harvest.quantiteTotale} kg`);
    if (harvest.dateRecolte) parts.push(`récoltée le ${this.formatHarvestDate(harvest.dateRecolte)}`);
    return parts.join(' – ');
  }

  private formatHarvestDate(date: string): string {
    const [year, month, day] = date.split('-');
    return year && month && day ? `${day}/${month}/${year}` : date;
  }

  onDocumentInput(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.item(0) ?? null;
    if (file) this.selectDocument(file);
    input.value = '';
  }

  onDocumentDrop(event: DragEvent): void {
    event.preventDefault();
    const file = event.dataTransfer?.files.item(0) ?? null;
    if (file) this.selectDocument(file);
  }

  preventDocumentDrop(event: DragEvent): void {
    event.preventDefault();
  }

  removeSelectedDocument(): void {
    this.selectedDocument.set(null);
    this.documentError.set('');
  }

  formatFileSize(size: number): string {
    return size < 1024 * 1024 ? `${(size / 1024).toFixed(0)} Ko` : `${(size / (1024 * 1024)).toFixed(2)} Mo`;
  }

  selectDocument(file: File): void {
    this.documentError.set('');
    const ext = file.name.toLowerCase().split('.').pop();
    const allowed = new Map([
      ['pdf', 'application/pdf'],
      ['jpg', 'image/jpeg'],
      ['jpeg', 'image/jpeg'],
      ['png', 'image/png']
    ]);
    const expectedType = ext ? allowed.get(ext) : undefined;
    if (!expectedType || file.type !== expectedType) {
      this.documentError.set('Format refusé. Sélectionnez un fichier PDF, JPEG ou PNG valide.');
      return;
    }
    if (file.size <= 0) {
      this.documentError.set('Le document sélectionné est vide.');
      return;
    }
    if (file.size > this.maxDocumentSize) {
      this.documentError.set('Le document dépasse la taille maximale de 10 Mo.');
      return;
    }
    this.selectedDocument.set(file);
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
        this.documentNomOriginal = cert.documentNomOriginal ?? '';
        this.documentTypeMime = cert.documentTypeMime ?? '';
        this.documentTailleOctets = cert.documentTailleOctets ?? 0;
        this.legacyDocumentReference = cert.documentCertificat ?? '';
        this.recolteId = cert.recolteId;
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
      !this.recolteId
    ) {
      this.error.set('Veuillez remplir tous les champs obligatoires avec des valeurs valides.');
      return;
    }

    if (!this.isEditMode() && !this.selectedDocument()) {
      this.documentError.set('Téléversez le certificat officiel avant de créer la certification.');
      return;
    }
    this.documentError.set('');

    if (!this.hasSelectedHarvest()) {
      this.error.set('Sélectionnez une récolte chargée depuis MS2.');
      return;
    }

    if (this.dateExpiration < this.dateDelivrance) {
      this.error.set('La date d’expiration doit être postérieure ou égale à la date de délivrance.');
      return;
    }

    const todayIso = new Date().toISOString().slice(0, 10);
    const isExpired = this.dateExpiration < todayIso;
    if (!this.isEditMode()) {
      if (isExpired && this.statut === 'VALIDEE') {
        this.error.set('Une certification dont la date d’expiration est dépassée doit avoir le statut « Expirée ».');
        return;
      }
      if (!isExpired && this.statut === 'EXPIREE') {
        this.error.set('Une certification dont la date d’expiration est future ne peut pas être créée avec le statut « Expirée ».');
        return;
      }
    }

    const dto: CreateCertificationDTO = {
      nomCertification: this.nomCertification.trim(),
      numeroCertification: this.numeroCertification.trim(),
      dateDelivrance: this.dateDelivrance,
      dateExpiration: this.dateExpiration,
      statut: this.statut,
      recolteId: this.recolteId
    };

    this.loading.set(true);

    if (this.isEditMode() && this.certificationId() !== null) {
      this.service.update(this.certificationId()!, dto, this.selectedDocument()).subscribe({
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

    this.service.create(dto, this.selectedDocument()).subscribe({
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
