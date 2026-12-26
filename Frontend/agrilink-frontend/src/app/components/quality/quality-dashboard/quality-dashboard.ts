import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { Observable, catchError, forkJoin, of } from 'rxjs';

import { ControleQualiteService } from '../../../services/controle-qualite.service';
import { CertificationService } from '../../../services/certification.service';
import { RapportService } from '../../../services/rapport.service';
import { SuiviRecolteService } from '../../../services/suivi-recolte.service';

import { ControleQualiteDTO } from '../../../models/controle-qualite.model';
import { CertificationDTO } from '../../../models/certification.model';
import { RapportDTO } from '../../../models/rapport.model';
import { SuiviRecolteQualiteDTO } from '../../../models/suivi-recolte.model';

import { QualityHeader } from '../quality-header/quality-header';
import {
  getDecisionLabel,
  getStatutCertificationLabel,
  getStatutControleLabel,
  getStatutSuiviLabel,
  getStatutSuiviTone,
  getTypeControleLabel
} from '../quality-labels';

type DashboardSection = 'controls' | 'certifications' | 'reports' | 'tracked';
interface SectionFailure {
  section: DashboardSection;
  status: number | null;
}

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
  private readonly suiviService = inject(SuiviRecolteService);

  controls = signal<ControleQualiteDTO[]>([]);
  certifications = signal<CertificationDTO[]>([]);
  reports = signal<RapportDTO[]>([]);
  trackedHarvests = signal<SuiviRecolteQualiteDTO[]>([]);

  loading = signal(true);
  hasError = signal(false);
  failedSections = signal<SectionFailure[]>([]);
  readonly failureDetails = computed(() => this.failedSections().map(({ section, status }) => {
    const label = {
      controls: 'Contrôles',
      certifications: 'Certifications',
      reports: 'Rapports',
      tracked: 'Récoltes reçues'
    }[section];
    return `${label} (${status === 0 ? 'connexion impossible' : status ?? 'erreur inconnue'})`;
  }).join(', '));

  sectionFailed(section: DashboardSection): boolean {
    return this.failedSections().some(failure => failure.section === section);
  }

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

  // Statistiques des suivis asynchrones MS2 -> MS6
  totalTracked = computed(() => this.trackedHarvests().length);

  recentTracked = computed(() =>
    [...this.trackedHarvests()]
      .sort((a, b) => {
        const diff = this.safeTime(b.dateDeclarationRecue) - this.safeTime(a.dateDeclarationRecue);
        return diff !== 0 ? diff : b.idSuivi - a.idSuivi;
      })
      .slice(0, 5)
  );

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
  readonly suiviStatusLabel = getStatutSuiviLabel;
  readonly suiviStatusTone = getStatutSuiviTone;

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
    this.failedSections.set([]);

    forkJoin({
      controls: this.loadSection('controls', this.controleService.getAll()),
      certifications: this.loadSection('certifications', this.certificationService.getAll()),
      reports: this.loadSection('reports', this.rapportService.getAll()),
      tracked: this.loadSection('tracked', this.suiviService.getAll())
    }).subscribe({
      next: result => {
        if (result.controls !== null) this.controls.set(result.controls);
        if (result.certifications !== null) this.certifications.set(result.certifications);
        if (result.reports !== null) this.reports.set(result.reports);
        if (result.tracked !== null) this.trackedHarvests.set(result.tracked);
        this.loading.set(false);
      },
      error: () => {
        this.hasError.set(true);
        this.loading.set(false);
      }
    });
  }

  private loadSection<T>(section: DashboardSection, request: Observable<T[]>): Observable<T[] | null> {
    return request.pipe(catchError((error: unknown) => {
      // An unavailable section must remain distinguishable from an empty result.
      this.failedSections.update(failures => [
        ...failures,
        { section, status: error instanceof HttpErrorResponse ? error.status : null }
      ]);
      this.hasError.set(true);
      return of(null);
    }));
  }
}
