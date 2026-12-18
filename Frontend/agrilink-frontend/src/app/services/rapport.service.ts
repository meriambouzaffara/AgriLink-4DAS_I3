import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { GenererRapportDTO, RapportDTO } from '../models/rapport.model';
import { QUALITY_API_CONFIG } from '../config/quality-api.config';

@Injectable({ providedIn: 'root' })
export class RapportService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${QUALITY_API_CONFIG.baseUrl}/rapports`;

  generateControlReport(dto: GenererRapportDTO): Observable<RapportDTO> {
    return this.http.post<RapportDTO>(`${this.baseUrl}/controles-qualite`, dto);
  }

  generateCertificationReport(dto: GenererRapportDTO): Observable<RapportDTO> {
    return this.http.post<RapportDTO>(`${this.baseUrl}/certifications`, dto);
  }

  getAll(): Observable<RapportDTO[]> {
    return this.http.get<RapportDTO[]>(this.baseUrl);
  }

  getById(id: number): Observable<RapportDTO> {
    return this.http.get<RapportDTO>(`${this.baseUrl}/${id}`);
  }

  getByResponsible(idResponsable: number): Observable<RapportDTO[]> {
    return this.http.get<RapportDTO[]>(`${this.baseUrl}/responsable/${idResponsable}`);
  }

  downloadPdf(id: number): Observable<Blob> {
    return this.http.get(`${this.baseUrl}/${id}/telechargement`, { responseType: 'blob' });
  }
}
