import { Module } from '@nestjs/common';
import { OrderManagementService } from './order-management.service';

@Module({
  providers: [OrderManagementService],
  exports: [OrderManagementService],
})
export class OrderManagementModule {}
