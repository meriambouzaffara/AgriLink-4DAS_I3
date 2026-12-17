import { ApiProperty } from '@nestjs/swagger';

export class Ms1UserSummaryDto {
  @ApiProperty({ example: '1d61a4a5-b24b-4ef4-87e6-d9125c60f74c' })
  keycloakId: string;

  @ApiProperty({ example: 'Sami' })
  firstName: string;

  @ApiProperty({ example: 'Khelifi' })
  lastName: string;

  @ApiProperty({ example: '22112233' })
  phone: string;

  @ApiProperty({ example: 'Nabeul, Tunisie' })
  address: string;

  @ApiProperty({ example: 'AGRICULTEUR' })
  userRole: string;

  @ApiProperty({ example: 'ACTIVE' })
  status: string;
}

export class Ms1UserProfileDto extends Ms1UserSummaryDto {
  @ApiProperty({ example: 10 })
  id: number;

  @ApiProperty({ example: '2026-12-10T20:15:00' })
  createdAt: string;

  @ApiProperty({ example: '2026-12-10T20:15:00' })
  updatedAt: string;
}
