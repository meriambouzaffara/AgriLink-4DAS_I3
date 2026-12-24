import { Component, effect, inject, input, output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { UUID_PATTERN } from '../delivery-labels';

let nextSearchFieldId = 0;

@Component({
  selector: 'app-delivery-search-form',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './delivery-search-form.html',
  styleUrls: ['../delivery-shared.css', './delivery-search-form.css'],
})
export class DeliverySearchForm {
  private readonly fb = inject(FormBuilder);

  readonly inputId = `delivery-search-uuid-${++nextSearchFieldId}`;
  readonly errorId = `${this.inputId}-error`;
  readonly hintId = `${this.inputId}-hint`;

  readonly label = input<string>('Identifiant UUID');
  readonly placeholder = input<string>('Ex: 76b1d0e3-ad40-46e3-b3b9-c78d40a4e155');
  readonly buttonLabel = input<string>('Rechercher');
  readonly hint = input<string>('');
  readonly loading = input<boolean>(false);
  readonly initialValue = input<string>('');

  readonly searchSubmitted = output<string>();
  readonly searchCleared = output<void>();

  readonly form = this.fb.nonNullable.group({
    uuid: ['', [Validators.required, Validators.pattern(UUID_PATTERN)]],
  });

  constructor() {
    effect(() => {
      const value = this.initialValue().trim();
      if (value && value !== this.form.controls.uuid.value) {
        this.form.controls.uuid.setValue(value);
      }
    });
  }

  get showRequiredError(): boolean {
    const ctrl = this.form.controls.uuid;
    return ctrl.touched && ctrl.hasError('required');
  }

  get showPatternError(): boolean {
    const ctrl = this.form.controls.uuid;
    return ctrl.touched && !ctrl.hasError('required') && ctrl.hasError('pattern');
  }

  get hasValidationError(): boolean {
    return this.showRequiredError || this.showPatternError;
  }

  onSubmit(): void {
    const trimmed = this.form.controls.uuid.value.trim();
    this.form.controls.uuid.setValue(trimmed);
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.searchSubmitted.emit(trimmed);
  }

  onReset(): void {
    this.form.reset({ uuid: '' });
    this.searchCleared.emit();
  }
}
