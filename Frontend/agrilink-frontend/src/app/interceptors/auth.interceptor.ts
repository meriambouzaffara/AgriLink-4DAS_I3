import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, from, switchMap, throwError } from 'rxjs';
import { MS1_API_CONFIG } from '../config/ms1-api.config';
import { AuthService } from '../services/auth.service';
import { QUALITY_API_CONFIG } from '../config/quality-api.config';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const authService = inject(AuthService);

  const isPublicRegister = req.url.endsWith('/api/ms1/users/register');
  const isMs1Request = req.url.startsWith(MS1_API_CONFIG.usersBaseUrl);
  const isQualityRequest = req.url.startsWith(QUALITY_API_CONFIG.baseUrl);

  const attachToken = (token: string | null) => {
    const authReq = token
      ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
      : req;
    return next(authReq);
  };

  const request$ = (isMs1Request || isQualityRequest) && !isPublicRegister
    ? from(authService.getAccessToken()).pipe(switchMap(attachToken))
    : attachToken(null);

  return request$.pipe(
    catchError((error: HttpErrorResponse) => {
      if (error.status === 401 && (isMs1Request || isQualityRequest) && !isPublicRegister) {
        authService.logout(true);
      }
      return throwError(() => error);
    })
  );
};
