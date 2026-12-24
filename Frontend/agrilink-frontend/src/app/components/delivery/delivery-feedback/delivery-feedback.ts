import { Component, computed, input, output } from '@angular/core';
import { CommonModule } from '@angular/common';

export type DeliveryFeedbackVariant = 'loading' | 'error' | 'success' | 'info' | 'empty';

@Component({
  selector: 'app-delivery-feedback',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './delivery-feedback.html',
  styleUrl: './delivery-feedback.css',
})
export class DeliveryFeedback {
  readonly variant = input<DeliveryFeedbackVariant>('info');
  readonly title = input<string>('');
  readonly message = input<string>('');
  readonly dismissible = input<boolean>(false);

  readonly dismissed = output<void>();

  readonly isAlert = computed(() => this.variant() === 'error');
  readonly iconClass = computed(() => {
    switch (this.variant()) {
      case 'loading':
        return 'fa-spinner fa-spin';
      case 'error':
        return 'fa-exclamation-circle';
      case 'success':
        return 'fa-check-circle';
      case 'empty':
        return 'fa-inbox';
      case 'info':
      default:
        return 'fa-info-circle';
    }
  });

  onDismiss(): void {
    this.dismissed.emit();
  }
}
