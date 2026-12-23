import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { MS1_API_CONFIG } from '../config/ms1-api.config';
import {
  AdminCreateUserRequest,
  AdminSynchronizeUserRequest,
  CreateProfileRequest,
  PageResponse,
  PublicRegisterRequest,
  UpdateProfileRequest,
  UserResponse,
  UserRole,
  UserStatisticsResponse,
} from '../models/user.model';

@Injectable({
  providedIn: 'root',
})
export class UserApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = MS1_API_CONFIG.usersBaseUrl;

  register(payload: PublicRegisterRequest): Observable<UserResponse> {
    return this.http.post<UserResponse>(`${this.baseUrl}/register`, payload);
  }

  createMyProfile(payload: CreateProfileRequest): Observable<UserResponse> {
    return this.http.post<UserResponse>(this.baseUrl, payload);
  }

  getMyProfile(): Observable<UserResponse> {
    return this.http.get<UserResponse>(`${this.baseUrl}/me`);
  }

  updateMyProfile(payload: UpdateProfileRequest): Observable<UserResponse> {
    return this.http.put<UserResponse>(`${this.baseUrl}/me`, payload);
  }

  adminCreateUser(payload: AdminCreateUserRequest): Observable<UserResponse> {
    return this.http.post<UserResponse>(`${this.baseUrl}/admin/create`, payload);
  }

  synchronizeExistingUser(payload: AdminSynchronizeUserRequest): Observable<UserResponse> {
    return this.http.post<UserResponse>(`${this.baseUrl}/admin/synchronize-existing`, payload);
  }

  searchUsers(
    name?: string,
    role?: UserRole | '',
    page = 0,
    size = 10
  ): Observable<PageResponse<UserResponse>> {
    let params = new HttpParams()
      .set('page', String(page))
      .set('size', String(size));

    if (name && name.trim()) {
      params = params.set('name', name.trim());
    }
    if (role) {
      params = params.set('role', role);
    }

    return this.http.get<PageResponse<UserResponse>>(this.baseUrl, { params });
  }

  getStatistics(): Observable<UserStatisticsResponse> {
    return this.http.get<UserStatisticsResponse>(`${this.baseUrl}/statistics`);
  }

  getUserById(id: number): Observable<UserResponse> {
    return this.http.get<UserResponse>(`${this.baseUrl}/${id}`);
  }

  activateUser(id: number): Observable<UserResponse> {
    return this.http.patch<UserResponse>(`${this.baseUrl}/${id}/activate`, {});
  }

  deactivateUser(id: number): Observable<UserResponse> {
    return this.http.patch<UserResponse>(`${this.baseUrl}/${id}/deactivate`, {});
  }

  deleteUser(id: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/${id}`);
  }

  formatErrorMessage(err: unknown, fallback = 'Une erreur est survenue.'): string {
    if (!(err instanceof HttpErrorResponse)) {
      return fallback;
    }
    const backendMessage =
      typeof err.error === 'object' && err.error?.message
        ? String(err.error.message)
        : typeof err.error === 'object' && err.error?.detail
          ? String(err.error.detail)
          : '';

    switch (err.status) {
      case 0:
        return "Impossible de joindre l'API Gateway (port 9000) ou le service MS1.";
      case 400:
        return backendMessage || 'Données invalides ou opération non autorisée.';
      case 401:
        return backendMessage || 'Session expirée, compte désactivé ou non authentifié.';
      case 403:
        return backendMessage || "Accès refusé : vous n'avez pas les permissions requises.";
      case 404:
        return backendMessage || 'Ressource ou profil utilisateur introuvable.';
      case 409:
        return backendMessage || 'Conflit : cette ressource existe déjà ou possède des opérations actives.';
      case 502:
        return backendMessage || "Erreur de synchronisation avec le service d'authentification Keycloak.";
      case 503:
        return backendMessage || 'Service dépendant temporairement indisponible. Réessayez plus tard.';
      case 500:
        return backendMessage || "Erreur interne pendant l'inscription. Vérifiez la configuration Keycloak/MS1 ou consultez les journaux du service.";
      default:
        return backendMessage || fallback;
    }
  }
}
