import { getModelToken } from '@nestjs/mongoose';
import { Test, TestingModule } from '@nestjs/testing';
import { UtilisateurReferenceDto } from '../common/dto/references/utilisateur-reference.dto';
import { UserRole } from '../common/enums/user-role.enum';
import { ComplaintsService } from './complaints.service';
import { ComplaintStatus } from './enums/complaint-status.enum';
import { Complaint } from './schemas/complaint.schema';
import { UserManagementService } from '../user-management/user-management.service';
import { OrderManagementService } from '../order-management/order-management.service';
import {
  BadRequestException,
  ForbiddenException,
  NotFoundException,
  ServiceUnavailableException,
} from '@nestjs/common';

const client: UtilisateurReferenceDto = {
  id: 'b92eaa21-f963-4934-923d-80d35f861234',
  ms1UserId: 12,
  authorizationHeader: 'Bearer valid.jwt.token',
  role: UserRole.CLIENT,
};

const agriculteur: UtilisateurReferenceDto = {
  id: 'agri-001',
  ms1UserId: 12,
  authorizationHeader: 'Bearer valid.jwt.token',
  role: UserRole.AGRICULTEUR,
};

const admin: UtilisateurReferenceDto = {
  id: 'admin-001',
  ms1UserId: 12,
  authorizationHeader: 'Bearer valid.jwt.token',
  role: UserRole.ADMIN,
};

describe('ComplaintsService', () => {
  let service: ComplaintsService;
  let complaintModel: jest.Mock & { findById: jest.Mock; find: jest.Mock };
  let orders: { verifyCustomerOrder: jest.Mock };
  const bearer = 'Bearer valid.jwt.token';
  const request = {
    clientId: client.id,
    commandeId: '42',
    sujet: 'Colis incomplet',
    description: 'Il manque une caisse de tomates dans la livraison.',
  };

  beforeEach(async () => {
    orders = { verifyCustomerOrder: jest.fn().mockResolvedValue(undefined) };
    complaintModel = Object.assign(
      jest.fn().mockImplementation((data: Record<string, unknown>) => {
        const document = {
          ...data,
          save: jest.fn(),
        };
        document.save.mockResolvedValue(document);
        return document;
      }),
      {
        findById: jest.fn(),
        find: jest.fn(),
      },
    );

    const module: TestingModule = await Test.createTestingModule({
      providers: [
        ComplaintsService,
        { provide: getModelToken(Complaint.name), useValue: complaintModel },
        { provide: UserManagementService, useValue: {} },
        { provide: OrderManagementService, useValue: orders },
      ],
    }).compile();

    service = module.get(ComplaintsService);
  });

  it('crée une réclamation au statut OPEN', async () => {
    const created = await service.creerReclamation({ ...request, clientId: undefined }, client);

    expect(created.statut).toBe(ComplaintStatus.OPEN);
    expect(created.clientId).toBe(client.id);
    expect(orders.verifyCustomerOrder).toHaveBeenCalledWith('42', bearer);
  });

  it('ne sauvegarde pas une commande inexistante ou appartenant à un autre client', async () => {
    orders.verifyCustomerOrder.mockRejectedValue(
      new NotFoundException('Commande introuvable'),
    );
    await expect(service.creerReclamation(request, client)).rejects.toBeInstanceOf(
      NotFoundException,
    );
    expect(complaintModel).not.toHaveBeenCalled();
  });

  it('refuse une référence client différente du profil MS1', async () => {
    await expect(
      service.creerReclamation(
        { ...request, clientId: '11111111-1111-4111-8111-111111111111' },
        client,
      ),
    ).rejects.toBeInstanceOf(ForbiddenException);
    expect(complaintModel).not.toHaveBeenCalled();
  });

  it('ne sauvegarde pas si MS3 signale un identifiant invalide ou est indisponible', async () => {
    for (const failure of [
      new BadRequestException('commandeId invalide'),
      new ServiceUnavailableException('MS3 indisponible'),
    ]) {
      orders.verifyCustomerOrder.mockRejectedValueOnce(failure);
      await expect(service.creerReclamation(request, client)).rejects.toBeInstanceOf(
        failure.constructor,
      );
    }
    expect(complaintModel).not.toHaveBeenCalled();
  });

  it('refuse une transition de statut invalide', async () => {
    const complaint = {
      statut: ComplaintStatus.OPEN,
      save: jest.fn(),
    };
    complaintModel.findById.mockReturnValue({
      exec: jest.fn().mockResolvedValue(complaint),
    });

    await expect(
      service.modifierStatut(
        '665f1f77bcf86cd799439011',
        { statut: ComplaintStatus.RESOLVED },
        agriculteur,
      ),
    ).rejects.toThrow('Transition de statut interdite');
    expect(complaint.save).not.toHaveBeenCalled();
  });

  it('laisse un agriculteur passer la réclamation en cours', async () => {
    const complaint = {
      statut: ComplaintStatus.OPEN,
      dateModification: new Date('2026-01-01'),
      save: jest.fn(),
    };
    complaint.save.mockResolvedValue(complaint);
    complaintModel.findById.mockReturnValue({
      exec: jest.fn().mockResolvedValue(complaint),
    });

    const updated = await service.modifierStatut(
      '665f1f77bcf86cd799439011',
      { statut: ComplaintStatus.IN_PROGRESS },
      agriculteur,
    );

    expect(updated.statut).toBe(ComplaintStatus.IN_PROGRESS);
  });

  it('interdit à un agriculteur de clôturer une réclamation', async () => {
    await expect(
      service.cloturerReclamation('665f1f77bcf86cd799439011', agriculteur),
    ).rejects.toThrow(
      'Seul un administrateur ou le service client peut clôturer une réclamation',
    );
  });

  it('permet à un administrateur de clôturer une réclamation ouverte', async () => {
    const complaint = {
      statut: ComplaintStatus.IN_PROGRESS,
      save: jest.fn(),
    };
    complaint.save.mockResolvedValue(complaint);
    complaintModel.findById.mockReturnValue({
      exec: jest.fn().mockResolvedValue(complaint),
    });

    const closed = await service.cloturerReclamation(
      '665f1f77bcf86cd799439011',
      admin,
    );

    expect(closed.statut).toBe(ComplaintStatus.CLOSED);
  });
});
