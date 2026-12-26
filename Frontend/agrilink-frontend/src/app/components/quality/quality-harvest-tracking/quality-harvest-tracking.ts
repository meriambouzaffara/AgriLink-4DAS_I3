import { Component, computed, inject, OnDestroy, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { RouterModule } from '@angular/router';
import { catchError, forkJoin, of } from 'rxjs';

import { SuiviRecolteService } from '../../../services/suivi-recolte.service';
import { CertificationService } from '../../../services/certification.service';
import { MS2_API_CONFIG } from '../../../config/ms2-api.config';
import { Ms2Categorie, ProduitReponseDTO } from '../../../models/ms2.model';
import { RecolteCertificationDTO } from '../../../models/certification.model';
import { StatutSuiviQualite, SuiviRecolteQualiteDTO } from '../../../models/suivi-recolte.model';
import { TypeControle } from '../../../models/controle-qualite.model';
import { QualityHeader } from '../quality-header/quality-header';
import {
  extractApiErrorMessage,
  getNextControlTypeForSuivi,
  getStatutSuiviLabel,
  getStatutSuiviTone,
  getTypeControleLabel,
  isSuiviControlled
} from '../quality-labels';

type StatusGroupFilter = 'TOUS' | 'WAITING' | 'PROGRESS' | 'DANGER' | 'VALIDATED';

const CATEGORY_LABELS: Record<Ms2Categorie, string> = {
  FRUIT: 'Fruit',
  LEGUME: 'Légume',
  CEREALE: 'Céréale',
  OLEAGINEUX: 'Oléagineux',
  PLANTE_AROMATIQUE: 'Plante aromatique',
  AUTRE: 'Autre'
};

@Component({
  selector: 'app-quality-harvest-tracking',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, QualityHeader],
  templateUrl: './quality-harvest-tracking.html',
  styleUrls: ['../quality-shared.css', './quality-harvest-tracking.css']
})
export class QualityHarvestTracking implements OnInit, OnDestroy {
  private readonly service = inject(SuiviRecolteService);
  private readonly certificationService = inject(CertificationService);
  private readonly http = inject(HttpClient);

  private pollingHandle: ReturnType<typeof setInterval> | null = null;
  private copiedTimer: ReturnType<typeof setTimeout> | null = null;
  private readonly pollingIntervalMs = 10000;

  suivis = signal<SuiviRecolteQualiteDTO[]>([]);
  productsById = signal<Record<string, ProduitReponseDTO>>({});
  harvestsById = signal<Record<string, RecolteCertificationDTO>>({});

  loading = signal(false);
  errorMessage = signal('');
  lastUpdatedAt = signal<Date | null>(null);
  autoRefresh = signal(false);
  copiedKey = signal<string | null>(null);

  // Filtres
  searchTerm = signal('');
  groupFilter = signal<StatusGroupFilter>('TOUS');
  statutFilter = signal<'TOUS' | StatutSuiviQualite>('TOUS');

  // Recherche ciblée par référence de récolte
  lookupRecolteId = signal('');
  lookupLoading = signal(false);
  lookupError = signal('');
  lookupResult = signal<SuiviRecolteQualiteDTO | null>(null);
  lookupQueried = signal(false);

  // Modale de détails
  selectedSuivi = signal<SuiviRecolteQualiteDTO | null>(null);

  readonly statutLabel = getStatutSuiviLabel;
  readonly statutTone = getStatutSuiviTone;
  readonly typeLabel = getTypeControleLabel;

  readonly availableStatuses = computed<StatutSuiviQualite[]>(() => {
    const unique = new Set<StatutSuiviQualite>(this.suivis().map(item => item.statutSuivi));
    return [...unique];
  });

  readonly totalCount = computed(() => this.suivis().length);
  readonly waitingCount = computed(() =>
    this.suivis().filter(s => this.statutTone(s.statutSuivi) === 'waiting').length
  );
  readonly inProgressCount = computed(() =>
    this.suivis().filter(s => this.statutTone(s.statutSuivi) === 'progress').length
  );
  readonly nonCompliantCount = computed(() =>
    this.suivis().filter(s => this.statutTone(s.statutSuivi) === 'danger').length
  );
  readonly validatedCount = computed(() =>
    this.suivis().filter(s => this.statutTone(s.statutSuivi) === 'validated').length
  );

  readonly filteredSuivis = computed(() => {
    const query = this.searchTerm().trim().toLowerCase();
    const group = this.groupFilter();
    const statut = this.statutFilter();

    return this.suivis().filter(suivi => {
      const tone = this.statutTone(suivi.statutSuivi);
      const matchesGroup =
        group === 'TOUS' ||
        (group === 'WAITING' && tone === 'waiting') ||
        (group === 'PROGRESS' && tone === 'progress') ||
        (group === 'DANGER' && tone === 'danger') ||
        (group === 'VALIDATED' && tone === 'validated');

      const matchesStatut = statut === 'TOUS' || suivi.statutSuivi === statut;

      const productName = this.productName(suivi).toLowerCase();
      const category = this.productCategory(suivi).toLowerCase();
      const description = (this.harvestDescription(suivi) ?? '').toLowerCase();
      const remark = this.cleanObservation(suivi.observationsInitiales).toLowerCase();
      const producer = this.producerFullName(suivi).toLowerCase();
      const producerPhone = (suivi.agriculteurPhone ?? '').toLowerCase();
      const producerAddress = (suivi.agriculteurAddress ?? '').toLowerCase();

      const matchesSearch =
        !query ||
        String(suivi.idSuivi).includes(query) ||
        suivi.recolteId.toLowerCase().includes(query) ||
        suivi.productId.toLowerCase().includes(query) ||
        suivi.agriculteurId.toLowerCase().includes(query) ||
        productName.includes(query) ||
        category.includes(query) ||
        description.includes(query) ||
        remark.includes(query) ||
        producer.includes(query) ||
        producerPhone.includes(query) ||
        producerAddress.includes(query) ||
        this.statutLabel(suivi.statutSuivi).toLowerCase().includes(query);

      return matchesGroup && matchesStatut && matchesSearch;
    });
  });

  ngOnInit(): void {
    this.loadSuivis();
    this.loadReferenceCatalog();
  }

  ngOnDestroy(): void {
    this.stopPolling();
    if (this.copiedTimer !== null) {
      clearTimeout(this.copiedTimer);
    }
  }

  loadSuivis(silent = false): void {
    if (!silent) {
      this.loading.set(true);
    }
    this.errorMessage.set('');

    this.service.getAll().subscribe({
      next: items => {
        this.suivis.set(items ?? []);
        this.lastUpdatedAt.set(new Date());
        this.loading.set(false);
        if (silent) {
          this.loadReferenceCatalog();
        }
      },
      error: err => {
        this.loading.set(false);
        this.errorMessage.set(
          extractApiErrorMessage(
            err,
            'Impossible de charger les déclarations de récoltes.'
          )
        );
      }
    });
  }

  private loadReferenceCatalog(): void {
    forkJoin({
      products: this.http
        .get<ProduitReponseDTO[]>(MS2_API_CONFIG.productsUrl)
        .pipe(catchError(() => of([] as ProduitReponseDTO[]))),
      harvests: this.certificationService
        .getHarvests()
        .pipe(catchError(() => of([] as RecolteCertificationDTO[])))
    }).subscribe(({ products, harvests }) => {
      const productMap: Record<string, ProduitReponseDTO> = {};
      for (const product of products ?? []) {
        if (product?.id) {
          productMap[product.id] = product;
        }
      }
      this.productsById.set(productMap);

      const harvestMap: Record<string, RecolteCertificationDTO> = {};
      for (const harvest of harvests ?? []) {
        if (harvest?.id) {
          harvestMap[harvest.id] = harvest;
        }
      }
      this.harvestsById.set(harvestMap);
    });
  }

  toggleAutoRefresh(): void {
    const nextState = !this.autoRefresh();
    this.autoRefresh.set(nextState);
    if (nextState) {
      this.loadSuivis(true);
      this.pollingHandle = setInterval(() => this.loadSuivis(true), this.pollingIntervalMs);
    } else {
      this.stopPolling();
    }
  }

  private stopPolling(): void {
    if (this.pollingHandle !== null) {
      clearInterval(this.pollingHandle);
      this.pollingHandle = null;
    }
  }

  resetFilters(): void {
    this.searchTerm.set('');
    this.groupFilter.set('TOUS');
    this.statutFilter.set('TOUS');
  }

  lookupByRecolteId(): void {
    const targetId = this.lookupRecolteId().trim();
    this.lookupError.set('');
    this.lookupResult.set(null);

    if (!targetId) {
      this.lookupError.set('Veuillez saisir une référence de récolte.');
      return;
    }

    const refRegex = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
    if (!refRegex.test(targetId)) {
      this.lookupError.set('La référence saisie n’est pas dans un format valide.');
      return;
    }

    this.lookupLoading.set(true);
    this.lookupQueried.set(true);

    this.service.getByRecolteId(targetId).subscribe({
      next: item => {
        this.lookupResult.set(item);
        this.lookupLoading.set(false);
      },
      error: err => {
        this.lookupLoading.set(false);
        this.lookupError.set(
          extractApiErrorMessage(
            err,
            'Aucun suivi qualité trouvé pour cette récolte.'
          )
        );
      }
    });
  }

  clearLookup(): void {
    this.lookupRecolteId.set('');
    this.lookupResult.set(null);
    this.lookupError.set('');
    this.lookupQueried.set(false);
  }

  openDetails(suivi: SuiviRecolteQualiteDTO): void {
    this.selectedSuivi.set(suivi);
  }

  closeDetails(): void {
    this.selectedSuivi.set(null);
  }

  productName(suivi: SuiviRecolteQualiteDTO): string {
    const product = this.productsById()[suivi.productId];
    return product?.designation?.trim() || 'Produit agricole';
  }

  productCategory(suivi: SuiviRecolteQualiteDTO): string {
    const cat = this.productsById()[suivi.productId]?.categorie;
    return cat ? (CATEGORY_LABELS[cat] ?? cat) : '';
  }

  productImage(suivi: SuiviRecolteQualiteDTO): string | null {
    return this.productsById()[suivi.productId]?.imageUrl ?? null;
  }

  productDescription(suivi: SuiviRecolteQualiteDTO): string | null {
    const desc = this.productsById()[suivi.productId]?.description?.trim();
    return desc || null;
  }

  harvestDescription(suivi: SuiviRecolteQualiteDTO): string | null {
    const desc = this.harvestsById()[suivi.recolteId]?.description?.trim();
    return desc || null;
  }

  producerFullName(suivi: SuiviRecolteQualiteDTO): string {
    const full = [suivi.agriculteurFirstName, suivi.agriculteurLastName]
      .filter(part => !!part?.trim())
      .join(' ');
    return full || 'Producteur';
  }

  producerInitials(suivi: SuiviRecolteQualiteDTO): string {
    const first = suivi.agriculteurFirstName?.trim().charAt(0) ?? '';
    const last = suivi.agriculteurLastName?.trim().charAt(0) ?? '';
    return (first + last).toUpperCase() || 'PR';
  }

  producerStatusLabel(status: string | null | undefined): string {
    if (!status) return 'Non renseigné';
    return status === 'ACTIVE' ? 'Compte actif' : status === 'INACTIVE' ? 'Compte inactif' : status;
  }

  shortRef(value: string | null | undefined): string {
    if (!value) return '—';
    const trimmed = value.trim();
    if (trimmed.length <= 13) return trimmed;
    return `${trimmed.slice(0, 8)}…${trimmed.slice(-4)}`;
  }

  cleanObservation(text: string | null | undefined): string {
    if (!text) return '';
    const cleaned = text
      .replace(/\s*reçue?\s+de\s+MS\d+/gi, ' reçue')
      .replace(/\s*via\s+RabbitMQ/gi, '')
      .replace(/\s*\(MS\d+(?:\s*\/\s*MS\d+)?\)/gi, '')
      .replace(/\s*de\s+manière\s+asynchrone/gi, '')
      .replace(/\s*-\s*/g, ' — ')
      .replace(/\s{2,}/g, ' ')
      .trim();
    return cleaned;
  }

  copyReference(value: string, key: string): void {
    if (!value || !navigator?.clipboard) return;
    navigator.clipboard.writeText(value).then(() => {
      this.copiedKey.set(key);
      if (this.copiedTimer !== null) {
        clearTimeout(this.copiedTimer);
      }
      this.copiedTimer = setTimeout(() => this.copiedKey.set(null), 1800);
    }).catch(() => {
      // Ignore clipboard failures in restricted browser contexts.
    });
  }

  nextControlType(suivi: SuiviRecolteQualiteDTO): TypeControle | null {
    return getNextControlTypeForSuivi(suivi.statutSuivi);
  }

  badgeClass(statut: StatutSuiviQualite): string {
    return `status-badge status-suivi-${this.statutTone(statut)}`;
  }

  isControlled(suivi: SuiviRecolteQualiteDTO): boolean {
    return isSuiviControlled(suivi.statutSuivi);
  }

  controlStateLabel(suivi: SuiviRecolteQualiteDTO): string {
    return this.isControlled(suivi) ? 'Contrôlé' : "N'est pas contrôlé";
  }

  controlQueryParams(suivi: SuiviRecolteQualiteDTO): Record<string, string> {
    const nextType = this.nextControlType(suivi);
    return nextType
      ? { recolteId: suivi.recolteId, typeControle: nextType }
      : { recolteId: suivi.recolteId };
  }
}
