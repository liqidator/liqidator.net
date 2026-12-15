import { Injectable } from '@angular/core';

export interface Prefill {
  email: string;
  firstName: string;
  lastName: string;
}

/** Hands the values of a deleted user back to the create form, once. */
@Injectable({ providedIn: 'root' })
export class FormMemory {
  private prefill: Prefill | null = null;
  private notice = '';

  remember(prefill: Prefill, notice: string): void {
    this.prefill = prefill;
    this.notice = notice;
  }

  take(): { prefill: Prefill | null; notice: string } {
    const taken = { prefill: this.prefill, notice: this.notice };
    this.prefill = null;
    this.notice = '';
    return taken;
  }
}
