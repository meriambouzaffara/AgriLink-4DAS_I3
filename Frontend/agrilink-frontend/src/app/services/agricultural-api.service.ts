import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { MS2_API_CONFIG } from '../config/ms2-api.config';
import {
  Ms2Categorie,
  Ms2StatutRecolte,
  OffreCreationDTO,
  OffreReponseDTO,
  ProduitCreationDTO,
  ProduitReponseDTO,
  RecolteCreationDTO,
  RecolteReponseDTO,
  SpringPage,
} from '../models/ms2.model';

@Injectable({
  providedIn: 'root',
})
export class AgriculturalApiService {
  private readonly http = inject(HttpClient);

  // ==========================================
  // PRODUITS (/api/ms2/products)
  // ==========================================

  getAllProducts(): Observable<ProduitReponseDTO[]> {
    return this.http.get<ProduitReponseDTO[]>(MS2_API_CONFIG.productsUrl);
  }

  getProductById(id: string): Observable<ProduitReponseDTO> {
    return this.http.get<ProduitReponseDTO>(`${MS2_API_CONFIG.productsUrl}/${id}`);
  }

  getProductsByFarmer(agriculteurId: string): Observable<ProduitReponseDTO[]> {
    return this.http.get<ProduitReponseDTO[]>(
      `${MS2_API_CONFIG.productsUrl}/agriculteur/${agriculteurId}`
    );
  }

  createProduct(
    dto: ProduitCreationDTO,
    imageFile?: File | null
  ): Observable<ProduitReponseDTO> {
    if (imageFile) {
      const formData = new FormData();
      formData.append('produit', JSON.stringify(dto));
      formData.append('image', imageFile);
      return this.http.post<ProduitReponseDTO>(MS2_API_CONFIG.productsUrl, formData);
    }
    return this.http.post<ProduitReponseDTO>(MS2_API_CONFIG.productsUrl, dto);
  }

  updateProduct(
    id: string,
    dto: ProduitCreationDTO,
    imageFile?: File | null
  ): Observable<ProduitReponseDTO> {
    if (imageFile) {
      const formData = new FormData();
      formData.append('produit', JSON.stringify(dto));
      formData.append('image', imageFile);
      return this.http.put<ProduitReponseDTO>(
        `${MS2_API_CONFIG.productsUrl}/${id}`,
        formData
      );
    }
    return this.http.put<ProduitReponseDTO>(
      `${MS2_API_CONFIG.productsUrl}/${id}`,
      dto
    );
  }

  uploadProductImage(id: string, imageFile: File): Observable<ProduitReponseDTO> {
    const formData = new FormData();
    formData.append('image', imageFile);
    return this.http.put<ProduitReponseDTO>(
      `${MS2_API_CONFIG.productsUrl}/${id}/image`,
      formData
    );
  }

  deleteProductImage(id: string): Observable<ProduitReponseDTO> {
    return this.http.delete<ProduitReponseDTO>(
      `${MS2_API_CONFIG.productsUrl}/${id}/image`
    );
  }

  deleteProduct(id: string): Observable<void> {
    return this.http.delete<void>(`${MS2_API_CONFIG.productsUrl}/${id}`);
  }

  // ==========================================
  // OFFRES (/api/ms2/offers)
  // ==========================================

  getAllOffers(): Observable<OffreReponseDTO[]> {
    return this.http.get<OffreReponseDTO[]>(MS2_API_CONFIG.offersUrl);
  }

  getOfferById(id: string): Observable<OffreReponseDTO> {
    return this.http.get<OffreReponseDTO>(`${MS2_API_CONFIG.offersUrl}/${id}`);
  }

  getOffersByFarmer(agriculteurId: string): Observable<OffreReponseDTO[]> {
    return this.http.get<OffreReponseDTO[]>(
      `${MS2_API_CONFIG.offersUrl}/agriculteur/${agriculteurId}`
    );
  }

  createOffer(dto: OffreCreationDTO): Observable<OffreReponseDTO> {
    return this.http.post<OffreReponseDTO>(MS2_API_CONFIG.offersUrl, dto);
  }

  updateOffer(id: string, dto: OffreCreationDTO): Observable<OffreReponseDTO> {
    return this.http.put<OffreReponseDTO>(`${MS2_API_CONFIG.offersUrl}/${id}`, dto);
  }

  publishOffer(id: string): Observable<OffreReponseDTO> {
    return this.http.patch<OffreReponseDTO>(
      `${MS2_API_CONFIG.offersUrl}/${id}/publish`,
      {}
    );
  }

  withdrawOffer(id: string): Observable<OffreReponseDTO> {
    return this.http.patch<OffreReponseDTO>(
      `${MS2_API_CONFIG.offersUrl}/${id}/withdraw`,
      {}
    );
  }

  archiveOffer(id: string): Observable<OffreReponseDTO> {
    return this.http.patch<OffreReponseDTO>(
      `${MS2_API_CONFIG.offersUrl}/${id}/archive`,
      {}
    );
  }

  // ==========================================
  // MARKETPLACE (/api/ms2/marketplace/offers)
  // ==========================================

  getMarketplaceOffers(filters?: {
    categorie?: Ms2Categorie;
    prixMin?: number;
    prixMax?: number;
    agriculteurId?: string;
    page?: number;
    size?: number;
  }): Observable<SpringPage<OffreReponseDTO>> {
    let params = new HttpParams()
      .set('page', String(filters?.page ?? 0))
      .set('size', String(filters?.size ?? 50));

    if (filters?.categorie) {
      params = params.set('categorie', filters.categorie);
    }
    if (filters?.prixMin != null) {
      params = params.set('prixMin', String(filters.prixMin));
    }
    if (filters?.prixMax != null) {
      params = params.set('prixMax', String(filters.prixMax));
    }
    if (filters?.agriculteurId) {
      params = params.set('agriculteurId', filters.agriculteurId);
    }

    return this.http.get<SpringPage<OffreReponseDTO>>(
      MS2_API_CONFIG.marketplaceOffersUrl,
      { params }
    );
  }

  getMarketplaceOfferById(id: string): Observable<OffreReponseDTO> {
    return this.http.get<OffreReponseDTO>(
      `${MS2_API_CONFIG.marketplaceOffersUrl}/${id}`
    );
  }

  // ==========================================
  // RECOLTES (/api/ms2/recoltes)
  // ==========================================

  getAllHarvests(): Observable<RecolteReponseDTO[]> {
    return this.http.get<RecolteReponseDTO[]>(MS2_API_CONFIG.recoltesUrl);
  }

  getHarvestById(id: string): Observable<RecolteReponseDTO> {
    return this.http.get<RecolteReponseDTO>(`${MS2_API_CONFIG.recoltesUrl}/${id}`);
  }

  getHarvestsByFarmer(agriculteurId: string): Observable<RecolteReponseDTO[]> {
    return this.http.get<RecolteReponseDTO[]>(
      `${MS2_API_CONFIG.recoltesUrl}/agriculteur/${agriculteurId}`
    );
  }

  getHarvestsByProduct(produitId: string): Observable<RecolteReponseDTO[]> {
    return this.http.get<RecolteReponseDTO[]>(
      `${MS2_API_CONFIG.recoltesUrl}/produit/${produitId}`
    );
  }

  declareHarvest(dto: RecolteCreationDTO): Observable<RecolteReponseDTO> {
    return this.http.post<RecolteReponseDTO>(MS2_API_CONFIG.recoltesUrl, dto);
  }

  declareHarvestForProduct(
    produitId: string,
    dto: RecolteCreationDTO
  ): Observable<RecolteReponseDTO> {
    return this.http.post<RecolteReponseDTO>(
      `${MS2_API_CONFIG.productsUrl}/${produitId}/recoltes`,
      dto
    );
  }

  updateHarvest(id: string, dto: RecolteCreationDTO): Observable<RecolteReponseDTO> {
    return this.http.put<RecolteReponseDTO>(
      `${MS2_API_CONFIG.recoltesUrl}/${id}`,
      dto
    );
  }

  updateHarvestStatus(
    id: string,
    statut: Ms2StatutRecolte
  ): Observable<RecolteReponseDTO> {
    return this.http.patch<RecolteReponseDTO>(
      `${MS2_API_CONFIG.recoltesUrl}/${id}/status`,
      { statut }
    );
  }

  // ==========================================
  // ERROR FORMATTING
  // ==========================================

  formatErrorMessage(
    err: unknown,
    fallback = 'Erreur lors de la communication avec le service agricole (MS2).'
  ): string {
    if (!(err instanceof HttpErrorResponse)) {
      return fallback;
    }

    const backendMessage =
      typeof err.error === 'object' && err.error?.message
        ? String(err.error.message)
        : typeof err.error === 'string' && err.error.trim()
          ? err.error.trim()
          : '';

    switch (err.status) {
      case 0:
        return "Le catalogue est indisponible. Vérifiez la connexion à la passerelle sur le port 9000.";
      case 400:
        return backendMessage || 'Données invalides pour le service agricole.';
      case 401:
        return backendMessage || 'Authentification requise pour cette opération.';
      case 403:
        return backendMessage || 'Accès refusé : rôle AGRICULTEUR requis ou ressource non autorisée.';
      case 404:
        return backendMessage || 'Produit, offre ou récolte introuvable.';
      case 409:
        return err.url?.includes('/products/')
          ? 'Suppression impossible si des récoltes ou des offres sont associées au produit. ' + backendMessage
          : backendMessage || 'Opération impossible dans cet état.';
      default:
        return backendMessage || fallback;
    }
  }
}
