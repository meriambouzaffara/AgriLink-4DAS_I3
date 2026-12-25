import { Component, computed, input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { DeliveryStatus } from '../../../models/delivery.model';
import { getDeliveryStatusIcon, getDeliveryStatusLabel } from '../delivery-labels';

@Component({
  selector: 'app-delivery-status-badge',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './delivery-status-badge.html',
  styleUrl: './delivery-status-badge.css',
})
export class DeliveryStatusBadge {
  readonly status = input.required<DeliveryStatus>();
  readonly showIcon = input<boolean>(true);

  readonly label = computed(() => getDeliveryStatusLabel(this.status()));
  readonly iconClass = computed(() => getDeliveryStatusIcon(this.status()));
  readonly statusClass = computed(() => `badge-${this.status().toLowerCase()}`);
}
