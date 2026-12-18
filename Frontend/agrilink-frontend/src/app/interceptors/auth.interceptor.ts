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
  const isMs2Request = req.url.startsWith('/api/ms2');

  let authReq = req;
  if ((isMs1Request || isMs2Request) && !isPublicRegister && !isKeycloakToken) {
    const token = authService.getAccessToken();
    const session = authService.session();
    if (token) {
      const headers: Record<string, string> = {
        Authorization: `Bearer ${token}`,
      };
      if (isMs2Request && session) {
        if (session.keycloakId) {
          headers['X-User-Id'] = session.keycloakId;
        }
        if (session.primaryRole) {
          headers['X-User-Role'] = session.primaryRole;
        }
      }
      authReq = req.clone({
        setHeaders: headers,
      });
    }
  }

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
