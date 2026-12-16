import { ValidationPipe } from '@nestjs/common';
import { NestFactory } from '@nestjs/core';
import { DocumentBuilder, SwaggerModule } from '@nestjs/swagger';
import { AppModule } from './app.module';
import { EurekaService } from './eureka/eureka.service';
import {
  UTILISATEUR_ID_HEADER,
  UTILISATEUR_ROLE_HEADER,
} from './common/constants/auth-headers';
import { AllExceptionsFilter } from './common/filters/all-exceptions.filter';

async function bootstrap() {
  const app = await NestFactory.create(AppModule);

  app.setGlobalPrefix('api/ms7');
  app.useGlobalPipes(
    new ValidationPipe({
      whitelist: true,
      forbidNonWhitelisted: true,
      transform: true,
      transformOptions: { enableImplicitConversion: true },
    }),
  );
  app.useGlobalFilters(new AllExceptionsFilter());
  app.enableShutdownHooks();

  const config = new DocumentBuilder()
    .setTitle('AgriLink MS7 - Customer Relations')
    .setDescription(
      'Gestion des avis, des réclamations et des messages. ' +
        `L'identité locale utilise ${UTILISATEUR_ID_HEADER} et ${UTILISATEUR_ROLE_HEADER}, ` +
        'et la communication synchrone vers MS1 (User Management) utilise Eureka et un jeton Bearer Keycloak.',
    )
    .setVersion('1.0')
    .addBearerAuth(
      { type: 'http', scheme: 'bearer', bearerFormat: 'JWT' },
      'bearer',
    )
    .addApiKey(
      { type: 'apiKey', in: 'header', name: UTILISATEUR_ID_HEADER },
      'utilisateur-id',
    )
    .addApiKey(
      { type: 'apiKey', in: 'header', name: UTILISATEUR_ROLE_HEADER },
      'utilisateur-role',
    )
    .build();

  const document = SwaggerModule.createDocument(app, config);
  SwaggerModule.setup('docs', app, document, { useGlobalPrefix: true });

  const port = process.env.PORT ?? 3007;
  await app.listen(port);
   // Enregistrer NestJS dans Eureka
    app.get(EurekaService).register();
}

void bootstrap();
