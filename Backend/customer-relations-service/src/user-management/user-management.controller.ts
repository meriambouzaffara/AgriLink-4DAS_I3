import { Controller, Get, Headers, Param, Req, UseGuards } from '@nestjs/common';
import {
  ApiBearerAuth,
  ApiForbiddenResponse,
  ApiNotFoundResponse,
  ApiOkResponse,
  ApiOperation,
  ApiServiceUnavailableResponse,
  ApiTags,
  ApiUnauthorizedResponse,
} from '@nestjs/swagger';
import { UtilisateurGuard } from '../common/guards/utilisateur.guard';
import type { RequestWithUtilisateur } from '../common/interfaces/request-with-utilisateur';
import { ParseExternalIdPipe } from '../common/pipes/parse-external-id.pipe';
import {
  Ms1UserProfileDto,
  Ms1UserSummaryDto,
} from './dto/ms1-user-summary.dto';
import { UserManagementService } from './user-management.service';

@ApiTags('users (MS1)')
@ApiBearerAuth('bearer')
@UseGuards(UtilisateurGuard)
@Controller('users')
export class UserManagementController {
  constructor(private readonly userManagementService: UserManagementService) {}

  @Get('me')
  @ApiOperation({
    summary: 'Récupérer le profil de l’utilisateur connecté depuis MS1',
    description:
      'Relais synchrone vers GET /api/ms1/users/me via Eureka. Nécessite un jeton Keycloak Bearer valide.',
  })
  @ApiOkResponse({
    description: 'Profil complet retourné par MS1',
    type: Ms1UserProfileDto,
  })
  @ApiUnauthorizedResponse({ description: 'Jeton Bearer absent ou invalide' })
  @ApiServiceUnavailableResponse({
    description: 'MS1 introuvable dans Eureka ou indisponible',
  })
  getCurrentUserProfile(@Req() request: RequestWithUtilisateur) {
    return request.ms1Profile;
  }

  @Get('keycloak/:keycloakId')
  @ApiOperation({
    summary: 'Récupérer un résumé utilisateur par keycloakId depuis MS1',
    description:
      'Appelle de façon synchrone GET /api/ms1/users/keycloak/{keycloakId} sur MS1 via Eureka. Requiert un jeton Keycloak ayant le rôle ADMIN.',
  })
  @ApiOkResponse({
    description: 'Résumé utilisateur retourné par MS1',
    type: Ms1UserSummaryDto,
  })
  @ApiUnauthorizedResponse({ description: 'Jeton Bearer absent ou invalide' })
  @ApiForbiddenResponse({ description: 'Rôle ADMIN requis côté MS1' })
  @ApiNotFoundResponse({ description: 'Utilisateur introuvable dans MS1' })
  @ApiServiceUnavailableResponse({
    description: 'MS1 introuvable dans Eureka ou indisponible',
  })
  getUserByKeycloakId(
    @Param('keycloakId', ParseExternalIdPipe) keycloakId: string,
    @Headers('authorization') authorization?: string,
  ) {
    return this.userManagementService.getUserByKeycloakId(
      keycloakId,
      authorization,
    );
  }
}
