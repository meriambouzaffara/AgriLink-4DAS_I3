import { Injectable, signal, computed, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import {
  BesoinClient,
  AnnonceCollecte,
  PropositionRecolte,
  CooperativeProfile,
  StatutBesoin,
  StatutAnnonce,
  StatutProposition
} from '../models/cooperative.model';
import { MS1_API_CONFIG } from '../config/ms1-api.config';
import { AuthService } from './auth.service';
import { EMPTY, catchError, forkJoin, tap } from 'rxjs';

@Injectable({
  providedIn: 'root'
})
export class CooperativeService {
  private http = inject(HttpClient);
  private authService = inject(AuthService);
  private readonly baseUrl = `${MS1_API_CONFIG.gatewayBaseUrl}/api/ms5`;
  readonly apiError = signal<string | null>(null);

  allCooperatives = signal<CooperativeProfile[]>([
    {
      id: 1,
      nom: 'Coopérative AgriLink',
      region: 'Tunisie',
      responsable: 'Responsable Coopérative',
      telephone: '+216 00 000 000',
      depotAdresse: 'Dépôt Principal',
      capaciteStockageKg: 500000
    }
  ]);

  currentCoopId = signal<number>(1);

  // Cache des noms users : Map<internalId, fullName>
  private usersCache = new Map<number, string>();

  cooperativeProfile = computed(() => {
    return this.allCooperatives().find(c => c.id === this.currentCoopId()) || this.allCooperatives()[0];
  });

  setCooperative(id: number): void {
    this.currentCoopId.set(Number(id));
  }

  getUserName(id: number): string {
    return this.usersCache.get(id) ?? `Client #${id}`;
  }

  besoins = signal<BesoinClient[]>([]);
  annonces = signal<AnnonceCollecte[]>([]);
  propositions = signal<PropositionRecolte[]>([]);
  produits = signal<{ id: string; designation: string; categorie: string }[]>([]);
  recoltes = signal<{ id: string; description: string; quantiteDisponible: number; dateDisponibilite: string }[]>([]);

  activeAnnonces = computed(() => this.annonces());
  activePropositions = computed(() => this.propositions());

  kpiStats = computed(() => {
    const allAnnonces = this.annonces();
    const allProps = this.propositions();
    const allBesoins = this.besoins();

    const annoncesOuvertes = allAnnonces.filter(a => a.statut === 'OUVERTE').length;
    const totalObjectifKg = allAnnonces.reduce((sum, a) => sum + Number(a.quantiteObjectif), 0);
    const totalCollecteKg = allAnnonces.reduce((sum, a) => sum + Number(a.quantiteAcceptee), 0);
    const tauxCouverture = totalObjectifKg > 0 ? Math.round((totalCollecteKg / totalObjectifKg) * 100) : 0;
    const besoinsSatisfaits = allBesoins.filter(b => b.statut === 'SATISFAIT').length;
    const propositionsEnAttente = allProps.filter(p => p.statut === 'EN_ATTENTE').length;

    return {
      annoncesOuvertes,
      totalObjectifKg,
      totalCollecteKg,
      tauxCouverture,
      besoinsSatisfaits,
      totalBesoins: allBesoins.length,
      propositionsEnAttente
    };
  });

  constructor() {
    this.refreshFromBackend();
  }

  refreshFromBackend(): void {
    this.apiError.set(null);
    const role = this.authService.currentRole();
    if (!role) {
      this.apiError.set('Connectez-vous pour acceder aux donnees cooperatives.');
      return;
    }

    // Charger user + produits en parallèle, puis données MS5
    const userMe$ = this.http.get<any>(`/api/ms1/users/me`).pipe(
      catchError(() => [null])
    );
    const produits$ = this.http.get<any[]>('/api/ms2/products').pipe(
      catchError(() => {
        // Fallback: appel direct MS2 si Gateway ne route pas MS2
        return this.http.get<any[]>('http://localhost:8082/api/ms2/products').pipe(
          catchError(() => [[]])
        );
      })
    );

    forkJoin({ user: userMe$, produits: produits$ }).subscribe(({ user, produits }) => {
      // Mettre le user en cache
      if (user?.id) {
        const name = `${user.firstName ?? ''} ${user.lastName ?? ''}`.trim() || `User #${user.id}`;
        this.usersCache.set(user.id, name);
      }
      // Mettre les produits en cache
      this.produits.set((produits as any[] ?? []).map((p: any) => ({
        id: p.id, designation: p.designation, categorie: p.categorie
      })));

      // Maintenant charger les données MS5 avec cache prêt
      if (['CLIENT', 'RESPONSABLE_COOPERATIVE', 'ADMIN'].includes(role)) {
        this.loadBesoins();
      }
      if (['CLIENT', 'AGRICULTEUR', 'RESPONSABLE_COOPERATIVE', 'ADMIN'].includes(role)) {
        setTimeout(() => this.loadAnnonces(), 200);
      }
      if (['AGRICULTEUR', 'RESPONSABLE_COOPERATIVE', 'ADMIN'].includes(role)) {
        setTimeout(() => this.loadPropositions(), 400);
      }
    });
  }

  private loadBesoins(): void {
    this.http.get<any[]>(`${this.baseUrl}/besoins`).pipe(
      tap(items => this.besoins.set(items.map(b => this.mapBesoin(b)))),
      catchError(error => this.handleApiError(error))
    ).subscribe();
  }

  private loadAnnonces(): void {
    this.http.get<any[]>(`${this.baseUrl}/annonces-collecte`).pipe(
      tap(items => this.annonces.set(items.map(a => this.mapAnnonce(a)))),
      catchError(error => this.handleApiError(error))
    ).subscribe();
  }

  private loadPropositions(): void {
    this.http.get<any[]>(`${this.baseUrl}/propositions`).pipe(
      tap(items => this.propositions.set(items.map(p => this.mapProposition(p)))),
      catchError(error => this.handleApiError(error))
    ).subscribe();
  }

  loadProduits(): void {
    this.http.get<any[]>('/api/ms2/products').pipe(
      catchError(() => this.http.get<any[]>('http://localhost:8082/api/ms2/products').pipe(catchError(() => [[]]))),
      tap(items => this.produits.set(
        (items as any[]).map(p => ({ id: p.id, designation: p.designation, categorie: p.categorie }))
      ))
    ).subscribe();
  }

  loadRecoltes(): void {
    const session = this.authService.session();
    if (!session?.keycloakId) return;
    const url = `/api/ms2/recoltes?agriculteurId=${session.keycloakId}`;
    this.http.get<any[]>(url).pipe(
      catchError(() => this.http.get<any[]>(`http://localhost:8082${url.replace('/api/ms2', '/api/ms2')}`).pipe(catchError(() => [[]]))),
      tap(items => this.recoltes.set(
        (items as any[]).map(r => ({
          id: r.id,
          description: r.description || 'Récolte sans description',
          quantiteDisponible: r.quantiteDisponible,
          dateDisponibilite: r.dateDisponibilite
        }))
      ))
    ).subscribe();
  }

  // ==========================================
  // MAPPERS alignes sur les DTOs Java
  // ==========================================

  private mapBesoin(b: any): BesoinClient {
    const statut = (b.statut === 'EN_ATTENTE' || b.statut === 'PRIS_EN_CHARGE')
      ? 'SOUMIS' : (b.statut as StatutBesoin);

    const produit = this.produits().find(p => p.id === String(b.productId));
    const productNom = produit ? produit.designation : `Produit inconnu`;
    const clientNom = this.usersCache.get(b.clientId) ?? `Client #${b.clientId}`;

    return {
      id: b.id,
      clientId: b.clientId,
      clientNom,
      productId: String(b.productId),
      productNom,
      quantiteDemandee: Number(b.quantiteDemandee),
      dateSouhaitee: b.dateSouhaitee ? String(b.dateSouhaitee).split('T')[0] : '',
      description: b.description ?? '',
      statut: statut as StatutBesoin,
      dateCreation: b.dateCreation ? String(b.dateCreation).split('T')[0] : undefined
    };
  }

  private mapAnnonce(a: any): AnnonceCollecte {
    // Chercher le besoin associé pour afficher le vrai nom du produit
    const besoin = this.besoins().find(b => b.id === a.besoinId);
    return {
      id: a.id,
      besoinId: a.besoinId,
      responsableId: a.responsableId,
      quantiteObjectif: Number(a.quantiteObjectif),
      quantiteAcceptee: Number(a.quantiteAcceptee ?? 0),
      datePublication: a.datePublication ? String(a.datePublication).split('T')[0] : undefined,
      dateLimite: a.dateLimite ? String(a.dateLimite).split('T')[0] : '',
      description: a.description ?? '',
      statut: a.statut as StatutAnnonce,
      propositionsCount: a.nombrePropositions ?? 0,
      besoinInfo: besoin ? {
        produitNom: besoin.productNom,
        clientNom: besoin.clientNom,
        quantiteInitiale: besoin.quantiteDemandee
      } : undefined
    };
  }

  private mapProposition(p: any): PropositionRecolte {
    // Chercher l'annonce pour afficher un titre lisible
    const annonce = this.annonces().find(a => a.id === p.annonceId);
    const produitNom = annonce?.besoinInfo?.produitNom ?? `Campagne #${p.annonceId}`;

    // Nom de l'agriculteur depuis le cache
    const agriculteurNom = this.usersCache.get(p.agriculteurId) ?? `Agriculteur #${p.agriculteurId}`;

    return {
      id: p.id,
      annonceId: p.annonceId,
      annonceTitre: `${produitNom} — Campagne #${p.annonceId}`,
      agriculteurId: p.agriculteurId,
      agriculteurNom,
      recolteId: String(p.recolteId),
      quantiteProposee: Number(p.quantiteProposee),
      quantiteAcceptee: p.quantiteAcceptee != null ? Number(p.quantiteAcceptee) : undefined,
      quantiteRecue: p.quantiteRecue != null ? Number(p.quantiteRecue) : undefined,
      dateProposition: p.dateProposition,
      dateReception: p.dateReception,
      statut: p.statut as StatutProposition,
      commentaire: p.commentaire
    };
  }

  private handleApiError(error: unknown) {
    if (error instanceof HttpErrorResponse) {
      const detail = typeof error.error?.detail === 'string'
        ? error.error.detail
        : (typeof error.error?.message === 'string' ? error.error.message : null);
      const message = error.status === 0
        ? 'Impossible de joindre MS5. Verifiez que Gateway (9000) et MS5 (8085) sont demarres.'
        : error.status === 401 ? 'Session expiree. Reconnectez-vous.'
        : error.status === 403 ? (detail || 'Acces refuse.')
        : error.status === 400 ? (detail || 'Donnees invalides.')
        : error.status === 503 ? 'MS5 ne peut pas joindre MS1 ou MS2.'
        : detail || `Erreur HTTP ${error.status}`;
      this.apiError.set(message);
    } else {
      this.apiError.set('Erreur inattendue.');
    }
    return EMPTY;
  }

  // ==========================================
  // ACTIONS BESOINS
  // ==========================================
  createBesoin(data: { productId: string; quantiteDemandee: number; dateSouhaitee: string; description?: string; }): void {
    const uuidRegex = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
    if (!uuidRegex.test(data.productId)) {
      this.apiError.set('Le productId doit etre un UUID valide (ex: 018f3c2a-8f5b-7a13-8b12-9b1d8a7f0301).');
      return;
    }
    this.apiError.set(null);
    this.http.post<any>(`${this.baseUrl}/besoins`, {
      productId: data.productId,
      quantiteDemandee: data.quantiteDemandee,
      dateSouhaitee: data.dateSouhaitee,
      description: data.description
    }).pipe(
      tap(saved => this.besoins.update(list => [this.mapBesoin(saved), ...list])),
      catchError(error => this.handleApiError(error))
    ).subscribe();
  }

  annulerBesoin(id: number): void {
    this.apiError.set(null);
    this.http.patch(`${this.baseUrl}/besoins/${id}/annuler`, {}).pipe(
      tap(() => this.besoins.update(list =>
        list.map(b => b.id === id ? { ...b, statut: 'ANNULE' as StatutBesoin } : b)
      )),
      catchError(error => this.handleApiError(error))
    ).subscribe();
  }

  // ==========================================
  // ACTIONS ANNONCES
  // ==========================================
  createAnnonce(data: { besoinId: number; quantiteObjectif: number; dateLimite: string; description: string; besoinInfo?: any; }): void {
    this.apiError.set(null);
    this.http.post<any>(`${this.baseUrl}/annonces-collecte`, {
      besoinId: data.besoinId,
      quantiteObjectif: data.quantiteObjectif,
      dateLimite: data.dateLimite,
      description: data.description
    }).pipe(
      tap(saved => {
        const a = this.mapAnnonce(saved);
        a.besoinInfo = data.besoinInfo;
        this.annonces.update(list => [a, ...list]);
        this.besoins.update(list =>
          list.map(b => b.id === data.besoinId ? { ...b, statut: 'EN_COLLECTE' as StatutBesoin } : b)
        );
      }),
      catchError(error => this.handleApiError(error))
    ).subscribe();
  }

  cloturerAnnonce(id: number): void {
    this.apiError.set(null);
    this.http.patch(`${this.baseUrl}/annonces-collecte/${id}/cloturer`, {}).pipe(
      tap(() => this.annonces.update(list =>
        list.map(a => a.id === id ? { ...a, statut: 'CLOTUREE' as StatutAnnonce } : a)
      )),
      catchError(error => this.handleApiError(error))
    ).subscribe();
  }

  // ==========================================
  // ACTIONS PROPOSITIONS
  // ==========================================
  submitProposition(data: { annonceId: number; recolteId: string; quantiteProposee: number; commentaire?: string; }): void {
    const uuidRegex = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
    if (!uuidRegex.test(data.recolteId)) {
      this.apiError.set('Le recolteId doit etre un UUID valide (ex: 018f3c2a-8f5b-7a13-8b12-9b1d8a7f0301).');
      return;
    }
    this.apiError.set(null);
    this.http.post<any>(`${this.baseUrl}/annonces-collecte/${data.annonceId}/propositions`, {
      recolteId: data.recolteId,
      quantiteProposee: data.quantiteProposee,
      commentaire: data.commentaire
    }).pipe(
      tap(saved => {
        this.propositions.update(list => [this.mapProposition(saved), ...list]);
        this.annonces.update(list =>
          list.map(a => a.id === data.annonceId
            ? { ...a, propositionsCount: (a.propositionsCount || 0) + 1 } : a)
        );
      }),
      catchError(error => this.handleApiError(error))
    ).subscribe();
  }

  traiterDecision(id: number, statut: 'ACCEPTEE' | 'ACCEPTEE_PARTIELLEMENT' | 'REFUSEE', quantiteAcceptee?: number): void {
    const existing = this.propositions().find(p => p.id === id);
    const resolvedQty = statut === 'REFUSEE' ? 0
      : (quantiteAcceptee && quantiteAcceptee > 0 ? quantiteAcceptee : (existing?.quantiteProposee || 0));
    const resolvedStatut: StatutProposition =
      statut === 'ACCEPTEE' && existing && resolvedQty < existing.quantiteProposee
        ? 'ACCEPTEE_PARTIELLEMENT' : statut;

    this.apiError.set(null);
    this.http.patch<any>(`${this.baseUrl}/propositions/${id}/decision`,
      { statut: resolvedStatut, quantiteAcceptee: resolvedQty }
    ).pipe(
      tap(saved => {
        this.propositions.update(list =>
          list.map(p => p.id === id ? this.mapProposition({ ...p, ...saved }) : p)
        );
        this.recalculerAnnonceQuantite(id);
      }),
      catchError(error => this.handleApiError(error))
    ).subscribe();
  }

  enregistrerReception(id: number, quantiteRecue: number): void {
    this.apiError.set(null);
    this.http.patch<any>(`${this.baseUrl}/propositions/${id}/reception`, { quantiteRecue }).pipe(
      tap(() => {
        // Recharger tout depuis le backend pour avoir le vrai statut SATISFAIT
        this.refreshFromBackend();
      }),
      catchError(error => this.handleApiError(error))
    ).subscribe();
  }

  private recalculerAnnonceQuantite(propId: number): void {
    const prop = this.propositions().find(p => p.id === propId);
    if (!prop) return;
    const totalAcceptee = this.propositions()
      .filter(p => p.annonceId === prop.annonceId &&
        ['ACCEPTEE', 'ACCEPTEE_PARTIELLEMENT', 'RECUE', 'RECUE_PARTIELLEMENT'].includes(p.statut))
      .reduce((sum, p) => sum + (p.quantiteAcceptee || 0), 0);
    this.annonces.update(list =>
      list.map(a => a.id === prop.annonceId ? {
        ...a,
        quantiteAcceptee: totalAcceptee,
        statut: (totalAcceptee >= a.quantiteObjectif && a.statut === 'OUVERTE')
          ? 'OBJECTIF_ATTEINT' as StatutAnnonce : a.statut
      } : a)
    );
  }

  private verifierSatisfactionBesoin(propId: number): void {
    const prop = this.propositions().find(p => p.id === propId);
    if (!prop) return;
    const annonce = this.annonces().find(a => a.id === prop.annonceId);
    if (!annonce) return;
    const totalRecu = this.propositions()
      .filter(p => p.annonceId === prop.annonceId)
      .reduce((sum, p) => sum + (p.quantiteRecue || 0), 0);
    const besoin = this.besoins().find(b => b.id === annonce.besoinId);
    if (besoin && totalRecu >= besoin.quantiteDemandee) {
      this.besoins.update(list =>
        list.map(b => b.id === besoin.id ? { ...b, statut: 'SATISFAIT' as StatutBesoin } : b)
      );
    }
  }
}
