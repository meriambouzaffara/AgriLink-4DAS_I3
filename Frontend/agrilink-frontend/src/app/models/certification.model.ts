export type StatutCertification =
  | 'VALIDEE'
  | 'EXPIREE'
  | 'ARCHIVEE';

export interface CertificationDTO {
  idCertification: number;
  nomCertification: string;
  numeroCertification: string;
  dateDelivrance: string;
  dateExpiration: string;
  statut: StatutCertification;
  documentCertificat?: string | null;
  documentNomOriginal?: string | null;
  documentTypeMime?: string | null;
  documentTailleOctets?: number | null;
  documentTeleverse?: boolean;
  recolteId: string;
  idResponsable?: number;
}

export interface CreateCertificationDTO {
  nomCertification: string;
  numeroCertification: string;
  dateDelivrance: string;
  dateExpiration: string;
  statut?: StatutCertification;
  documentCertificat?: string | null;
  recolteId: string;
  idResponsable?: number;
}

export interface ChangerStatutCertificationDTO {
  statut: StatutCertification;
}

export interface RecolteCertificationDTO {
  id: string;
  produitId?: string | null;
  quantiteTotale?: number | null;
  dateRecolte?: string | null;
  description?: string | null;
  statut?: string | null;
}
