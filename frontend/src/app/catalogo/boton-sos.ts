import { Component, computed, inject, input, output } from '@angular/core';
import { Dialogo } from '../compartido/dialogo';
import type { AlertaSos } from './viaje';

/** El texto del aviso de que la alerta ya se mandó: «Alerta enviada a la base a las 22:41». */
export function textoSosEnviado(a: Pick<AlertaSos, 'creada'>): string {
  const hora = new Date(a.creada).toLocaleTimeString('es-MX', { hour: '2-digit', minute: '2-digit', hourCycle: 'h23', timeZone: 'America/Mexico_City' });
  return `Alerta enviada a la base del sitio a las ${hora}.`;
}

/**
 * Botón SOS de un viaje en curso, para el pasajero o el chofer. Pide confirmar antes de mandar la alerta,
 * y mientras está activa recuerda llamar al 911 y deja decir «ya estoy bien». La otra parte del viaje no
 * la ve.
 */
@Component({
  selector: 'app-boton-sos',
  template: `
    @if (alerta(); as a) {
      <div class="sos activa" role="alert">
        <p><b>{{ enviado() }}</b> Ya saben dónde va el taxi. Si estás en peligro, llama al 911.</p>
        <div class="fila">
          <a class="btn-911" href="tel:911">Llamar al 911</a>
          <button type="button" class="btn-bien" (click)="cancelar.emit()" [disabled]="ocupado()">Ya estoy bien</button>
        </div>
      </div>
    } @else {
      <button type="button" class="btn-sos" (click)="confirmar()" [disabled]="ocupado()"
              aria-label="SOS: avisar a la base del sitio que necesito ayuda">SOS · Pedir ayuda</button>
    }
  `,
  styles: `
    :host { display: block; }
    .btn-sos { width: 100%; border: 0; border-radius: .9rem; padding: .8rem 1rem; font-weight: 800; font-size: 1.05rem;
      letter-spacing: .02em; background: #c92a2a; color: #fff; cursor: pointer; }
    .btn-sos:disabled { opacity: .6; }
    .sos.activa { border: 2px solid #c92a2a; background: #fff5f5; color: #8a1c1c; border-radius: .9rem; padding: .8rem 1rem; }
    .sos.activa p { margin: 0 0 .6rem; }
    .fila { display: flex; gap: .6rem; flex-wrap: wrap; }
    .btn-911 { flex: 1; text-align: center; background: #c92a2a; color: #fff; border-radius: .7rem; padding: .6rem .9rem;
      font-weight: 700; text-decoration: none; }
    .btn-bien { flex: 1; border: 1px solid #c92a2a; background: #fff; color: #c92a2a; border-radius: .7rem; padding: .6rem .9rem;
      font-weight: 600; cursor: pointer; }
  `,
})
export class BotonSos {
  /** La alerta activa de quien ve el botón, o null. */
  readonly alerta = input<AlertaSos | null | undefined>(null);
  /** Quién lo toca: en el texto se le dice que la otra parte del viaje no la ve. */
  readonly quien = input<'PASAJERO' | 'CHOFER'>('PASAJERO');
  readonly ocupado = input(false);
  readonly activar = output<void>();
  readonly cancelar = output<void>();

  private readonly dialogo = inject(Dialogo);
  protected readonly enviado = computed(() => {
    const a = this.alerta();
    return a ? textoSosEnviado(a) : '';
  });

  protected async confirmar(): Promise<void> {
    const otro = this.quien() === 'PASAJERO' ? 'El chofer no lo verá.' : 'El pasajero no lo verá.';
    const ok = await this.dialogo.confirmar(
      `Se avisará de inmediato a la base y al presidente del sitio, con la ubicación del taxi. ${otro} `
        + 'Si estás en peligro, llama también al 911.',
      { titulo: '¿Enviar alerta SOS?', aceptar: 'Enviar alerta', cancelar: 'No, regresar', peligro: true });
    if (ok) this.activar.emit();
  }
}
