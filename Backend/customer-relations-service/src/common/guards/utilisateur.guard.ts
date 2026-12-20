import {
  CanActivate,
  ExecutionContext,
  ForbiddenException,
  Injectable,
  UnauthorizedException,
} from '@nestjs/common';
import { UserManagementService } from '../../user-management/user-management.service';
import { normalizeUserRole } from '../enums/user-role.enum';
import { RequestWithUtilisateur } from '../interfaces/request-with-utilisateur';

@Injectable()
export class UtilisateurGuard implements CanActivate {
  constructor(private readonly users: UserManagementService) {}

  async canActivate(context: ExecutionContext): Promise<boolean> {
    const request = context.switchToHttp().getRequest<RequestWithUtilisateur>();
    const authorizationHeader = request.header('authorization')?.trim();
    if (!authorizationHeader || !/^Bearer +[^\s,]+$/i.test(authorizationHeader)) {
      throw new UnauthorizedException('Authorization Bearer requis');
    }

    const profile = await this.users.getAuthenticatedProfile(authorizationHeader);
    if (profile.status !== 'ACTIVE') {
      throw new ForbiddenException('Profil MS1 inactif');
    }
    const role = normalizeUserRole(profile.userRole);
    if (!role || !Number.isSafeInteger(profile.id) || profile.id <= 0 ||
        !/^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i.test(profile.keycloakId)) {
      throw new ForbiddenException('Profil MS1 invalide');
    }

    request.ms1Profile = profile;
    request.utilisateur = {
      id: profile.keycloakId,
      role,
      ms1UserId: profile.id,
      authorizationHeader,
    };
    return true;
  }
}
