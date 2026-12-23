import { DatePipe } from '@angular/common';
import { Component, inject, input, linkedSignal, output } from '@angular/core';
import { EscuelaClienteApi } from './escuela.api';
import { AvisoEscolar } from './escuela.model';

/** Un aviso que se abre para leerlo; al abrirlo por primera vez queda el acuse para la escuela. */
@Component({
  selector: 'app-aviso-escolar-fila',
  imports: [DatePipe],
  styles: `
    :host { display: block; }
    details { border: 1px solid var(--linea); border-radius: .95rem; padding: .75rem .95rem; background: var(--fondo); }
    details.nuevo { border-color: var(--follaje); }
    summary { cursor: pointer; display: grid; gap: .1rem; }
    .nuevo summary strong::after { content: ' nuevo'; color: light-dark(#c0392b, #ff8a7c); font-size: .85rem; }
    small { color: var(--tinta-suave); }
    p { white-space: pre-line; margin: .6rem 0 0; line-height: 1.5; }
  `,
  template: `
    <details [class.nuevo]="!leida()" (toggle)="abierto($any($event.target).open)">
      <summary>
        <strong>{{ aviso().titulo }}</strong>
        <small>{{ aviso().escuela }} · {{ aviso().destino }} · {{ aviso().publicada | date: 'd MMM y' }}</small>
        @if (aviso().alumnos.length > 1 || aviso().destino !== aviso().alumnos[0]) { <small>Para: {{ aviso().alumnos.join(', ') }}</small> }
      </summary>
      <p>{{ aviso().cuerpo }}</p>
    </details>
  `,
})
export class AvisoEscolarFila {
  readonly aviso = input.required<AvisoEscolar>();
  /** Se acaba de marcar como leído (para actualizar los contadores). */
  readonly leido = output<void>();
  private readonly api = inject(EscuelaClienteApi);
  protected readonly leida = linkedSignal(() => this.aviso().leida !== null);

  protected abierto(abierto: boolean): void {
    if (!abierto || this.leida()) return;
    this.leida.set(true);
    this.api.leido(this.aviso().id).subscribe({ next: () => this.leido.emit(), error: () => this.leida.set(false) });
  }
}
