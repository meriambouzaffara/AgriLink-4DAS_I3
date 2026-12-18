import { Injectable, computed, inject, signal } from '@angular/core';
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Router } from '@angular/router';
import {
  Observable,
  catchError,
  finalize,
  map,
  of,
  shareReplay,
  tap,
  throwError,
} from 'rxjs';
import { MS1_API_CONFIG } from '../config/ms1-api.config';
import { AuthSession, UserRole } from '../models/user.model';

interface KeycloakTokenResponse {
  access_token: string;
  refresh_token?: string;
  expires_in: number;
  token_type: string;
}

const KNOWN_ROLES: UserRole[] = [
  'ADMIN',
  'RESPONSABLE_COOPERATIVE',
  'RESPONSABLE_QUALITE',
  'AGRICULTEUR',
  'TRANSPORTEUR',
  'CLIENT',
];

const STORAGE_KEY = 'agrilink_auth_session';

@Injectable({
  providedIn: 'root',
})
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private readonly sessionSignal = signal<AuthSession | null>(this.restoreSession());
  private refreshRequest: Observable<AuthSession> | null = null;

  readonly session = this.sessionSignal.asReadonly();
  readonly isAuthenticated = computed(() => {
    const s = this.sessionSignal();
    return !!s && s.expiresAt > Date.now();
  });
  readonly currentRole = computed<UserRole | null>(() => {
    const s = this.sessionSignal();
    return s && s.expiresAt > Date.now() ? s.primaryRole : null;
  });
  readonly currentUsername = computed(() => this.sessionSignal()?.username ?? '');

  login(username: string, password: string): Observable<AuthSession> {
    const body = new HttpParams()
      .set('grant_type', 'password')
      .set('client_id', MS1_API_CONFIG.keycloak.clientId)
      .set('username', username.trim())
      .set('password', password);

    const headers = new HttpHeaders({
      'Content-Type': 'application/x-www-form-urlencoded',
    });

    return this.http
      .post<KeycloakTokenResponse>(MS1_API_CONFIG.keycloak.tokenUrl, body.toString(), { headers })
      .pipe(
        map((res) => this.buildSession(res)),
        tap((session) => this.persistSession(session))
      );
  }

  logout(redirectToLogin = true): void {
    this.sessionSignal.set(null);
    if (typeof localStorage !== 'undefined') {
      localStorage.removeItem(STORAGE_KEY);
    }
    if (redirectToLogin) {
      this.router.navigate(['/login']);
    }
  }

  getAccessToken(): string | null {
    const s = this.sessionSignal();
    return s && s.expiresAt > Date.now() ? s.accessToken : null;
  }

  getValidAccessToken(): Observable<string | null> {
    const session = this.sessionSignal();
    if (!session) {
      return of(null);
    }
    if (session.expiresAt > Date.now() + 30_000) {
      return of(session.accessToken);
    }
    if (!session.refreshToken) {
      this.logout(false);
      return of(null);
    }

    return this.refreshAccessToken(session).pipe(
      map((refreshedSession) => refreshedSession.accessToken),
      catchError((error: unknown) => {
        this.logout(false);
        return throwError(() => error);
      })
    );
  }

  hasAnyRole(allowedRoles: UserRole[]): boolean {
    const s = this.sessionSignal();
    if (!s || s.expiresAt <= Date.now()) {
      return false;
    }
    return allowedRoles.some((role) => s.roles.includes(role));
  }

  getDefaultRouteForRole(role: UserRole | null): string {
    switch (role) {
      case 'ADMIN':
        return '/admin/users';
      case 'CLIENT':
        return '/marketplace';
      case 'AGRICULTEUR':
        return '/espace-agriculteur';
      case 'TRANSPORTEUR':
        return '/marketplace';
      case 'RESPONSABLE_COOPERATIVE':
        return '/espace-cooperative';
      case 'RESPONSABLE_QUALITE':
        return '/espace-qualite';
      default:
        return '/marketplace';
    }
  }

  private refreshAccessToken(session: AuthSession): Observable<AuthSession> {
    if (this.refreshRequest) {
      return this.refreshRequest;
    }
    if (!session.refreshToken) {
      return throwError(() => new Error('No refresh token is available.'));
    }

    const body = new HttpParams()
      .set('grant_type', 'refresh_token')
      .set('client_id', MS1_API_CONFIG.keycloak.clientId)
      .set('refresh_token', session.refreshToken);

    const headers = new HttpHeaders({
      'Content-Type': 'application/x-www-form-urlencoded',
    });

    const request = this.http
      .post<KeycloakTokenResponse>(
        MS1_API_CONFIG.keycloak.tokenUrl,
        body.toString(),
        { headers }
      )
      .pipe(
        map((res) => this.buildSession(res, session.refreshToken)),
        tap((refreshedSession) => {
          if (this.sessionSignal() === session) {
            this.persistSession(refreshedSession);
          }
        }),
        finalize(() => {
          this.refreshRequest = null;
        }),
        shareReplay({ bufferSize: 1, refCount: false })
      );

    this.refreshRequest = request;
    return request;
  }

  private buildSession(
    tokenRes: KeycloakTokenResponse,
    previousRefreshToken?: string
  ): AuthSession {
    const payload = this.decodeJwtPayload(tokenRes.access_token);
    const realmRoles: string[] = Array.isArray(payload?.realm_access?.roles)
      ? payload.realm_access.roles
      : [];

    const roles = KNOWN_ROLES.filter((r) =>
      realmRoles.some((rr) => rr.toUpperCase() === r)
    );

    const primaryRole: UserRole | null = roles.length > 0 ? roles[0] : null;
    const expMs =
      typeof payload?.exp === 'number'
        ? payload.exp * 1000
        : Date.now() + (tokenRes.expires_in || 300) * 1000;

    const fullName = [payload?.given_name, payload?.family_name].filter(Boolean).join(' ').trim();

    return {
      accessToken: tokenRes.access_token,
      refreshToken: tokenRes.refresh_token ?? previousRefreshToken,
      expiresAt: expMs,
      keycloakId: String(payload?.sub ?? ''),
      username: String(payload?.preferred_username ?? ''),
      email: payload?.email ? String(payload.email) : undefined,
      fullName: fullName || undefined,
      roles,
      primaryRole,
    };
  }

  private decodeJwtPayload(token: string): any {
    const parts = token.split('.');
    if (parts.length < 2) {
      return {};
    }
    const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64 + '='.repeat((4 - (base64.length % 4)) % 4);
    const json = decodeURIComponent(
      atob(padded)
        .split('')
        .map((c) => '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2))
        .join('')
    );
    return JSON.parse(json);
  }

  private persistSession(session: AuthSession): void {
    this.sessionSignal.set(session);
    if (typeof localStorage !== 'undefined') {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(session));
    }
  }

  private restoreSession(): AuthSession | null {
    if (typeof localStorage === 'undefined') {
      return null;
    }
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) {
        return null;
      }
      const parsed = JSON.parse(raw) as AuthSession;
      if (!parsed.expiresAt || parsed.expiresAt <= Date.now()) {
        localStorage.removeItem(STORAGE_KEY);
        return null;
      }
      return parsed;
    } catch {
      localStorage.removeItem(STORAGE_KEY);
      return null;
    }
  }
}
