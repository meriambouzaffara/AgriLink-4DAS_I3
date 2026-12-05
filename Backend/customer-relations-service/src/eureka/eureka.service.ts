
import {
    Injectable,
    Logger,
    BeforeApplicationShutdown
} from '@nestjs/common';

const Eureka = require('eureka-js-client').Eureka;

@Injectable()
export class EurekaService
    implements BeforeApplicationShutdown {

    private readonly logger = new Logger(EurekaService.name);
    private client: any;

    constructor() {

        const PORT = Number(process.env.PORT || 3000);
        const HOST = process.env.SERVICE_HOST || 'localhost';
        const APP_NAME = 'Customer_Relations_Service';

        this.client = new Eureka({

            instance: {
                app: APP_NAME,
                instanceId: `${APP_NAME}:${HOST}:${PORT}`,
                hostName: HOST,
                ipAddr: '127.0.0.1',

                statusPageUrl: `http://${HOST}:${PORT}/`,

                port: {
                    '$': PORT,
                    '@enabled': 'true'
                },

                vipAddress: APP_NAME,

                dataCenterInfo: {
                    '@class':
                    'com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo',
                    name: 'MyOwn'
                }
            },

            eureka: {
                host: process.env.EUREKA_HOST || 'localhost',
                port: Number(process.env.EUREKA_PORT || 8761),
                servicePath: '/eureka/apps/',
                registerWithEureka: true,
                fetchRegistry: true
            }
        });
    }

    register() {

        this.client.on('registered', () => {
            this.logger.log('NestJS registered in Eureka!');
        });

        this.client.start();
    }

    beforeApplicationShutdown() {
        this.client.stop();
        this.logger.log('NestJS disconnected from Eureka');
    }
}
