import { InjectionToken, isDevMode } from '@angular/core';
import { MS1_API_CONFIG } from './ms1-api.config';
export interface OrderApiConfig { baseUrl: string; developmentMode: boolean; demoCatalogBaseUrl: string; }
// Demo products are separate from the authenticated MS3 order API.
export const ORDER_API_CONFIG = new InjectionToken<OrderApiConfig>('ORDER_API_CONFIG', {
  providedIn: 'root', factory: () => ({ baseUrl: MS1_API_CONFIG.gatewayBaseUrl, developmentMode: isDevMode(), demoCatalogBaseUrl: 'http://localhost:8083' })
});
