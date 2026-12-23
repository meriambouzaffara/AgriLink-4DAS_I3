export type TypeRapport =
  | 'CONTROLE_QUALITE'
  | 'CERTIFICATION';

export interface RapportDTO {
  idRapport: number;
  typeRapport: TypeRapport;
  dateGeneration: string;
  urlRapport: string;
  idResponsable?: number;
}

export interface GenererRapportDTO {
  idResponsable?: number;
  ids: number[];
}
