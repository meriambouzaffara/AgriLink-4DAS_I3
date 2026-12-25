import { InjectionToken } from '@angular/core';
import { MS1_API_CONFIG } from './ms1-api.config';

export interface OrderApiConfig { baseUrl: string; }

export const ORDER_API_CONFIG = new InjectionToken<OrderApiConfig>('ORDER_API_CONFIG', {
  providedIn: 'root',
  factory: () => ({ baseUrl: MS1_API_CONFIG.gatewayBaseUrl }),
});
