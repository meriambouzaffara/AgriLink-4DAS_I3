import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { QUALITY_API_CONFIG } from '../config/quality-api.config';
import { SuiviRecolteQualiteDTO } from '../models/suivi-recolte.model';

@Injectable({ providedIn: 'root' })
export class SuiviRecolteService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${QUALITY_API_CONFIG.baseUrl}/suivis-recoltes`;

  getAll(): Observable<SuiviRecolteQualiteDTO[]> {
    return this.http.get<SuiviRecolteQualiteDTO[]>(this.baseUrl);
  }

  getByRecolteId(recolteId: string): Observable<SuiviRecolteQualiteDTO> {
    return this.http.get<SuiviRecolteQualiteDTO>(
      `${this.baseUrl}/recolte/${encodeURIComponent(recolteId.trim())}`
    );
  }

  getControlledProductIds(): Observable<string[]> {
    return this.http.get<string[]>(`${QUALITY_API_CONFIG.baseUrl}/public/produits-controles`);
  }

  getControlledOfferKeys(): Observable<string[]> {
    return this.http.get<string[]>(`${QUALITY_API_CONFIG.baseUrl}/public/offres-controlees`);
  }
}
