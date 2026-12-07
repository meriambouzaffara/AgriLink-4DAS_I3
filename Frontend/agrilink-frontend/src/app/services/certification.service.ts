import { Injectable, signal } from '@angular/core';
import { Observable, of, throwError } from 'rxjs';

import {
  CertificationDTO,
  CreateCertificationDTO,
  StatutCertification
} from '../models/certification.model';

const INITIAL_CERTIFICATIONS: CertificationDTO[] = [
  {
    idCertification: 1,
    nomCertification: 'Agriculture Biologique Tunisie (AB)',
    numeroCertification: 'CERT-AB-2026-014',
    dateDelivrance: '2026-03-15',
    dateExpiration: '2027-03-14',
    statut: 'VALIDEE',
    documentCertificat: 'CERT-AB-2026-014.pdf',
    recolteId: 'rec-2026-oranges-capbon-01',
    idResponsable: 101
  },
  {
    idCertification: 2,
    nomCertification: 'GlobalG.A.P. Fruits & Légumes',
    numeroCertification: 'GGAP-TN-2026-089',
    dateDelivrance: '2026-05-01',
    dateExpiration: '2027-04-30',
    statut: 'VALIDEE',
    documentCertificat: 'GGAP-TN-2026-089.pdf',
    recolteId: 'rec-2026-pommes-terre-spunta-02',
    idResponsable: 102
  },
  {
    idCertification: 3,
    nomCertification: 'AOP Huile d’Olive Extra Vierge',
    numeroCertification: 'AOP-ZAG-2025-112',
    dateDelivrance: '2025-01-10',
    dateExpiration: '2026-01-09',
    statut: 'EXPIREE',
    documentCertificat: 'AOP-ZAG-2025-112.pdf',
    recolteId: 'rec-2026-huile-olive-zaghouan-03',
    idResponsable: 103
  },
  {
    idCertification: 4,
    nomCertification: 'Label Qualité Terroir Mejerda',
    numeroCertification: 'LQT-MEJ-2024-033',
    dateDelivrance: '2024-06-01',
    dateExpiration: '2025-05-31',
    statut: 'ARCHIVEE',
    documentCertificat: 'LQT-MEJ-2024-033.pdf',
    recolteId: 'rec-2026-ble-mejerda-04',
    idResponsable: 102
  }
];

@Injectable({
  providedIn: 'root'
})
export class CertificationService {
  private readonly store = signal<CertificationDTO[]>(INITIAL_CERTIFICATIONS);
  private nextId = 5;

  // Consulter toutes les certifications
  getAll(): Observable<CertificationDTO[]> {
    return of([...this.store()]);
  }

  // Consulter une certification par ID
  getById(id: number): Observable<CertificationDTO> {
    const found = this.store().find(c => c.idCertification === id);
    if (!found) {
      return throwError(() => ({
        error: { message: `Certification #${id} introuvable.` }
      }));
    }
    return of({ ...found });
  }

  // Ajouter une certification
  create(dto: CreateCertificationDTO): Observable<CertificationDTO> {
    const created: CertificationDTO = {
      idCertification: this.nextId++,
      nomCertification: dto.nomCertification,
      numeroCertification: dto.numeroCertification,
      dateDelivrance: dto.dateDelivrance,
      dateExpiration: dto.dateExpiration,
      statut: dto.statut ?? 'VALIDEE',
      documentCertificat: dto.documentCertificat,
      recolteId: dto.recolteId,
      idResponsable: dto.idResponsable
    };
    this.store.update(list => [created, ...list]);
    return of({ ...created });
  }

  // Modifier une certification
  update(
    id: number,
    dto: CreateCertificationDTO
  ): Observable<CertificationDTO> {
    const existing = this.store().find(c => c.idCertification === id);
    if (!existing) {
      return throwError(() => ({
        error: { message: `Certification #${id} introuvable.` }
      }));
    }
    if (existing.statut === 'ARCHIVEE') {
      return throwError(() => ({
        error: { message: 'Une certification archivée ne peut pas être modifiée.' }
      }));
    }

    const updated: CertificationDTO = {
      ...existing,
      nomCertification: dto.nomCertification,
      numeroCertification: dto.numeroCertification,
      dateDelivrance: dto.dateDelivrance,
      dateExpiration: dto.dateExpiration,
      statut: dto.statut ?? existing.statut,
      documentCertificat: dto.documentCertificat,
      recolteId: dto.recolteId,
      idResponsable: dto.idResponsable
    };
    this.store.update(list => list.map(c => (c.idCertification === id ? updated : c)));
    return of({ ...updated });
  }

  // Modifier le statut (hors archivage)
  changeStatus(
    id: number,
    statut: Exclude<StatutCertification, 'ARCHIVEE'>
  ): Observable<CertificationDTO> {
    const existing = this.store().find(c => c.idCertification === id);
    if (!existing) {
      return throwError(() => ({
        error: { message: `Certification #${id} introuvable.` }
      }));
    }
    if (existing.statut === 'ARCHIVEE') {
      return throwError(() => ({
        error: { message: 'Le statut d’une certification archivée ne peut plus être modifié.' }
      }));
    }

    const updated: CertificationDTO = { ...existing, statut };
    this.store.update(list => list.map(c => (c.idCertification === id ? updated : c)));
    return of({ ...updated });
  }

  // Archiver une certification
  archive(id: number): Observable<{ message: string }> {
    const existing = this.store().find(c => c.idCertification === id);
    if (!existing) {
      return throwError(() => ({
        error: { message: `Certification #${id} introuvable.` }
      }));
    }
    if (existing.statut === 'ARCHIVEE') {
      return throwError(() => ({
        error: { message: 'Cette certification est déjà archivée.' }
      }));
    }

    this.store.update(list =>
      list.map(c => (c.idCertification === id ? { ...c, statut: 'ARCHIVEE' } : c))
    );
    return of({ message: `Certification #${id} archivée avec succès.` });
  }

  // Rechercher une certification par nom
  searchByName(nom: string): Observable<CertificationDTO[]> {
    const query = nom.trim().toLowerCase();
    return of(
      this.store().filter(c => c.nomCertification.toLowerCase().includes(query))
    );
  }

  // Rechercher les certifications d'une récolte
  getByHarvest(recolteId: string): Observable<CertificationDTO[]> {
    const target = recolteId.trim().toLowerCase();
    return of(
      this.store().filter(c => c.recolteId.toLowerCase() === target)
    );
  }
}
