import {
  BeforeApplicationShutdown,
  Injectable,
  Logger,
} from '@nestjs/common';

// eslint-disable-next-line @typescript-eslint/no-require-imports
const Eureka = require('eureka-js-client').Eureka;

interface EurekaPortValue {
  $?: number | string;
  '@enabled'?: boolean | string;
}

export interface EurekaInstance {
  hostName?: string;
  ipAddr?: string;
  status?: string;
  port?: EurekaPortValue | number;
  securePort?: EurekaPortValue | number;
}

interface EurekaClientLike {
  on(event: string, listener: (...args: unknown[]) => void): void;
  start(callback?: (error?: unknown) => void): void;
  stop(callback?: (error?: unknown) => void): void;
  getInstancesByAppId(appId: string): EurekaInstance[];
  fetchRegistry(callback?: (error?: unknown) => void): void;
}

@Injectable()
export class EurekaService implements BeforeApplicationShutdown {
  private readonly logger = new Logger(EurekaService.name);
  private readonly client: EurekaClientLike;
  private readonly enabled: boolean;
  private started = false;

  constructor() {
    const port = Number(process.env.PORT || 3007);
    const host = process.env.SERVICE_HOST || 'localhost';
    const appName = process.env.SERVICE_NAME || 'Customer_Relations_Service';
    this.enabled = process.env.EUREKA_ENABLED !== 'false';

    this.client = new Eureka({
      instance: {
        app: appName,
        instanceId: `${appName}:${host}:${port}`,
        hostName: host,
        ipAddr: process.env.SERVICE_IP || '127.0.0.1',
        statusPageUrl: `http://${host}:${port}/api/ms7/docs`,
        port: {
          $: port,
          '@enabled': 'true',
        },
        vipAddress: appName,
        dataCenterInfo: {
          '@class': 'com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo',
          name: 'MyOwn',
        },
      },
      eureka: {
        host: process.env.EUREKA_HOST || 'localhost',
        port: Number(process.env.EUREKA_PORT || 8761),
        servicePath: '/eureka/apps/',
        registerWithEureka: true,
        fetchRegistry: true,
      },
    }) as EurekaClientLike;
  }

  register(): void {
    if (!this.enabled) {
      this.logger.log('Eureka désactivé (EUREKA_ENABLED=false)');
      return;
    }

    this.client.on('registered', () => {
      this.logger.log('NestJS enregistré dans Eureka !');
    });

    this.client.on('error', (error: unknown) => {
      const message = this.formatError(error);
      this.logger.warn(`Erreur client Eureka : ${message}`);
    });

    this.started = true;
    this.client.start((error?: unknown) => {
      if (error) {
        const message = this.formatError(error);
        this.logger.warn(`Démarrage Eureka incomplet : ${message}`);
      }
    });
  }

  async getServiceBaseUrl(appName: string): Promise<string | null> {
    if (!this.enabled || !appName.trim()) {
      return null;
    }

    let instances = this.safeGetInstances(appName);

    if (instances.length === 0) {
      await this.refreshRegistry();
      instances = this.safeGetInstances(appName);
    }

    const upInstances = instances.filter(
      (instance) => instance.status?.toUpperCase() === 'UP',
    );
    const candidates = upInstances.length > 0 ? upInstances : instances;

    for (const instance of candidates) {
      const url = this.buildInstanceUrl(instance);
      if (url) {
        return url;
      }
    }

    return null;
  }

  beforeApplicationShutdown(): void {
    if (!this.started) {
      return;
    }
    this.started = false;
    this.client.stop();
    this.logger.log('NestJS déconnecté de Eureka');
  }

  private safeGetInstances(appName: string): EurekaInstance[] {
    try {
      const instances = this.client.getInstancesByAppId(appName);
      return Array.isArray(instances) ? instances : [];
    } catch {
      return [];
    }
  }

  private refreshRegistry(): Promise<void> {
    return new Promise((resolve) => {
      const timer = setTimeout(resolve, 2000);
      try {
        this.client.fetchRegistry(() => {
          clearTimeout(timer);
          resolve();
        });
      } catch {
        clearTimeout(timer);
        resolve();
      }
    });
  }

  private buildInstanceUrl(instance: EurekaInstance): string | null {
    const host = instance.hostName?.trim() || instance.ipAddr?.trim();
    if (!host) {
      return null;
    }

    const regularPort = this.extractEnabledPort(instance.port);
    if (regularPort) {
      return `http://${host}:${regularPort}`;
    }

    const securePort = this.extractEnabledPort(instance.securePort);
    if (securePort) {
      return `https://${host}:${securePort}`;
    }

    return null;
  }

  private extractEnabledPort(
    portConfig: EurekaPortValue | number | undefined,
  ): number | null {
    if (typeof portConfig === 'number') {
      return Number.isFinite(portConfig) && portConfig > 0 ? portConfig : null;
    }
    if (!portConfig || typeof portConfig !== 'object') {
      return null;
    }

    const enabledRaw = portConfig['@enabled'];
    const isEnabled =
      enabledRaw === undefined ||
      enabledRaw === true ||
      String(enabledRaw).toLowerCase() === 'true';
    if (!isEnabled) {
      return null;
    }

    const numericPort = Number(portConfig.$);
    return Number.isFinite(numericPort) && numericPort > 0
      ? numericPort
      : null;
  }

  private formatError(error: unknown): string {
    if (error instanceof Error) {
      return error.message;
    }
    if (typeof error === 'string') {
      return error;
    }
    return JSON.stringify(error);
  }
}
