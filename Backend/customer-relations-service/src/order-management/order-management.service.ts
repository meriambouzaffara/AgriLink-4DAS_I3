import {
  BadRequestException,
  ForbiddenException,
  HttpException,
  Injectable,
  Logger,
  NotFoundException,
  ServiceUnavailableException,
  UnauthorizedException,
} from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { EurekaService } from '../eureka/eureka.service';

const MAX_JAVA_LONG = 9223372036854775807n;

@Injectable()
export class OrderManagementService {
  private readonly logger = new Logger(OrderManagementService.name);
  private readonly serviceName: string;
  private readonly fallbackBaseUrl: string;
  private readonly timeoutMs: number;

  constructor(
    private readonly eurekaService: EurekaService,
    private readonly configService: ConfigService,
  ) {
    this.serviceName = this.getConfig('MS3_SERVICE_NAME') || 'ORDER-SERVICE';
    this.fallbackBaseUrl = this.getConfig('MS3_BASE_URL').replace(/\/+$/, '');
    const configuredTimeout = Number(this.getConfig('MS3_TIMEOUT_MS') || 5000);
    this.timeoutMs =
      Number.isFinite(configuredTimeout) && configuredTimeout > 0
        ? configuredTimeout
        : 5000;
  }

  async verifyCustomerOrder(
    commandeId: string,
    authorization?: string,
  ): Promise<void> {
    if (
      !/^[1-9][0-9]*$/.test(commandeId) ||
      BigInt(commandeId) > MAX_JAVA_LONG
    ) {
      throw new BadRequestException(
        'commandeId doit être un identifiant décimal Long positif',
      );
    }

    const bearer = authorization?.trim();
    if (!bearer || !/^Bearer\s+\S+$/i.test(bearer)) {
      throw new UnauthorizedException('Authorization Bearer requis');
    }

    let discovered: string | null;
    try {
      discovered = await this.eurekaService.getServiceBaseUrl(this.serviceName);
    } catch {
      discovered = null;
    }
    const baseUrl = (discovered || this.fallbackBaseUrl).replace(/\/+$/, '');
    if (!baseUrl) {
      throw new ServiceUnavailableException(
        'Le microservice Order Management (MS3) est introuvable',
      );
    }

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), this.timeoutMs);
    let response: Response;
    try {
      response = await fetch(
        `${baseUrl}/api/orders/${encodeURIComponent(commandeId)}`,
        {
          method: 'GET',
          headers: { Accept: 'application/json', Authorization: bearer },
          signal: controller.signal,
        },
      );
    } catch (error) {
      const reason = error instanceof Error ? error.message : String(error);
      this.logger.error(`Appel MS3 indisponible : ${reason}`);
      throw new ServiceUnavailableException(
        'Le microservice Order Management (MS3) est indisponible ou ne répond pas à temps',
      );
    } finally {
      clearTimeout(timer);
    }

    if (response.status === 200) return;
    if (response.ok) {
      throw new ServiceUnavailableException('Réponse MS3 inattendue');
    }
    switch (response.status) {
      case 400:
        throw new BadRequestException('Identifiant de commande invalide (MS3)');
      case 401:
        throw new UnauthorizedException('Jeton client rejeté par MS3');
      case 403:
        throw new ForbiddenException('Accès à la commande refusé par MS3');
      case 404:
        throw new NotFoundException('Commande introuvable');
      default:
        if (response.status >= 500) {
          throw new ServiceUnavailableException(
            'Le microservice Order Management (MS3) est indisponible',
          );
        }
        throw new HttpException(
          `Erreur retournée par MS3 (${response.status})`,
          response.status,
        );
    }
  }

  private getConfig(key: string): string {
    const configured = this.configService.get<string>(key);
    return (typeof configured === 'string' ? configured : process.env[key] || '').trim();
  }
}
