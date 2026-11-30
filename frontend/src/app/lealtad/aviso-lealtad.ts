import { Component, computed, inject, input } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { catchError, of } from 'rxjs';
import { LealtadClienteApi } from './lealtad.api';
import { ProgramaLealtad } from './lealtad.model';

/** Qué ofrece el programa, en una línea («Cada 10 servicios, uno gratis · 1 punto por cada $10»). */
export function resumenPrograma(p: Pick<ProgramaLealtad, 'sellosActivo' | 'sellosMeta' | 'puntosActivo' | 'pesosPorPunto' | 'premios'>): string {
  const partes: string[] = [];
  if (p.sellosActivo) partes.push(`Cada ${p.sellosMeta} servicios, el siguiente es gratis`);
  if (p.puntosActivo) {
    const premios = p.premios.slice(0, 3).map((x) => x.nombre.toLowerCase());
    partes.push(`1 punto por cada $${p.pesosPorPunto}` + (premios.length ? ` para premios como ${premios.join(', ')}` : ''));
  }
  return partes.join(' · ');
}

/** Franja en la página del negocio cuando tiene el programa de lealtad activo. Si falla, no se muestra. */
@Component({
  selector: 'app-aviso-lealtad',
  imports: [RouterLink],
  template: `
    @if (texto(); as t) {
      <p class="aviso-lealtad" role="note">🎁 <strong>Programa de lealtad:</strong> {{ t }}.
        <a [routerLink]="['/cuenta/lealtad', slug()]">Ver mi tarjeta</a></p>
    }
  `,
  styles: `
    .aviso-lealtad { margin: .75rem auto; max-width: 60rem; padding: .7rem 1rem; border-radius: 1rem; background: color-mix(in srgb, var(--follaje) 12%, var(--superficie)); border: 1px solid color-mix(in srgb, var(--follaje) 35%, var(--linea)); line-height: 1.45; }
    .aviso-lealtad a { font-weight: 600; white-space: nowrap; }
  `,
})
export class AvisoLealtad {
  readonly slug = input.required<string>();
  private readonly api = inject(LealtadClienteApi);
  private readonly programa = rxResource({
    params: () => this.slug(),
    stream: ({ params }) => this.api.programa(params).pipe(catchError(() => of(null))),
  });
  protected readonly texto = computed(() => {
    const p = this.programa.hasValue() ? this.programa.value() : null;
    return p?.activo ? resumenPrograma(p) : null;
  });
}
