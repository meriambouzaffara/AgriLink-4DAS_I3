import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { catchError, map, Observable, of, switchMap, throwError } from 'rxjs';
import { ORDER_API_CONFIG } from '../config/order-api.config';
import { CatalogReference, OrderRequest, OrderResponse } from '../models/order.model';
import { CustomerContextService } from './customer-context.service';
import { orderHttpErrorMessage } from './ms3-http';

export function orderErrorMessage(error: unknown): string {
  if (!(error instanceof HttpErrorResponse))
    return error instanceof Error ? error.message : 'Une erreur inattendue est survenue.';
  const detail = typeof error.error?.message === 'string' ? error.error.message : '';
  return orderHttpErrorMessage(error.status, detail);
}
@Injectable({ providedIn: 'root' })
export class OrderApiService {
  private readonly http = inject(HttpClient);
  private readonly config = inject(ORDER_API_CONFIG);
  private readonly customer = inject(CustomerContextService);
  private get base(): string {
    return this.config.baseUrl.replace(/\/$/, '');
  }
  private fail(error: unknown) {
    return throwError(() => new Error(orderErrorMessage(error)));
  }
  resolveOffer(offerId: string): Observable<CatalogReference> {
    return this.http.post<CatalogReference>(`${this.base}/api/orders/catalog/resolve`, { offerId });
  }

  getCatalogReferences(ids: number[]): Observable<CatalogReference[]> {
    if (!ids.length) return of([]);
    return this.http.get<CatalogReference[]>(`${this.base}/api/orders/catalog/references`, {
      params: { ids: [...new Set(ids)].join(',') },
    });
  }

  productNames(orders: OrderResponse[]): Observable<Record<number, string>> {
    const ids = orders.flatMap((order) => order.lignes.map((line) => line.produitId));
    return this.getCatalogReferences(ids).pipe(
      map((refs) => Object.fromEntries(refs.map((r) => [r.produitId, r.name]))),
      catchError(() => of({})),
    );
  }

  createOrder(request: OrderRequest) {
    return this.customer.getCustomerId().pipe(
      switchMap(() => this.http.post<OrderResponse>(`${this.base}/api/orders`, request)),
      catchError((e) => this.fail(e)),
    );
  }
  getOrder(id: number) {
    return this.customer.getCustomerId().pipe(
      switchMap(() => this.http.get<OrderResponse>(`${this.base}/api/orders/${encodeURIComponent(id)}`)),
      catchError((e) => this.fail(e)),
    );
  }
  getCustomerOrders() {
    return this.customer.getCustomerId().pipe(
      switchMap((id) =>
        this.http.get<OrderResponse[]>(`${this.base}/api/orders/customer/${encodeURIComponent(id)}`),
      ),
      catchError((e) => this.fail(e)),
    );
  }
  confirmOrder(id: number) {
    return this.customer.getCustomerId().pipe(
      switchMap(() =>
        this.http.patch<OrderResponse>(`${this.base}/api/orders/${encodeURIComponent(id)}/confirm`, {}),
      ),
      catchError((e) => this.fail(e)),
    );
  }
  cancelOrder(id: number) {
    return this.customer.getCustomerId().pipe(
      switchMap(() =>
        this.http.patch<OrderResponse>(`${this.base}/api/orders/${encodeURIComponent(id)}/cancel`, {}),
      ),
      catchError((e) => this.fail(e)),
    );
  }
}
