import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, from, switchMap, throwError } from 'rxjs';
import { MS1_API_CONFIG } from '../config/ms1-api.config';
import { AuthService } from '../services/auth.service';
import { QUALITY_API_CONFIG } from '../config/quality-api.config';
import { ORDER_API_CONFIG } from '../config/order-api.config';
import { MS7_BASE_URL } from '../config/customer-relations-api.config';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const authService = inject(AuthService);

  const isPublicRegister = req.url.endsWith('/api/ms1/users/register');
  const isKeycloakToken =
    req.url.startsWith(MS1_API_CONFIG.keycloak.baseUrl) ||
    req.url.startsWith('/realms/') ||
    req.url === MS1_API_CONFIG.keycloak.tokenUrl;
  const isMs1Request = req.url.startsWith(MS1_API_CONFIG.usersBaseUrl);
<<<<<<< HEAD
  const ms2Path = req.url.startsWith(`${MS1_API_CONFIG.gatewayBaseUrl}/`)
    ? req.url.slice(MS1_API_CONFIG.gatewayBaseUrl.length)
    : req.url;
  const isMs2Request = ms2Path.startsWith('/api/ms2/');
  const isPublicCatalog = req.method === 'GET' &&
    /^\/api\/ms2\/(products|marketplace)(?:[/?]|$)/.test(ms2Path);
  const isMs5Request = req.url.startsWith('/api/ms5') || req.url.startsWith(`${MS1_API_CONFIG.gatewayBaseUrl}/api/ms5/`);
  const isQualityRequest = req.url.startsWith(QUALITY_API_CONFIG.baseUrl);
  const orderBaseUrl = inject(ORDER_API_CONFIG).baseUrl.replace(/\/$/, '');
  const isMs3Request = req.url.startsWith(`${orderBaseUrl}/api/orders/`) || req.url === `${orderBaseUrl}/api/orders`;
  const isMs7Request = req.url === MS7_BASE_URL || req.url.startsWith(`${MS7_BASE_URL}/`);
  const requiresAuthentication = isMs1Request || isMs2Request || isMs5Request || isQualityRequest || isMs3Request || isMs7Request;
  const requiresToken = requiresAuthentication && !isPublicRegister && !isKeycloakToken && !isPublicCatalog;
=======
  const isMs2Request = req.url.startsWith('/api/ms2') || req.url.startsWith(`${MS1_API_CONFIG.gatewayBaseUrl}/api/ms2/`);
  const isMs4Request = req.url.startsWith('/api/ms4') || req.url.startsWith(`${MS1_API_CONFIG.gatewayBaseUrl}/api/ms4/`);
  const isMs5Request = req.url.startsWith('/api/ms5') || req.url.startsWith(`${MS1_API_CONFIG.gatewayBaseUrl}/api/ms5/`);
  const isQualityRequest = req.url.startsWith(QUALITY_API_CONFIG.baseUrl);
  const requiresAuthentication = isMs1Request || isMs2Request || isMs4Request || isMs5Request || isQualityRequest;
  const requiresToken = requiresAuthentication && !isPublicRegister && !isKeycloakToken;
>>>>>>> origin/main

  const attachToken = (token: string | null) => {
    if (!token) {
      return next(req);
    }
    const headers: Record<string, string> = {
      Authorization: `Bearer ${token}`,
    };
    return next(req.clone({ setHeaders: headers }));
  };

  const request$ = requiresToken
    ? from(authService.getAccessToken()).pipe(switchMap(attachToken))
    : next(req);

  return request$.pipe(
    catchError((error: HttpErrorResponse) => {
      if (error.status === 401 && requiresToken) {
        authService.logout(true);
      }
      return throwError(() => error);
    })
  );
};
