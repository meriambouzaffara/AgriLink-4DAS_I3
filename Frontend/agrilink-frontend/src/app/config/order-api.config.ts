import { InjectionToken, isDevMode } from '@angular/core';
import { MS1_API_CONFIG } from './ms1-api.config';
export interface OrderApiConfig { baseUrl: string; developmentMode: boolean; demoCatalogBaseUrl: string; }
// Demo products are separate from the authenticated MS3 order API.
// With MS1 on 8083, use ng serve --define=MS3_DEMO_PORT=18087 for a separate dev-mock catalogue.
declare const MS3_DEMO_PORT: number;
const demoPort = typeof MS3_DEMO_PORT === 'undefined' ? 8083 : MS3_DEMO_PORT;

export const ORDER_API_CONFIG = new InjectionToken<OrderApiConfig>('ORDER_API_CONFIG', {
  providedIn: 'root', factory: () => ({ baseUrl: MS1_API_CONFIG.gatewayBaseUrl, developmentMode: isDevMode(), demoCatalogBaseUrl: `http://localhost:${demoPort}` })
});
