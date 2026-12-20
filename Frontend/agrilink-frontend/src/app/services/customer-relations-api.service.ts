import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { MS7_BASE_URL } from '../config/customer-relations-api.config';
import { Complaint, ComplaintMessage, CreateComplaint } from '../models/customer-relations.model';

@Injectable({ providedIn: 'root' })
export class CustomerRelationsApiService {
  private readonly http = inject(HttpClient);
  private readonly base = `${MS7_BASE_URL}/complaints`;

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
