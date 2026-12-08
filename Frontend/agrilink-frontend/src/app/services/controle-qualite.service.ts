import { Injectable, signal } from '@angular/core';
import { Observable, of, throwError } from 'rxjs';

import {
  ControleQualiteDTO,
  CreateControleQualiteDTO,
  StatutControle,
  UpdateControleQualiteDTO
} from '../models/controle-qualite.model';

const INITIAL_CONTROLS: ControleQualiteDTO[] = [
  {
    idControle: 1,
    dateControle: '2026-11-28T09:30:00',
    typeControle: 'RECEPTION',
    decision: 'CONFORME',
    observations: 'Calibre homogène, taux de sucre conforme au cahier des charges (13.2° Brix).',
    statut: 'TERMINE',
    recolteId: 'rec-2026-oranges-capbon-01',
    idResponsable: 101
  },
  {
    idControle: 2,
    dateControle: '2026-12-01T14:15:00',
    typeControle: 'STOCKAGE',
    decision: null,
    observations: 'Contrôle hygrométrique en chambre froide n°2 en attente de validation finale.',
    statut: 'EN_COURS',
    recolteId: 'rec-2026-pommes-terre-spunta-02',
    idResponsable: 101
  },
  {
    idControle: 3,
    dateControle: '2026-12-02T11:00:00',
    typeControle: 'AVANT_COMMERCIALISATION',
    decision: 'CONFORME',
    observations: 'Conditionnement en caisses aérées validé, absence de défauts visuels.',
    statut: 'TERMINE',
    recolteId: 'rec-2026-oranges-capbon-01',
    idResponsable: 102
  },
  {
    idControle: 4,
    dateControle: '2026-12-03T16:40:00',
    typeControle: 'EXPEDITION',
    decision: null,
    observations: 'Vérification de la température de chargement et de la traçabilité du lot.',
    statut: 'EN_COURS',
    recolteId: 'rec-2026-huile-olive-zaghouan-03',
    idResponsable: 103
  },
  {
    idControle: 5,
    dateControle: '2026-11-24T08:45:00',
    typeControle: 'RECEPTION',
    decision: 'NON_CONFORME',
    observations: 'Humidité excessive détectée sur une partie du lot, contrôle annulé suite au retrait.',
    statut: 'ANNULE',
    recolteId: 'rec-2026-ble-mejerda-04',
    idResponsable: 102
  }
];

@Injectable({
  providedIn: 'root'
})
export class ControleQualiteService {
  private readonly store = signal<ControleQualiteDTO[]>(INITIAL_CONTROLS);
  private nextId = 6;

  // Consulter tous les contrôles
  getAll(): Observable<ControleQualiteDTO[]> {
    return of([...this.store()]);
  }

  // Consulter un contrôle par ID
  getById(id: number): Observable<ControleQualiteDTO> {
    const found = this.store().find(c => c.idControle === id);
    if (!found) {
      return throwError(() => ({
        error: { message: `Contrôle qualité #${id} introuvable.` }
      }));
    }
    return of({ ...found });
  }

  // Créer un contrôle
  create(dto: CreateControleQualiteDTO): Observable<ControleQualiteDTO> {
    const created: ControleQualiteDTO = {
      idControle: this.nextId++,
      dateControle: dto.dateControle,
      typeControle: dto.typeControle,
      decision: dto.decision ?? null,
      observations: dto.observations ?? null,
      statut: 'EN_COURS',
      recolteId: dto.recolteId,
      idResponsable: dto.idResponsable
    };
    this.store.update(list => [created, ...list]);
    return of({ ...created });
  }

  // Modifier un contrôle (uniquement EN_COURS)
  update(
    id: number,
    dto: UpdateControleQualiteDTO
  ): Observable<ControleQualiteDTO> {
    const existing = this.store().find(c => c.idControle === id);
    if (!existing) {
      return throwError(() => ({
        error: { message: `Contrôle qualité #${id} introuvable.` }
      }));
    }
    if (existing.statut !== 'EN_COURS') {
      return throwError(() => ({
        error: { message: 'Seuls les contrôles au statut EN_COURS peuvent être modifiés.' }
      }));
    }

    const updated: ControleQualiteDTO = {
      ...existing,
      dateControle: dto.dateControle,
      typeControle: dto.typeControle,
      decision: dto.decision,
      observations: dto.observations,
      recolteId: dto.recolteId,
      idResponsable: dto.idResponsable
    };
    this.store.update(list => list.map(c => (c.idControle === id ? updated : c)));
    return of({ ...updated });
  }

  // Modifier le statut d'un contrôle
  changeStatus(
    id: number,
    statut: StatutControle
  ): Observable<ControleQualiteDTO> {
    const existing = this.store().find(c => c.idControle === id);
    if (!existing) {
      return throwError(() => ({
        error: { message: `Contrôle qualité #${id} introuvable.` }
      }));
    }
    if (existing.statut !== 'EN_COURS') {
      return throwError(() => ({
        error: { message: 'Le statut d’un contrôle finalisé ou annulé ne peut plus être modifié.' }
      }));
    }

    const updated: ControleQualiteDTO = { ...existing, statut };
    this.store.update(list => list.map(c => (c.idControle === id ? updated : c)));
    return of({ ...updated });
  }

  // Annuler un contrôle
  cancel(id: number): Observable<{ message: string }> {
    const existing = this.store().find(c => c.idControle === id);
    if (!existing) {
      return throwError(() => ({
        error: { message: `Contrôle qualité #${id} introuvable.` }
      }));
    }
    if (existing.statut !== 'EN_COURS') {
      return throwError(() => ({
        error: { message: 'Seul un contrôle en cours peut être annulé.' }
      }));
    }

    this.store.update(list =>
      list.map(c => (c.idControle === id ? { ...c, statut: 'ANNULE' } : c))
    );
    return of({ message: `Le contrôle #${id} a été annulé avec succès.` });
  }

  // Consulter l'historique d'une récolte
  getHistory(recolteId: string): Observable<ControleQualiteDTO[]> {
    const target = recolteId.trim().toLowerCase();
    const matches = this.store().filter(
      c => c.recolteId.toLowerCase() === target
    );
    return of(matches);
  }
}
