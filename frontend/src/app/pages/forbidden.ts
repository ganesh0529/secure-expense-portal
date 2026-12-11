import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-forbidden',
  imports: [RouterLink],
  template: `
    <section class="card">
      <h1>403: not for your role</h1>
      <p>
        The route guard hid this page because your token doesn't have the required role.
        Remember that this is only the UI: the API checks again with &#64;PreAuthorize.
      </p>
      <a routerLink="/">Back home</a>
    </section>
  `,
})
export class Forbidden {}
