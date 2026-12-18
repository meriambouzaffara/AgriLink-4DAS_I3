import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { ControleQualiteDTO, CreateControleQualiteDTO, StatutControle, UpdateControleQualiteDTO } from '../models/controle-qualite.model';
import { QUALITY_API_CONFIG } from '../config/quality-api.config';

@Injectable({ providedIn: 'root' })
export class ControleQualiteService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${QUALITY_API_CONFIG.baseUrl}/controles`;

  getAll(): Observable<ControleQualiteDTO[]> {
    return this.http.get<ControleQualiteDTO[]>(this.baseUrl);
  }

  getById(id: number): Observable<ControleQualiteDTO> {
    return this.http.get<ControleQualiteDTO>(`${this.baseUrl}/${id}`);
  }

  create(dto: CreateControleQualiteDTO): Observable<ControleQualiteDTO> {
    return this.http.post<ControleQualiteDTO>(this.baseUrl, dto);
  }

  update(id: number, dto: UpdateControleQualiteDTO): Observable<ControleQualiteDTO> {
    return this.http.put<ControleQualiteDTO>(`${this.baseUrl}/${id}`, dto);
  }

  changeStatus(id: number, statut: StatutControle): Observable<ControleQualiteDTO> {
    return this.http.patch<ControleQualiteDTO>(`${this.baseUrl}/${id}/statut`, { statut });
  }

  cancel(id: number): Observable<{ message: string }> {
    return this.http.patch<{ message: string }>(`${this.baseUrl}/${id}/annulation`, {});
  }

  getHistory(recolteId: string): Observable<ControleQualiteDTO[]> {
    const params = new HttpParams().set('recolteId', recolteId);
    return this.http.get<ControleQualiteDTO[]>(`${this.baseUrl}/historique`, { params });
  }
}
