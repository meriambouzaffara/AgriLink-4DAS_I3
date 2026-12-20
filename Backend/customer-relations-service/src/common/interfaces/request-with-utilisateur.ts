import type { Ms1UserProfileDto } from '../../user-management/dto/ms1-user-summary.dto';
import type { Request } from 'express';
import type { UtilisateurReferenceDto } from '../dto/references/utilisateur-reference.dto';

export interface RequestWithUtilisateur extends Request {
  ms1Profile?: Ms1UserProfileDto;
  utilisateur?: UtilisateurReferenceDto;
}
