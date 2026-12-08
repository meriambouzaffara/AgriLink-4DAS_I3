import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { catchError, forkJoin, of } from 'rxjs';

import { ControleQualiteService } from '../../../services/controle-qualite.service';
import { CertificationService } from '../../../services/certification.service';
import { RapportService } from '../../../services/rapport.service';

import { ControleQualiteDTO } from '../../../models/controle-qualite.model';
import { CertificationDTO } from '../../../models/certification.model';
import { RapportDTO } from '../../../models/rapport.model';

import { QualityHeader } from '../quality-header/quality-header';
import {
  getDecisionLabel,
  getStatutCertificationLabel,
  getStatutControleLabel,
  getTypeControleLabel
} from '../quality-labels';

@Component({
  selector: 'app-quality-dashboard',
  standalone: true,
  imports: [CommonModule, RouterModule, QualityHeader],
  templateUrl: './quality-dashboard.html',
  styleUrls: ['../quality-shared.css', './quality-dashboard.css']
})
export class QualityDashboard implements OnInit {
  private readonly controleService = inject(ControleQualiteService);
  private readonly certificationService = inject(CertificationService);
  private readonly rapportService = inject(RapportService);

  controls = signal<ControleQualiteDTO[]>([]);
  certifications = signal<CertificationDTO[]>([]);
  reports = signal<RapportDTO[]>([]);

  loading = signal(true);
  hasError = signal(false);

  // Statistiques des contrôles
  totalControls = computed(() => this.controls().length);

  controlsInProgress = computed(() =>
    this.controls().filter(c => c.statut === 'EN_COURS').length
  );

  completedControls = computed(() =>
    this.controls().filter(c => c.statut === 'TERMINE').length
  );

  cancelledControls = computed(() =>
    this.controls().filter(c => c.statut === 'ANNULE').length
  );

  // Statistiques des certifications
  totalCertifications = computed(() => this.certifications().length);

  validCertifications = computed(() =>
    this.certifications().filter(c => c.statut === 'VALIDEE').length
  );

  expiredCertifications = computed(() =>
    this.certifications().filter(c => c.statut === 'EXPIREE').length
  );

  archivedCertifications = computed(() =>
    this.certifications().filter(c => c.statut === 'ARCHIVEE').length
  );

  // Statistiques des rapports
  totalReports = computed(() => this.reports().length);

  // Derniers contrôles
  recentControls = computed(() =>
    [...this.controls()]
      .sort((a, b) => {
        const diff = this.safeTime(b.dateControle) - this.safeTime(a.dateControle);
        return diff !== 0 ? diff : b.idControle - a.idControle;
      })
      .slice(0, 5)
  );

  // Dernières certifications
  recentCertifications = computed(() =>
    [...this.certifications()]
      .sort((a, b) => {
        const diff = this.safeTime(b.dateDelivrance) - this.safeTime(a.dateDelivrance);
        return diff !== 0 ? diff : b.idCertification - a.idCertification;
      })
      .slice(0, 5)
  );

  readonly typeLabel = getTypeControleLabel;
  readonly decisionLabel = getDecisionLabel;
  readonly controlStatusLabel = getStatutControleLabel;
  readonly certificationStatusLabel = getStatutCertificationLabel;

  ngOnInit(): void {
    this.loadDashboard();
  }

  refresh(): void {
    this.loadDashboard();
  }

  private safeTime(dateStr: string | null | undefined): number {
    if (!dateStr) {
      return 0;
    }
    const time = new Date(dateStr).getTime();
    return Number.isNaN(time) ? 0 : time;
  }

  private loadDashboard(): void {
    this.loading.set(true);
    this.hasError.set(false);

    forkJoin({
      controls: this.controleService.getAll().pipe(
        catchError(error => {
          console.error('Erreur chargement contrôles:', error);
          this.hasError.set(true);
          return of([] as ControleQualiteDTO[]);
        })
      ),
      certifications: this.certificationService.getAll().pipe(
        catchError(error => {
          console.error('Erreur chargement certifications:', error);
          this.hasError.set(true);
          return of([] as CertificationDTO[]);
        })
      ),
      reports: this.rapportService.getAll().pipe(
        catchError(error => {
          console.error('Erreur chargement rapports:', error);
          this.hasError.set(true);
          return of([] as RapportDTO[]);
        })
      )
    }).subscribe({
      next: result => {
        this.controls.set(result.controls);
        this.certifications.set(result.certifications);
        this.reports.set(result.reports);
        this.loading.set(false);
      },
      error: error => {
        console.error('Erreur dashboard qualité:', error);
        this.hasError.set(true);
        this.loading.set(false);
      }
    });
  }
}
