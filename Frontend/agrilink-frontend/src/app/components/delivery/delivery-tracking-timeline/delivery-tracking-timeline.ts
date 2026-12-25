import { Component, computed, input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { TrackingEventResponse } from '../../../models/delivery.model';
import { DeliveryStatusBadge } from '../delivery-status-badge/delivery-status-badge';
import { DeliveryFeedback } from '../delivery-feedback/delivery-feedback';
import {
  formatDeliveryDateTime,
  sortTrackingEventsChronologically,
} from '../delivery-labels';

@Component({
  selector: 'app-delivery-tracking-timeline',
  standalone: true,
  imports: [CommonModule, DeliveryStatusBadge, DeliveryFeedback],
  templateUrl: './delivery-tracking-timeline.html',
  styleUrls: ['../delivery-shared.css', './delivery-tracking-timeline.css'],
})
export class DeliveryTrackingTimeline {
  readonly events = input<TrackingEventResponse[]>([]);
  readonly loading = input<boolean>(false);
  readonly title = input<string>('Historique de suivi');

  readonly sortedEvents = computed(() => sortTrackingEventsChronologically(this.events()));
  readonly formatDate = formatDeliveryDateTime;
}
