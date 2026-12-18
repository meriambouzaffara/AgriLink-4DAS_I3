export type UserRole =
  | 'CLIENT'
  | 'AGRICULTEUR'
  | 'TRANSPORTEUR'
  | 'RESPONSABLE_COOPERATIVE'
  | 'RESPONSABLE_QUALITE'
  | 'ADMIN';

export type SelfRegisterRole = 'CLIENT' | 'AGRICULTEUR' | 'TRANSPORTEUR';
export type AdminAssignableRole = 'RESPONSABLE_COOPERATIVE' | 'RESPONSABLE_QUALITE';
export type UserStatus = 'ACTIVE' | 'INACTIVE';

export interface UserResponse {
  id: number;
  keycloakId: string;
  firstName: string;
  lastName: string;
  phone: string | null;
  address: string | null;
  userRole: UserRole;
  status: UserStatus;
  createdAt: string;
  updatedAt: string;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first?: boolean;
  last?: boolean;
}

export interface UserStatisticsResponse {
  totalUsers: number;
  byRole: Record<UserRole, number>;
}

export interface PublicRegisterRequest {
  username: string;
  email: string;
  password: string;
  firstName: string;
  lastName: string;
  phone?: string;
  address?: string;
  userRole: SelfRegisterRole;
}

export interface CreateProfileRequest {
  firstName: string;
  lastName: string;
  phone?: string;
  address?: string;
  userRole: SelfRegisterRole;
}

export interface UpdateProfileRequest {
  firstName: string;
  lastName: string;
  phone?: string;
  address?: string;
}

export interface AdminCreateUserRequest {
  username: string;
  email: string;
  password: string;
  firstName: string;
  lastName: string;
  phone?: string;
  address?: string;
  userRole: AdminAssignableRole;
}

export interface AdminSynchronizeUserRequest {
  username: string;
  phone?: string;
  address?: string;
}

export interface ApiErrorResponse {
  timestamp?: string;
  status: number;
  error: string;
  message: string;
  path?: string;
}

export interface AuthSession {
  accessToken: string;
  refreshToken?: string;
  expiresAt: number;
  keycloakId: string;
  username: string;
  email?: string;
  fullName?: string;
  roles: UserRole[];
  primaryRole: UserRole | null;
}
