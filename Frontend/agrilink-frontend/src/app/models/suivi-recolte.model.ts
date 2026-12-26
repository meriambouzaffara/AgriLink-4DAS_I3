export type StatutSuiviQualite =
  | 'EN_ATTENTE_CONTROLE'
  | 'CONTROLE_EN_COURS'
  | 'CONTROLE_TERMINE'
  | 'EN_ATTENTE_RECEPTION'
  | 'RECEPTION_EN_COURS'
  | 'RECEPTION_NON_CONFORME'
  | 'EN_ATTENTE_STOCKAGE'
  | 'STOCKAGE_EN_COURS'
  | 'STOCKAGE_NON_CONFORME'
  | 'EN_ATTENTE_AVANT_COMMERCIALISATION'
  | 'AVANT_COMMERCIALISATION_EN_COURS'
  | 'AVANT_COMMERCIALISATION_NON_CONFORME'
  | 'EN_ATTENTE_EXPEDITION'
  | 'EXPEDITION_EN_COURS'
  | 'EXPEDITION_NON_CONFORME'
  | 'QUALITE_VALIDEE';

export interface SuiviRecolteQualiteDTO {
  idSuivi: number;
  recolteId: string;
  productId: string;
  agriculteurId: string;
  totalQuantity: number;
  harvestDate: string;
  statutSuivi: StatutSuiviQualite;
  eventId: string;
  dateDeclarationRecue: string;
  observationsInitiales: string | null;
  agriculteurFirstName?: string | null;
  agriculteurLastName?: string | null;
  agriculteurPhone?: string | null;
  agriculteurAddress?: string | null;
  agriculteurStatus?: string | null;
}
