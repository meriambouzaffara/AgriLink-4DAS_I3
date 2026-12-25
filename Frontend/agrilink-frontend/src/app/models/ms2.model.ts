export type Ms2Categorie =
  | 'FRUIT'
  | 'LEGUME'
  | 'CEREALE'
  | 'OLEAGINEUX'
  | 'PLANTE_AROMATIQUE'
  | 'AUTRE';

export type Ms2StatutOffre =
  | 'BROUILLON'
  | 'PUBLIEE'
  | 'SUSPENDUE'
  | 'RETIREE'
  | 'ARCHIVEE';

export type Ms2StatutRecolte =
  | 'DISPONIBLE'
  | 'PARTIELLEMENT_DISPONIBLE'
  | 'ENDOMMAGEE'
  | 'INDISPONIBLE';

export interface ProduitCreationDTO {
  designation: string;
  description: string;
  categorie: Ms2Categorie;
  creeParAgriculteurId: string;
}

export interface ProduitReponseDTO {
  id: string;
  designation: string;
  description: string;
  categorie: Ms2Categorie;
  creeParAgriculteurId: string;
  dateCreation: string;
  imageUrl?: string | null;
  imagePublicId?: string | null;
}

export interface OffreCreationDTO {
  produitId: string;
  agriculteurId: string;
  prix: number;
  quantite: number;
  dateDisponibilite: string; // YYYY-MM-DD
}

export interface OffreReponseDTO {
  id: string;
  produitId: string;
  agriculteurId: string;
  prix: number;
  quantite: number;
  dateDisponibilite: string;
  statut: Ms2StatutOffre;
  datePublication: string | null;
}

export interface RecolteCreationDTO {
  produitId: string;
  agriculteurId: string;
  quantiteTotale: number;
  dateRecolte: string; // YYYY-MM-DD
  dateDisponibilite: string; // YYYY-MM-DD
  description?: string;
}

export interface RecolteReponseDTO {
  id: string;
  produitId: string;
  agriculteurId: string;
  quantiteTotale: number;
  quantiteDisponible: number;
  quantiteRecue?: number | null;
  dateRecolte: string;
  dateDisponibilite: string;
  description?: string | null;
  statut: Ms2StatutRecolte;
}

export interface SpringPage<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
  first?: boolean;
  last?: boolean;
}

export const MS2_CATEGORIES: { value: Ms2Categorie; label: string }[] = [
  { value: 'FRUIT', label: 'Fruits' },
  { value: 'LEGUME', label: 'Légumes' },
  { value: 'PLANTE_AROMATIQUE', label: 'Herbes aromatiques' },
  { value: 'CEREALE', label: 'Céréales' },
  { value: 'OLEAGINEUX', label: 'Oléagineux' },
  { value: 'AUTRE', label: 'Autre' },
];

export function toFrontCategory(
  categorie: Ms2Categorie | string
): 'Fruits' | 'Legumes' | 'Herbes' | 'Epicerie' {
  switch (categorie) {
    case 'FRUIT':
      return 'Fruits';
    case 'LEGUME':
      return 'Legumes';
    case 'PLANTE_AROMATIQUE':
      return 'Herbes';
    case 'CEREALE':
    case 'OLEAGINEUX':
    case 'AUTRE':
    default:
      return 'Epicerie';
  }
}

export function toFrontOfferStatus(
  statut: Ms2StatutOffre | string
): 'Actif' | 'En rupture' | 'Brouillon' {
  switch (statut) {
    case 'PUBLIEE':
      return 'Actif';
    case 'SUSPENDUE':
    case 'RETIREE':
    case 'ARCHIVEE':
      return 'En rupture';
    case 'BROUILLON':
    default:
      return 'Brouillon';
  }
}

export function toFrontHarvestStatus(
  statut: Ms2StatutRecolte | string
): 'Planifiée' | 'En cours' | 'Récoltée' | 'Commercialisée' {
  switch (statut) {
    case 'DISPONIBLE':
      return 'Récoltée';
    case 'PARTIELLEMENT_DISPONIBLE':
      return 'Commercialisée';
    case 'ENDOMMAGEE':
    case 'INDISPONIBLE':
      return 'Planifiée';
    default:
      return 'Récoltée';
  }
}
