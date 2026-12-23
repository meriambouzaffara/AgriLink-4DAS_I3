import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { CertificationDTO, CreateCertificationDTO, RecolteCertificationDTO, StatutCertification } from '../models/certification.model';
import { QUALITY_API_CONFIG } from '../config/quality-api.config';

@Injectable({ providedIn: 'root' })
export class CertificationService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${QUALITY_API_CONFIG.baseUrl}/certifications`;

  getAll(): Observable<CertificationDTO[]> {
    return this.http.get<CertificationDTO[]>(this.baseUrl);
  }

  getHarvests(): Observable<RecolteCertificationDTO[]> {
    return this.http.get<RecolteCertificationDTO[]>(`${this.baseUrl}/recoltes-disponibles`);
  }

  getById(id: number): Observable<CertificationDTO> {
    return this.http.get<CertificationDTO>(`${this.baseUrl}/${id}`);
  }

  create(dto: CreateCertificationDTO, document?: File | null): Observable<CertificationDTO> {
    return this.http.post<CertificationDTO>(this.baseUrl, this.toFormData(dto, document));
  }

  update(id: number, dto: CreateCertificationDTO, document?: File | null): Observable<CertificationDTO> {
    return this.http.put<CertificationDTO>(`${this.baseUrl}/${id}`, this.toFormData(dto, document));
  }

  getDocument(id: number): Observable<Blob> {
    return this.http.get(`${this.baseUrl}/${id}/document`, { responseType: 'blob' });
  }

  downloadDocument(id: number): Observable<Blob> {
    return this.http.get(`${this.baseUrl}/${id}/document/telecharger`, { responseType: 'blob' });
  }

  private toFormData(dto: CreateCertificationDTO, document?: File | null): FormData {
    const form = new FormData();
    form.append('nomCertification', dto.nomCertification);
    form.append('numeroCertification', dto.numeroCertification);
    form.append('dateDelivrance', dto.dateDelivrance);
    form.append('dateExpiration', dto.dateExpiration);
    form.append('recolteId', dto.recolteId);
    if (dto.statut) form.append('statut', dto.statut);
    if (document) form.append('document', document, document.name);
    return form;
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
