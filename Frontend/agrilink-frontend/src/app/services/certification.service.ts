import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { CertificationDTO, CreateCertificationDTO, StatutCertification } from '../models/certification.model';
import { QUALITY_API_CONFIG } from '../config/quality-api.config';

@Injectable({ providedIn: 'root' })
export class CertificationService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${QUALITY_API_CONFIG.baseUrl}/certifications`;

  getAll(): Observable<CertificationDTO[]> {
    return this.http.get<CertificationDTO[]>(this.baseUrl);
  }

  getById(id: number): Observable<CertificationDTO> {
    return this.http.get<CertificationDTO>(`${this.baseUrl}/${id}`);
  }

  create(dto: CreateCertificationDTO): Observable<CertificationDTO> {
    return this.http.post<CertificationDTO>(this.baseUrl, dto);
  }

  update(id: number, dto: CreateCertificationDTO): Observable<CertificationDTO> {
    return this.http.put<CertificationDTO>(`${this.baseUrl}/${id}`, dto);
  }

  changeStatus(id: number, statut: Exclude<StatutCertification, 'ARCHIVEE'>): Observable<CertificationDTO> {
    return this.http.patch<CertificationDTO>(`${this.baseUrl}/${id}/statut`, { statut });
  }

  archive(id: number): Observable<{ message: string }> {
    return this.http.patch<{ message: string }>(`${this.baseUrl}/${id}/archivage`, {});
  }

  searchByName(nom: string): Observable<CertificationDTO[]> {
    const params = new HttpParams().set('nom', nom);
    return this.http.get<CertificationDTO[]>(`${this.baseUrl}/recherche`, { params });
  }

  getByHarvest(recolteId: string): Observable<CertificationDTO[]> {
    return this.http.get<CertificationDTO[]>(`${this.baseUrl}/recolte/${encodeURIComponent(recolteId)}`);
  }
}
