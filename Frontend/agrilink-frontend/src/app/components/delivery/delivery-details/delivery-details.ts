import { Component, input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { DeliveryResponse } from '../../../models/delivery.model';
import { DeliveryStatusBadge } from '../delivery-status-badge/delivery-status-badge';
import { formatDeliveryDateTime } from '../delivery-labels';

@Component({
  selector: 'app-delivery-details',
  standalone: true,
  imports: [CommonModule, DeliveryStatusBadge],
  templateUrl: './delivery-details.html',
  styleUrls: ['../delivery-shared.css', './delivery-details.css'],
})
export class DeliveryDetails {
  readonly delivery = input.required<DeliveryResponse>();
  readonly title = input<string>('Détails de la livraison');
  readonly showClientId = input<boolean>(true);
  readonly showTransporterId = input<boolean>(true);

  readonly formatDate = formatDeliveryDateTime;
}
