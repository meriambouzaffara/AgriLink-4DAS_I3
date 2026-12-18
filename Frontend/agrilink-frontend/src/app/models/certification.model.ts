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
  documentCertificat: string;
  recolteId: string;
  idResponsable?: number;
}

export interface CreateCertificationDTO {
  nomCertification: string;
  numeroCertification: string;
  dateDelivrance: string;
  dateExpiration: string;
  statut?: StatutCertification;
  documentCertificat: string;
  recolteId: string;
  idResponsable?: number;
}

export interface ChangerStatutCertificationDTO {
  statut: StatutCertification;
}
