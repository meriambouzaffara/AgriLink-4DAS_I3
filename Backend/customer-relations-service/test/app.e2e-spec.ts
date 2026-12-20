import { HealthController } from '../src/health.controller';
import { INestApplication, ValidationPipe } from '@nestjs/common';
import { Test, TestingModule } from '@nestjs/testing';
import request from 'supertest';
import { App } from 'supertest/types';
import { ComplaintMessagesController } from '../src/complaint-messages/complaint-messages.controller';
import { ComplaintMessagesService } from '../src/complaint-messages/complaint-messages.service';
import { ComplaintsController } from '../src/complaints/complaints.controller';
import { ComplaintsService } from '../src/complaints/complaints.service';
import { ComplaintStatus } from '../src/complaints/enums/complaint-status.enum';
import { AllExceptionsFilter } from '../src/common/filters/all-exceptions.filter';
import { ReviewsController } from '../src/reviews/reviews.controller';
import { ReviewsService } from '../src/reviews/reviews.service';
import { UserManagementController } from '../src/user-management/user-management.controller';
import { UserManagementService } from '../src/user-management/user-management.service';

describe('Customer relations API (e2e)', () => {
  let app: INestApplication<App>;
  const reviewsService = {
    creerAvis: jest.fn().mockResolvedValue({ _id: '665f1f77bcf86cd799439011', note: 5 }),
    calculerMoyenneNotes: jest.fn().mockResolvedValue({
      agriculteurId: 'agri-001',
      moyenne: 0,
      nombreAvis: 0,
    }),
    obtenirAvisParAgriculteur: jest.fn().mockResolvedValue([]),
    obtenirAvisParId: jest.fn(),
    modifierAvis: jest.fn(),
    supprimerAvis: jest.fn().mockResolvedValue(undefined),
  };
  const complaintsService = {
    creerReclamation: jest.fn().mockResolvedValue({ statut: ComplaintStatus.OPEN }),
    obtenirMesReclamations: jest.fn().mockResolvedValue([]),
    obtenirToutesLesReclamations: jest.fn().mockResolvedValue([]),
    obtenirReclamationParId: jest.fn(),
    modifierStatut: jest.fn().mockResolvedValue({ statut: ComplaintStatus.IN_PROGRESS }),
    cloturerReclamation: jest.fn().mockResolvedValue({ statut: ComplaintStatus.CLOSED }),
  };
  const messagesService = {
    ajouterMessage: jest.fn().mockResolvedValue({ contenu: 'Bonjour' }),
    obtenirMessagesParReclamation: jest.fn().mockResolvedValue([]),
  };
  const userManagementService = {
    getUserByKeycloakId: jest.fn().mockResolvedValue({
      keycloakId: '1d61a4a5-b24b-4ef4-87e6-d9125c60f74c',
      firstName: 'Sami',
      lastName: 'Khelifi',
      userRole: 'AGRICULTEUR',
      status: 'ACTIVE',
    }),
    getAuthenticatedProfile: jest.fn().mockImplementation(async (auth: string) => ({
      id: 10,
      keycloakId: 'b92eaa21-f963-4934-923d-80d35f861234',
      firstName: 'Sami',
      lastName: 'Khelifi',
      userRole: auth === 'Bearer admin-jwt' ? 'ADMIN' : 'CLIENT',
      status: 'ACTIVE',
    })),
  };

  beforeEach(async () => {
    jest.clearAllMocks();
    const moduleFixture: TestingModule = await Test.createTestingModule({
      controllers: [
        HealthController,
        ReviewsController,
        ComplaintsController,
        ComplaintMessagesController,
        UserManagementController,
      ],
      providers: [
        { provide: ReviewsService, useValue: reviewsService },
        { provide: ComplaintsService, useValue: complaintsService },
        { provide: ComplaintMessagesService, useValue: messagesService },
        { provide: UserManagementService, useValue: userManagementService },
      ],
    }).compile();

    app = moduleFixture.createNestApplication();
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
    await app.init();
  });

  afterEach(async () => {
    await app.close();
  });

  it('expose la santé sans authentification', () =>
    request(app.getHttpServer()).get('/api/ms7/health')
      .expect(200, { status: 'UP', service: 'customer-relations-service' }));

  it('refuse un client sur la liste du personnel même avec un rôle déclaré', () =>
    request(app.getHttpServer()).get('/api/ms7/complaints')
      .set('Authorization', 'Bearer customer.jwt.token')
      .set('x-utilisateur-role', 'ADMIN')
      .expect(403));

  it('POST /api/ms7/reviews refuse une requête sans identité', () => {
    return request(app.getHttpServer())
      .post('/api/ms7/reviews')
      .send({
        clientId: 'b92eaa21-f963-4934-923d-80d35f861234',
        agriculteurId: 'agri-001',
        commandeId: '42',
        note: 5,
      })
      .expect(401);
  });

  it('POST /api/ms7/reviews refuse une note hors limites', () => {
    return request(app.getHttpServer())
      .post('/api/ms7/reviews')
      .set('Authorization', 'Bearer customer.jwt.token')
      .send({
        clientId: 'b92eaa21-f963-4934-923d-80d35f861234',
        agriculteurId: 'agri-001',
        commandeId: '42',
        note: 9,
      })
      .expect(400);
  });

  it('POST /api/ms7/reviews crée un avis pour un client', () => {
    return request(app.getHttpServer())
      .post('/api/ms7/reviews')
      .set('Authorization', 'Bearer customer.jwt.token')
      .send({
        clientId: 'b92eaa21-f963-4934-923d-80d35f861234',
        agriculteurId: 'agri-001',
        commandeId: '42',
        note: 5,
        commentaire: 'Produits frais',
      })
      .expect(201)
      .expect(() => {
        expect(reviewsService.creerAvis).toHaveBeenCalled();
      });
  });

  it('GET /api/ms7/reviews/agriculteur/:id/average ne requiert pas d’identité', () => {
    return request(app.getHttpServer())
      .get('/api/ms7/reviews/agriculteur/agri-001/average')
      .expect(200)
      .expect({ agriculteurId: 'agri-001', moyenne: 0, nombreAvis: 0 });
  });

  it('GET /api/ms7/complaints/mine est réservé au client', async () => {
    await request(app.getHttpServer())
      .get('/api/ms7/complaints/mine')
      .set('Authorization', 'Bearer admin-jwt')
      .expect(403);

    await request(app.getHttpServer())
      .get('/api/ms7/complaints/mine')
      .set('Authorization', 'Bearer customer.jwt.token')
      .expect(200);

    expect(complaintsService.obtenirMesReclamations).toHaveBeenCalled();
  });

  it('POST /api/ms7/complaints transmet le Bearer à la validation de commande', async () => {
    const payload = {
      clientId: 'b92eaa21-f963-4934-923d-80d35f861234',
      commandeId: '42',
      sujet: 'Colis incomplet',
      description: 'Il manque une caisse de tomates dans la livraison.',
    };
    await request(app.getHttpServer())
      .post('/api/ms7/complaints')
      .set('Authorization', 'Bearer customer.jwt.token')
      .send(payload)
      .expect(201);
    expect(complaintsService.creerReclamation).toHaveBeenCalledWith(
      payload,
      { id: payload.clientId, role: 'CLIENT', ms1UserId: 10, authorizationHeader: 'Bearer customer.jwt.token' },
    );
  });

  it('PATCH /api/ms7/complaints/:id/status clôture via le service dédié', () => {
    return request(app.getHttpServer())
      .patch('/api/ms7/complaints/665f1f77bcf86cd799439011/status')
      .set('Authorization', 'Bearer admin-jwt')
      .send({ statut: 'CLOSED' })
      .expect(200)
      .expect(() => {
        expect(complaintsService.cloturerReclamation).toHaveBeenCalled();
        expect(complaintsService.modifierStatut).not.toHaveBeenCalled();
      });
  });

  it('POST /api/ms7/complaints/:id/messages valide le contenu', () => {
    return request(app.getHttpServer())
      .post('/api/ms7/complaints/665f1f77bcf86cd799439011/messages')
      .set('Authorization', 'Bearer customer.jwt.token')
      .send({ auteurId: 'b92eaa21-f963-4934-923d-80d35f861234', contenu: '' })
      .expect(400);
  });

  it('GET /api/ms7/users/keycloak/:keycloakId interroge UserManagementService', () => {
    return request(app.getHttpServer())
      .get('/api/ms7/users/keycloak/1d61a4a5-b24b-4ef4-87e6-d9125c60f74c')
      .set('Authorization', 'Bearer admin-jwt')
      .expect(200)
      .expect(() => {
        expect(userManagementService.getUserByKeycloakId).toHaveBeenCalledWith(
          '1d61a4a5-b24b-4ef4-87e6-d9125c60f74c',
          'Bearer admin-jwt',
        );
      });
  });

  it('GET /api/ms7/users/me interroge le profil courant MS1', () => {
    return request(app.getHttpServer())
      .get('/api/ms7/users/me')
      .set('Authorization', 'Bearer user-jwt')
      .expect(200)
      .expect(() => {
        expect(userManagementService.getAuthenticatedProfile).toHaveBeenCalledWith(
          'Bearer user-jwt',
        );
      });
  });
});
