
export type TypeControle =
  | 'RECEPTION'
  | 'STOCKAGE'
  | 'AVANT_COMMERCIALISATION'
  | 'EXPEDITION';

export type DecisionQualite =
  | 'CONFORME'
  | 'NON_CONFORME';

export type StatutControle =
  | 'EN_COURS'
  | 'TERMINE'
  | 'ANNULE';

export interface ControleQualiteDTO {
  idControle: number;
  dateControle: string;
  typeControle: TypeControle;
  decision: DecisionQualite | null;
  observations: string | null;
  statut: StatutControle;
  recolteId: string;
  idResponsable?: number;
  responsableFirstName?: string | null;
  responsableLastName?: string | null;
}

export type ControleQualite = ControleQualiteDTO;

export interface CreateControleQualiteDTO {
  dateControle: string;
  typeControle: TypeControle;
  decision?: DecisionQualite | null;
  observations?: string | null;
  recolteId: string;
  idResponsable?: number;
}

export interface UpdateControleQualiteDTO {
  dateControle: string;
  typeControle: TypeControle;
  decision: DecisionQualite | null;
  observations: string | null;
  recolteId: string;
  idResponsable?: number;
}

export interface ChangerStatutControleDTO {
  statut: StatutControle;
}

export interface RecolteDisponibleDTO {
  id: string;
  produitId: string;
  agriculteurId: string;
  quantiteTotale: number;
  quantiteDisponible: number;
  dateRecolte: string;
  dateDisponibilite: string;
  description: string | null;
  statut: string;
  mesuresCorrectivesRequises?: boolean;
  motifDerniereNonConformite?: string | null;
}
