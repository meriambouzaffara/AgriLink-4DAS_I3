import { ExecutionContext, ForbiddenException, UnauthorizedException } from '@nestjs/common';
import { UserManagementService } from '../../user-management/user-management.service';
import { UtilisateurGuard } from './utilisateur.guard';

describe('UtilisateurGuard', () => {
  const profile = {
    id: 12, keycloakId: 'b92eaa21-f963-4934-923d-80d35f861234',
    userRole: 'CLIENT', status: 'ACTIVE',
  };
  const getAuthenticatedProfile = jest.fn();
  const guard = new UtilisateurGuard({ getAuthenticatedProfile } as unknown as UserManagementService);

  function setup(authorization?: string) {
    const headers: Record<string, string | undefined> = {
      authorization, 'x-utilisateur-id': 'other', 'x-utilisateur-role': 'ADMIN',
    };
    const request = { header: (key: string) => headers[key] };
    const context = { switchToHttp: () => ({ getRequest: () => request }) } as ExecutionContext;
    return { context, request };
  }

  beforeEach(() => {
    getAuthenticatedProfile.mockReset().mockResolvedValue(profile);
  });

  it.each([undefined, 'Basic abc', 'Bearer', 'Bearer one two'])(
    'refuse une autorisation absente ou mal formée (%s)', async value => {
      await expect(guard.canActivate(setup(value).context)).rejects.toBeInstanceOf(UnauthorizedException);
      expect(getAuthenticatedProfile).not.toHaveBeenCalled();
    },
  );

  it('ignore les en-têtes déclaratifs et utilise le profil MS1', async () => {
    const { context, request } = setup('Bearer test');
    await expect(guard.canActivate(context)).resolves.toBe(true);
    expect(getAuthenticatedProfile).toHaveBeenCalledWith('Bearer test');
    expect(request).toMatchObject({ utilisateur: {
      id: profile.keycloakId, role: 'CLIENT', ms1UserId: 12, authorizationHeader: 'Bearer test',
    } });
  });

  it.each([{status: 'INACTIVE'}, {id: 0}, {keycloakId: 'invalid'}, {userRole: 'UNKNOWN'}])(
    'refuse un profil inactif ou invalide (%p)', async fields => {
      getAuthenticatedProfile.mockResolvedValueOnce({ ...profile, ...fields });
      await expect(guard.canActivate(setup('Bearer test').context)).rejects.toBeInstanceOf(ForbiddenException);
    },
  );
});
