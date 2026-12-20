import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { catchError, map, of, switchMap, throwError } from 'rxjs';
import { validProduct } from './cart-state';
import { ORDER_API_CONFIG } from '../config/order-api.config';
import { DevProduct, OrderRequest, OrderResponse } from '../models/order.model';
import { CustomerContextService } from './customer-context.service';
import { orderHttpErrorMessage } from './ms3-http';

// Initial demo quantities only. MS3 checks stock and calculates the official price.
const demoProducts: DevProduct[] = [
  { id: 101, name: 'Tomates', unitPrice: 5, availableQuantity: 100 },
  { id: 102, name: 'Pommes de terre', unitPrice: 3, availableQuantity: 150 },
  { id: 103, name: 'Carottes', unitPrice: 2.5, availableQuantity: 80 },
  { id: 104, name: 'Oignons', unitPrice: 4, availableQuantity: 120 },
  { id: 105, name: 'Pommes', unitPrice: 6, availableQuantity: 60 },
];
export function orderErrorMessage(error:unknown):string {
  if(!(error instanceof HttpErrorResponse))return error instanceof Error ? error.message : 'Une erreur inattendue est survenue.';
  const detail=typeof error.error?.message==='string'?error.error.message:'';
  return orderHttpErrorMessage(error.status,detail);
}
@Injectable({ providedIn: 'root' })
export class OrderApiService {
  private readonly http=inject(HttpClient);
  private readonly config=inject(ORDER_API_CONFIG);
  private readonly customer=inject(CustomerContextService);
  private get base():string{return this.config.baseUrl.replace(/\/$/,'');}
  private fail(error:unknown){return throwError(()=>new Error(orderErrorMessage(error)));}
  getDevelopmentProducts(){
    if(!this.customer.developmentMode)return throwError(()=>new Error('Catalogue de développement désactivé.'));
    const url = this.config.demoCatalogBaseUrl?.replace(/\/$/, '');
    if (!url) return of(demoProducts);
    return this.http.get<DevProduct[]>(`${url}/api/dev/products`, { timeout: 4000 }).pipe(
      map(products => Array.isArray(products) && products.every(validProduct) ? products : demoProducts),
      catchError(() => of(demoProducts)),
    );
  }
  createOrder(request:OrderRequest){
    return this.customer.getCustomerId().pipe(switchMap(()=>this.http.post<OrderResponse>(`${this.base}/api/orders`,request)),catchError(e=>this.fail(e)));
  }
  getOrder(id:number){
    return this.customer.getCustomerId().pipe(switchMap(()=>this.http.get<OrderResponse>(`${this.base}/api/orders/${encodeURIComponent(id)}`)),catchError(e=>this.fail(e)));
  }
  getCustomerOrders(){
    return this.customer.getCustomerId().pipe(switchMap(id=>this.http.get<OrderResponse[]>(`${this.base}/api/orders/customer/${encodeURIComponent(id)}`)),catchError(e=>this.fail(e)));
  }
  confirmOrder(id:number){
    return this.customer.getCustomerId().pipe(switchMap(()=>this.http.patch<OrderResponse>(`${this.base}/api/orders/${encodeURIComponent(id)}/confirm`,{})),catchError(e=>this.fail(e)));
  }
  cancelOrder(id:number){
    return this.customer.getCustomerId().pipe(switchMap(()=>this.http.patch<OrderResponse>(`${this.base}/api/orders/${encodeURIComponent(id)}/cancel`,{})),catchError(e=>this.fail(e)));
  }
}
