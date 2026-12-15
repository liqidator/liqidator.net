import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';

@Component({
  imports: [RouterOutlet],
  selector: 'app-root',
  template: `
    <header>
      <!-- A plain form POST: the browser follows the redirect to the identity provider's end-session page. -->
      <form method="post" action="/logout">
        <input type="hidden" name="_csrf" [value]="csrf()" />
        <button type="submit">Log out</button>
      </form>
    </header>
    <main><router-outlet /></main>
  `,
  styles: `
    :host { display: block; font-family: system-ui, sans-serif; max-width: 32rem; margin: 2rem auto; }
    header { text-align: right; }
    form { display: grid; gap: 0.75rem; }
    label { display: grid; gap: 0.25rem; }
    .notice { background: #eef6ff; padding: 0.5rem; }
    .error { background: #fdecea; padding: 0.5rem; }
  `,
})
export class App {
  csrf(): string {
    return document.cookie.split('; ').find((c) => c.startsWith('XSRF-TOKEN='))?.split('=')[1] ?? '';
  }
}
