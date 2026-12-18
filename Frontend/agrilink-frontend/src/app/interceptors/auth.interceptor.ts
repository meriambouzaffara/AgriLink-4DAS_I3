import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, switchMap, throwError } from 'rxjs';
import { MS1_API_CONFIG } from '../config/ms1-api.config';
import { AuthService } from '../services/auth.service';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const authService = inject(AuthService);

  const isPublicRegister = req.url.endsWith('/api/ms1/users/register');
  const isKeycloakToken = req.url === MS1_API_CONFIG.keycloak.tokenUrl;
  const isMs1Request = req.url.startsWith(MS1_API_CONFIG.usersBaseUrl);
  const isMs5Request = req.url.startsWith(`${MS1_API_CONFIG.gatewayBaseUrl}/api/ms5/`);
  const requiresAuthentication = isMs1Request || isMs5Request;

  const requiresToken = requiresAuthentication && !isPublicRegister && !isKeycloakToken;
  const request$ = requiresToken
    ? authService.getValidAccessToken().pipe(
        catchError((error: unknown) => {
          authService.logout(true);
          return throwError(() => error);
        }),
        switchMap((token) => {
          const authReq = token
            ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
            : req;
          return next(authReq);
        })
      )
    : next(req);

  return request$.pipe(
    catchError((error: HttpErrorResponse) => {
      if (error.status === 401 && requiresAuthentication && !isPublicRegister) {
        authService.logout(true);
      }
      return throwError(() => error);
    })
  );
};
