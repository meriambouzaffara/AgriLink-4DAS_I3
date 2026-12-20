import {
  BadRequestException,
  ForbiddenException,
  HttpException,
  Injectable,
  Logger,
  NotFoundException,
  Optional,
  ServiceUnavailableException,
  UnauthorizedException,
} from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { EurekaService } from '../eureka/eureka.service';
import {
  Ms1UserProfileDto,
  Ms1UserSummaryDto,
} from './dto/ms1-user-summary.dto';

interface CachedToken {
  accessToken: string;
  expiresAtMs: number;
}

@Injectable()
export class UserManagementService {
  private readonly logger = new Logger(UserManagementService.name);
  private readonly serviceName: string;
  private readonly fallbackBaseUrl: string;
  private readonly timeoutMs: number;
  private cachedServiceToken: CachedToken | null = null;

  constructor(
    @Optional() private readonly eurekaService?: EurekaService,
    @Optional() private readonly configService?: ConfigService,
  ) {
    this.serviceName =
      this.getConfig('MS1_SERVICE_NAME') || 'USER-MANAGEMENT-SERVICE';
    this.fallbackBaseUrl = this.getConfig('MS1_BASE_URL').replace(/\/+$/, '');

    const rawTimeout = Number(this.getConfig('MS1_TIMEOUT_MS') || 5000);
    this.timeoutMs =
      Number.isFinite(rawTimeout) && rawTimeout > 0 ? rawTimeout : 5000;
  }

  async getUserByKeycloakId(
    keycloakId: string,
    authorizationHeader?: string,
  ): Promise<Ms1UserSummaryDto> {
    const authHeader = await this.resolveAuthorizationHeader(
      authorizationHeader,
      true,
    );
    return this.requestJson<Ms1UserSummaryDto>(
      `/api/ms1/users/keycloak/${encodeURIComponent(keycloakId)}`,
      authHeader,
    );
  }

  async getAuthenticatedProfile(
    authorizationHeader?: string,
  ): Promise<Ms1UserProfileDto> {
    const authHeader = await this.resolveAuthorizationHeader(
      authorizationHeader,
      false,
    );
    return this.requestJson<Ms1UserProfileDto>('/api/ms1/users/me', authHeader);
  }

  private async resolveBaseUrl(): Promise<string> {
    if (this.eurekaService) {
      const discoveredUrl = await this.eurekaService.getServiceBaseUrl(
        this.serviceName,
      );
      if (discoveredUrl) {
        return discoveredUrl.replace(/\/+$/, '');
      }
    }

    if (this.fallbackBaseUrl) {
      this.logger.warn(
        `Instance ${this.serviceName} non trouvée dans Eureka, utilisation de MS1_BASE_URL (${this.fallbackBaseUrl})`,
      );
      return this.fallbackBaseUrl;
    }

    throw new ServiceUnavailableException(
      `Service MS1 (${this.serviceName}) introuvable dans Eureka et MS1_BASE_URL non configuré`,
    );
  }

  private async resolveAuthorizationHeader(
    incomingAuthHeader: string | undefined,
    allowServiceToken: boolean,
  ): Promise<string> {
    const trimmed = incomingAuthHeader?.trim();
    if (trimmed) {
      if (!/^Bearer\s+\S+$/i.test(trimmed)) {
        throw new UnauthorizedException(
          "Format de l'en-tête Authorization invalide (Bearer <jwt> attendu)",
        );
      }
      return `Bearer ${trimmed.replace(/^Bearer\s+/i, '')}`;
    }

    if (allowServiceToken) {
      const serviceToken = await this.fetchConfiguredServiceToken();
      if (serviceToken) {
        return `Bearer ${serviceToken}`;
      }
    }

    throw new UnauthorizedException(
      'En-tête Authorization Bearer requis pour interroger MS1',
    );
  }

  private async fetchConfiguredServiceToken(): Promise<string | null> {
    const tokenUrl = this.getConfig('KEYCLOAK_TOKEN_URL');
    const clientId = this.getConfig('KEYCLOAK_CLIENT_ID');
    const clientSecret = this.getConfig('KEYCLOAK_CLIENT_SECRET');
    const username = this.getConfig('KEYCLOAK_SERVICE_USERNAME');
    const password = this.getConfig('KEYCLOAK_SERVICE_PASSWORD');

    if (!tokenUrl || !clientId) {
      return null;
    }

    if (
      this.cachedServiceToken &&
      Date.now() < this.cachedServiceToken.expiresAtMs
    ) {
      return this.cachedServiceToken.accessToken;
    }

    const params = new URLSearchParams({ client_id: clientId });
    if (clientSecret && (!username || !password)) {
      params.set('grant_type', 'client_credentials');
      params.set('client_secret', clientSecret);
    } else if (username && password) {
      params.set('grant_type', 'password');
      params.set('username', username);
      params.set('password', password);
      if (clientSecret) {
        params.set('client_secret', clientSecret);
      }
    } else {
      return null;
    }

    try {
      const response = await this.fetchWithTimeout(tokenUrl, {
        method: 'POST',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
        body: params.toString(),
      });

      if (!response.ok) {
        this.logger.warn(
          `Échec d'obtention du jeton Keycloak pour MS7 (statut ${response.status})`,
        );
        return null;
      }

      const data = (await response.json()) as {
        access_token?: string;
        expires_in?: number;
      };
      if (!data.access_token) {
        return null;
      }

      const expiresInSec = Number(data.expires_in || 60);
      const ttlMs = Math.max(expiresInSec - 30, 10) * 1000;
      this.cachedServiceToken = {
        accessToken: data.access_token,
        expiresAtMs: Date.now() + ttlMs,
      };
      return data.access_token;
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      this.logger.warn(`Impossible de joindre Keycloak : ${message}`);
      return null;
    }
  }

  private async requestJson<T>(
    path: string,
    authorizationHeader: string,
  ): Promise<T> {
    const baseUrl = await this.resolveBaseUrl();
    const targetUrl = `${baseUrl}${path}`;

    let response: Response;
    try {
      response = await this.fetchWithTimeout(targetUrl, {
        method: 'GET',
        headers: {
          Accept: 'application/json',
          Authorization: authorizationHeader,
        },
      });
    } catch (error) {
      const reason = error instanceof Error ? error.message : String(error);
      this.logger.error(`Erreur appel MS1 (${targetUrl}) : ${reason}`);
      throw new ServiceUnavailableException(
        'Le microservice User Management (MS1) est indisponible ou ne répond pas à temps',
      );
    }

    if (!response.ok) {
      const remoteMessage = await this.extractRemoteMessage(response);
      throw this.mapRemoteHttpError(response.status, remoteMessage);
    }

    return (await response.json()) as T;
  }

  private async fetchWithTimeout(
    url: string,
    init: RequestInit,
  ): Promise<Response> {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), this.timeoutMs);
    try {
      return await fetch(url, { ...init, signal: controller.signal });
    } finally {
      clearTimeout(timer);
    }
  }

  private async extractRemoteMessage(
    response: Response,
  ): Promise<string | undefined> {
    try {
      const text = await response.text();
      if (!text) {
        return undefined;
      }
      const parsed = JSON.parse(text) as { message?: string };
      return typeof parsed.message === 'string' && parsed.message.trim()
        ? parsed.message.trim()
        : undefined;
    } catch {
      return undefined;
    }
  }

  private mapRemoteHttpError(
    status: number,
    remoteMessage?: string,
  ): HttpException {
    switch (status) {
      case 400:
        return new BadRequestException(
          remoteMessage || 'Requête invalide envoyée à MS1',
        );
      case 401:
        return new UnauthorizedException(
          remoteMessage || 'Jeton Keycloak absent, invalide ou expiré (MS1)',
        );
      case 403:
        return new ForbiddenException(
          remoteMessage ||
            'Accès refusé par MS1 : droits insuffisants (rôle ADMIN requis)',
        );
      case 404:
        return new NotFoundException(
          remoteMessage || 'Utilisateur introuvable dans MS1',
        );
      default:
        if (status >= 500) {
          return new ServiceUnavailableException(
            remoteMessage ||
              `Le microservice User Management (MS1) a répondu avec l'erreur ${status}`,
          );
        }
        return new HttpException(
          remoteMessage || `Erreur retournée par MS1 (${status})`,
          status,
        );
    }
  }

  private getConfig(key: string): string {
    const fromConfig = this.configService?.get<string>(key);
    if (typeof fromConfig === 'string') {
      return fromConfig.trim();
    }
    return (process.env[key] ?? '').trim();
  }
}
