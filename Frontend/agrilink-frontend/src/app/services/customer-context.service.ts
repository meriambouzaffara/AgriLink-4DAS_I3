import { inject, Injectable } from '@angular/core';
import { defer, from, map, Observable, switchMap, throwError } from 'rxjs';
import { ORDER_API_CONFIG } from '../config/order-api.config';
import { AuthService } from './auth.service';
import { UserApiService } from './user-api.service';
@Injectable({ providedIn: 'root' })
export class CustomerContextService {
  private readonly config = inject(ORDER_API_CONFIG);
  private readonly auth = inject(AuthService);
  private readonly users = inject(UserApiService);
  get developmentMode(): boolean { return this.config.developmentMode; }
  getCustomerId(): Observable<number> {
    return this.getCustomer().pipe(map(user => user.id));
  }
  getCustomer() {
    return defer(() => from(this.auth.getAccessToken())).pipe(
      switchMap(token => token ? this.users.getMyProfile() : throwError(() => new Error('Connectez-vous pour consulter vos commandes.'))),
      map(user => {
        if (user.userRole !== 'CLIENT' || user.status !== 'ACTIVE' ||
            user.keycloakId !== this.auth.session()?.keycloakId ||
            !Number.isSafeInteger(user.id) || user.id <= 0) {
          throw new Error('Profil client MS1 invalide ou non autorisé.');
        }
        return user;
      })
    );
  }
}
