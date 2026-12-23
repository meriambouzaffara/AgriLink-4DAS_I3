import { Injectable, computed, inject, signal } from '@angular/core';
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Router } from '@angular/router';
import { Observable, firstValueFrom, map, tap } from 'rxjs';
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
const TOKEN_REFRESH_BUFFER_MS = 30_000;

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private readonly sessionSignal = signal<AuthSession | null>(this.restoreSession());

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

  /** Authenticates directly with username and password without redirecting to Keycloak UI. */
  login(username: string, password: string): Observable<AuthSession> {
    const body = new HttpParams()
      .set('grant_type', 'password')
      .set('client_id', MS1_API_CONFIG.keycloak.clientId)
      .set('username', username.trim())
      .set('password', password);

    return this.requestToken(body);
  }

  logout(redirectToLogin = true): void {
    this.sessionSignal.set(null);
    if (typeof localStorage !== 'undefined') {
      localStorage.removeItem(STORAGE_KEY);
    }
    if (redirectToLogin) {
      void this.router.navigate(['/login']);
    }
  }

  async getAccessToken(): Promise<string | null> {
    const s = this.sessionSignal();
    if (!s) {
      return null;
    }
    if (s.expiresAt > Date.now() + TOKEN_REFRESH_BUFFER_MS) {
      return s.accessToken;
    }
    if (s.refreshToken) {
      try {
        const refreshed = await firstValueFrom(this.refreshToken(s.refreshToken));
        return refreshed.accessToken;
      } catch {
        // Fall through to logout if the refresh token is no longer valid.
      }
    }
    if (s.expiresAt > Date.now()) {
      return s.accessToken;
    }
    this.logout(false);
    return null;
  }

  hasAnyRole(allowedRoles: UserRole[]): boolean {
    const s = this.sessionSignal();
    if (!s || s.expiresAt <= Date.now()) {
      return false;
    }
    return allowedRoles.some((role) => s.roles.includes(role));
  }

  /** Returns the dedicated workspace route for each AgriLink user role. */
  getDefaultRouteForRole(role: UserRole | null): string {
    switch (role) {
      case 'ADMIN':
        return '/admin/users';
      case 'CLIENT':
        return '/marketplace';
      case 'AGRICULTEUR':
        return '/espace-agriculteur';
      case 'TRANSPORTEUR':
        return '/profil/transporteur';
      case 'RESPONSABLE_COOPERATIVE':
        return '/espace-cooperative';
      case 'RESPONSABLE_QUALITE':
        return '/espace-qualite';
      default:
        return '/marketplace';
    }
  }

  private refreshToken(refreshToken: string): Observable<AuthSession> {
    const body = new HttpParams()
      .set('grant_type', 'refresh_token')
      .set('client_id', MS1_API_CONFIG.keycloak.clientId)
      .set('refresh_token', refreshToken);

    return this.requestToken(body);
  }

  private requestToken(body: HttpParams): Observable<AuthSession> {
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

  private buildSession(tokenRes: KeycloakTokenResponse): AuthSession {
    const payload = this.decodeJwtPayload(tokenRes.access_token);
    const realmAccess = payload['realm_access'] as { roles?: unknown } | undefined;
    const realmRoles: unknown[] = Array.isArray(realmAccess?.roles) ? realmAccess.roles : [];
    const resourceAccess = payload['resource_access'] as
      | Record<string, { roles?: unknown } | undefined>
      | undefined;
    const clientAccess = resourceAccess?.[MS1_API_CONFIG.keycloak.clientId];
    const clientRoles: unknown[] = Array.isArray(clientAccess?.roles) ? clientAccess.roles : [];
    const allRoles = [...realmRoles, ...clientRoles];

    const roles = KNOWN_ROLES.filter((r) =>
      allRoles.some((candidate) => String(candidate).toUpperCase() === r)
    );

    const primaryRole: UserRole | null = roles[0] ?? null;
    const exp = payload['exp'];
    const expMs =
      typeof exp === 'number'
        ? exp * 1000
        : Date.now() + (tokenRes.expires_in || 300) * 1000;

    const fullName = [payload['given_name'], payload['family_name']]
      .filter(Boolean)
      .join(' ')
      .trim();

    return {
      accessToken: tokenRes.access_token,
      refreshToken: tokenRes.refresh_token,
      expiresAt: expMs,
      keycloakId: String(payload['sub'] ?? ''),
      username: String(payload['preferred_username'] ?? ''),
      email: payload['email'] ? String(payload['email']) : undefined,
      fullName: fullName || undefined,
      roles,
      primaryRole,
    };
  }

  private decodeJwtPayload(token: string): Record<string, unknown> {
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
    return JSON.parse(json) as Record<string, unknown>;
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
