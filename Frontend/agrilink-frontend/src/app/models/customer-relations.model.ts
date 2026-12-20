export type ComplaintStatus = 'OPEN' | 'IN_PROGRESS' | 'RESOLVED' | 'CLOSED';

export interface CreateReviewRequest {
  agriculteurId: string;
  commandeId: string;
  note: number;
  commentaire?: string;
}

export interface UpdateReviewRequest {
  note?: number;
  commentaire?: string;
}

export interface Review extends CreateReviewRequest {
  _id: string;
  clientId: string;
  dateCreation: string;
  dateModification: string;
}

export interface FarmerAverage {
  agriculteurId: string;
  moyenne: number;
  nombreAvis: number;
}

export interface CreateComplaint {
  commandeId: string;
  sujet: string;
  description: string;
}

export interface Complaint extends CreateComplaint {
  _id: string;
  clientId: string;
  statut: ComplaintStatus;
  dateCreation: string;
  dateModification: string;
}

export interface ComplaintMessage {
  _id: string;
  complaintId: string;
  auteurId: string;
  contenu: string;
  dateEnvoi: string;
}
