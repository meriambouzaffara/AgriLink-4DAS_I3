import { UserRole } from '../../enums/user-role.enum';

// Contexte interne de la requête, jamais renvoyé dans une réponse.
export class UtilisateurReferenceDto {
  id: string;
  role: UserRole;
  ms1UserId: number;
  authorizationHeader: string;
}
