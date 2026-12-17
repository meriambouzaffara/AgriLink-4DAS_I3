import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { MS1_API_CONFIG } from '../config/ms1-api.config';
import { AuthService } from '../services/auth.service';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const authService = inject(AuthService);

  const isPublicRegister = req.url.endsWith('/api/ms1/users/register');
  const isKeycloakToken = req.url === MS1_API_CONFIG.keycloak.tokenUrl;
  const isMs1Request = req.url.startsWith(MS1_API_CONFIG.usersBaseUrl);

  let authReq = req;
  if (isMs1Request && !isPublicRegister && !isKeycloakToken) {
    const token = authService.getAccessToken();
    if (token) {
      authReq = req.clone({
        setHeaders: {
          Authorization: `Bearer ${token}`,
        },
      });
    }
  }

  return next(authReq).pipe(
    catchError((error: HttpErrorResponse) => {
      if (error.status === 401 && isMs1Request && !isPublicRegister) {
        authService.logout(true);
      }
      return throwError(() => error);
    })
  );
};
