import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { catchError, forkJoin, of } from 'rxjs';

import { RapportService } from '../../../services/rapport.service';
import { ControleQualiteService } from '../../../services/controle-qualite.service';
import { CertificationService } from '../../../services/certification.service';

import { GenererRapportDTO, RapportDTO, TypeRapport } from '../../../models/rapport.model';
import { ControleQualiteDTO } from '../../../models/controle-qualite.model';
import { CertificationDTO } from '../../../models/certification.model';

import { QualityHeader } from '../quality-header/quality-header';
import {
  extractApiErrorMessage,
  getStatutCertificationLabel,
  getStatutControleLabel,
  getTypeControleLabel,
  getTypeRapportLabel
} from '../quality-labels';

@Component({
  selector: 'app-quality-reports',
  standalone: true,
  imports: [CommonModule, FormsModule, QualityHeader],
  templateUrl: './quality-reports.html',
  styleUrls: ['../quality-shared.css', './quality-reports.css']
})
export class QualityReports implements OnInit {
  private readonly rapportService = inject(RapportService);
  private readonly controleService = inject(ControleQualiteService);
  private readonly certificationService = inject(CertificationService);

  reports = signal<RapportDTO[]>([]);
  controls = signal<ControleQualiteDTO[]>([]);
  certifications = signal<CertificationDTO[]>([]);

  loading = signal(false);
  generating = signal(false);
  downloadingId = signal<number | null>(null);
  errorMessage = signal('');
  successMessage = signal('');

  // Filtres liste
  typeFilter = signal<'TOUS' | TypeRapport>('TOUS');
  responsibleFilter = signal<string>('');
  activeResponsibleFilter = signal<number | null>(null);

  // Formulaire de génération
  showGenerator = signal(false);
  generationType = signal<TypeRapport>('CONTROLE_QUALITE');
  generationResponsibleId = signal<number | null>(null);
  selectedIds = signal<number[]>([]);
  sourcesError = signal('');

  // Détails modale
  selectedReport = signal<RapportDTO | null>(null);
  detailLoading = signal(false);

  readonly reportTypeLabel = getTypeRapportLabel;
  readonly controlTypeLabel = getTypeControleLabel;
  readonly controlStatusLabel = getStatutControleLabel;
  readonly certificationStatusLabel = getStatutCertificationLabel;

  filteredReports = computed(() => {
    const type = this.typeFilter();
    return [...this.reports()]
      .filter(r => type === 'TOUS' || r.typeRapport === type)
      .sort((a, b) => {
        const diff = new Date(b.dateGeneration).getTime() - new Date(a.dateGeneration).getTime();
        return Number.isNaN(diff) || diff === 0 ? b.idRapport - a.idRapport : diff;
      });
  });

  availableItemsCount = computed(() =>
    this.generationType() === 'CONTROLE_QUALITE'
      ? this.controls().length
      : this.certifications().length
  );

  ngOnInit(): void {
    this.loadReports();
    this.loadSelectableSources();
  }

  loadReports(): void {
    this.loading.set(true);
    this.errorMessage.set('');
    this.activeResponsibleFilter.set(null);

    this.rapportService.getAll().subscribe({
      next: data => {
        this.reports.set(data);
        this.loading.set(false);
      },
      error: err => {
        this.errorMessage.set(
          extractApiErrorMessage(err, 'Impossible de charger la liste des rapports.')
        );
        this.loading.set(false);
      }
    });
  }

  filterByResponsible(): void {
    const raw = this.responsibleFilter().trim();
    if (!raw) {
      this.loadReports();
      return;
    }

    const id = Number(raw);
    if (!Number.isInteger(id) || id < 1) {
      this.errorMessage.set('Veuillez saisir un ID responsable valide (entier positif).');
      return;
    }

    this.loading.set(true);
    this.errorMessage.set('');

    this.rapportService.getByResponsible(id).subscribe({
      next: data => {
        this.reports.set(data);
        this.activeResponsibleFilter.set(id);
        this.loading.set(false);
      },
      error: err => {
        this.errorMessage.set(
          extractApiErrorMessage(err, `Erreur lors du chargement des rapports du responsable #${id}.`)
        );
        this.loading.set(false);
      }
    });
  }

  resetFilters(): void {
    this.typeFilter.set('TOUS');
    this.responsibleFilter.set('');
    this.loadReports();
  }

  toggleGenerator(): void {
    const nextState = !this.showGenerator();
    this.showGenerator.set(nextState);
    if (nextState) {
      this.selectedIds.set([]);
      this.loadSelectableSources();
    }
  }

  onGenerationTypeChange(type: TypeRapport): void {
    this.generationType.set(type);
    this.selectedIds.set([]);
  }

  isSelected(id: number): boolean {
    return this.selectedIds().includes(id);
  }

  toggleIdSelection(id: number): void {
    this.selectedIds.update(current =>
      current.includes(id) ? current.filter(item => item !== id) : [...current, id]
    );
  }

  selectAllAvailable(): void {
    if (this.generationType() === 'CONTROLE_QUALITE') {
      this.selectedIds.set(this.controls().map(c => c.idControle));
    } else {
      this.selectedIds.set(this.certifications().map(c => c.idCertification));
    }
  }

  clearSelection(): void {
    this.selectedIds.set([]);
  }

  generateReport(): void {
    this.errorMessage.set('');
    this.successMessage.set('');

    const respId = this.generationResponsibleId();
    if (!respId || !Number.isInteger(respId) || respId < 1) {
      this.errorMessage.set('Veuillez saisir un ID responsable valide pour générer le rapport.');
      return;
    }

    const ids = this.selectedIds();
    if (ids.length === 0) {
      this.errorMessage.set('Veuillez sélectionner au moins un élément à inclure dans le rapport.');
      return;
    }

    const dto: GenererRapportDTO = {
      idResponsable: respId,
      ids
    };

    this.generating.set(true);

    const request$ =
      this.generationType() === 'CONTROLE_QUALITE'
        ? this.rapportService.generateControlReport(dto)
        : this.rapportService.generateCertificationReport(dto);

    request$.subscribe({
      next: created => {
        this.generating.set(false);
        this.successMessage.set(
          `Rapport #${created.idRapport} (${this.reportTypeLabel(created.typeRapport)}) généré avec succès.`
        );
        this.selectedIds.set([]);
        this.showGenerator.set(false);
        this.loadReports();
      },
      error: err => {
        this.generating.set(false);
        this.errorMessage.set(
          extractApiErrorMessage(err, 'Erreur lors de la génération du rapport.')
        );
      }
    });
  }

  downloadPdf(report: RapportDTO): void {
    this.errorMessage.set('');
    this.downloadingId.set(report.idRapport);

    this.rapportService.downloadPdf(report.idRapport).subscribe({
      next: blob => {
        this.downloadingId.set(null);
        if (!blob || blob.size === 0) {
          this.errorMessage.set('Le fichier PDF retourné par le serveur est vide.');
          return;
        }

        const url = window.URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        const prefix =
          report.typeRapport === 'CONTROLE_QUALITE'
            ? 'rapport-controles'
            : 'rapport-certifications';
        link.download = `${prefix}-${report.idRapport}.pdf`;
        document.body.appendChild(link);
        link.click();
        document.body.removeChild(link);
        window.URL.revokeObjectURL(url);
      },
      error: err => {
        this.downloadingId.set(null);
        this.errorMessage.set(
          extractApiErrorMessage(
            err,
            `Impossible de télécharger le PDF du rapport #${report.idRapport}.`
          )
        );
      }
    });
  }

  openDetails(report: RapportDTO): void {
    this.selectedReport.set(report);
    this.detailLoading.set(true);

    this.rapportService.getById(report.idRapport).subscribe({
      next: fresh => {
        this.selectedReport.set(fresh);
        this.detailLoading.set(false);
      },
      error: () => {
        this.detailLoading.set(false);
      }
    });
  }

  closeDetails(): void {
    this.selectedReport.set(null);
  }

  private loadSelectableSources(): void {
    this.sourcesError.set('');

    forkJoin({
      controls: this.controleService.getAll().pipe(
        catchError(() => {
          this.sourcesError.set('Certaines listes sources (contrôles/certifications) n’ont pas pu être chargées.');
          return of([] as ControleQualiteDTO[]);
        })
      ),
      certifications: this.certificationService.getAll().pipe(
        catchError(() => {
          this.sourcesError.set('Certaines listes sources (contrôles/certifications) n’ont pas pu être chargées.');
          return of([] as CertificationDTO[]);
        })
      )
    }).subscribe(result => {
      this.controls.set(result.controls);
      this.certifications.set(result.certifications);
    });
  }
}
