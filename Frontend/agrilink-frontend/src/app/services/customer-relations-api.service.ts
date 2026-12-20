import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { MS7_BASE_URL } from '../config/customer-relations-api.config';
import {
  Complaint, ComplaintMessage, CreateComplaint, CreateReviewRequest,
  FarmerAverage, Review, UpdateReviewRequest,
} from '../models/customer-relations.model';

@Injectable({ providedIn: 'root' })
export class CustomerRelationsApiService {
  private readonly http = inject(HttpClient);
  private readonly base = `${MS7_BASE_URL}/complaints`;
  private readonly reviews = `${MS7_BASE_URL}/reviews`;

  createReview({ agriculteurId, commandeId, note, commentaire }: CreateReviewRequest) {
    return this.http.post<Review>(this.reviews, { agriculteurId, commandeId, note, commentaire });
  }

  getFarmerReviews(id: string) {
    return this.http.get<Review[]>(`${this.reviews}/agriculteur/${encodeURIComponent(id)}`);
  }

  getFarmerAverage(id: string) {
    return this.http.get<FarmerAverage>(`${this.reviews}/agriculteur/${encodeURIComponent(id)}/average`);
  }

  updateReview(id: string, { note, commentaire }: UpdateReviewRequest) {
    return this.http.patch<Review>(`${this.reviews}/${encodeURIComponent(id)}`, { note, commentaire });
  }

  deleteReview(id: string) {
    return this.http.delete<void>(`${this.reviews}/${encodeURIComponent(id)}`);
  }

  mine() {
    return this.http.get<Complaint[]>(`${this.base}/mine`);
  }

  create({ commandeId, sujet, description }: CreateComplaint) {
    return this.http.post<Complaint>(this.base, { commandeId, sujet, description });
  }

  messages(id: string) {
    return this.http.get<ComplaintMessage[]>(this.thread(id));
  }

  send(id: string, contenu: string) {
    return this.http.post<ComplaintMessage>(this.thread(id), { contenu });
  }

  private thread(id: string) {
    return `${this.base}/${encodeURIComponent(id)}/messages`;
  }
}
