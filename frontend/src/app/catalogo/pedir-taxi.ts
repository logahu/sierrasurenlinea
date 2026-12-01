import { CurrencyPipe } from '@angular/common';
import { Component, computed, inject, input, signal } from '@angular/core';
import { ColoniasService, clave } from '../colonias/colonias';
import { Negocio, Producto } from './catalogo.model';
import { enlaceTelefono, enlaceWhatsapp } from './contacto';
import { mensajeTaxi } from './taxi';

/**
 * Página de un sitio de taxis (giro Transporte), fase 1: el pasajero escribe dónde lo recogen y a
 * dónde va y manda el pedido por WhatsApp a la base, o llama. Ve las tarifas por zona y el precio
 * aproximado según la colonia de destino. La app con mapa en vivo llega en las siguientes fases.
 */
@Component({
  selector: 'app-pedir-taxi',
  imports: [CurrencyPipe],
  template: `
    <section class="taxi" [style.--sitio]="negocio().colorPrimario" aria-labelledby="t-pedir">
      <h2 id="t-pedir">Pide tu taxi</h2>
      <form (submit)="$event.preventDefault(); pedir()" novalidate>
        <label>Recógeme en
          <input list="taxi-colonias" maxlength="100" [value]="origen()" (input)="origen.set($any($event.target).value)"
                 placeholder="Tu colonia o dirección" autocomplete="off" />
        </label>
        <label>Referencia <small>(opcional)</small>
          <input maxlength="120" [value]="referencia()" (input)="referencia.set($any($event.target).value)"
                 placeholder="Casa de portón verde, frente a la tienda…" />
        </label>
        <label>Voy a
          <input list="taxi-colonias" maxlength="100" [value]="destino()" (input)="destino.set($any($event.target).value)"
                 placeholder="Colonia o lugar de destino" autocomplete="off" />
        </label>
        <datalist id="taxi-colonias">
          @for (c of colonias(); track c.id) { <option [value]="c.nombre"></option> }
        </datalist>
        <fieldset class="cuando">
          <legend>¿Cuándo?</legend>
          <label class="op"><input type="radio" name="cuando" [checked]="!programar()" (change)="programar.set(false)" /> Ahora</label>
          <label class="op"><input type="radio" name="cuando" [checked]="programar()" (change)="programar.set(true)" /> A una hora</label>
          @if (programar()) {
            <input class="hora" maxlength="40" [value]="hora()" (input)="hora.set($any($event.target).value)" placeholder="Mañana a las 6:30" aria-label="Día y hora" />
          }
        </fieldset>
        @if (tarifaDestino(); as t) {
          <p class="precio">Precio aproximado: <strong>{{ t.precio | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }}</strong> · zona {{ t.nombre }}</p>
        }
        @if (falta(); as f) { <p class="falta" role="alert">{{ f }}</p> }
        <div class="acciones">
          <button type="submit" class="btn-wa">Pedir por WhatsApp</button>
          @if (negocio().telefono; as tel) { <a class="btn-tel" [href]="telefono(tel)">Llamar a la base</a> }
        </div>
        <p class="nota">La base te confirma la unidad y el tiempo de llegada. Muy pronto podrás pedir desde la app y ver tu taxi en el mapa.</p>
      </form>

      @if (zonas().length) {
        <div class="tarifas">
          <h3>Tarifas por zona</h3>
          <ul>
            @for (t of zonas(); track t.id) {
              <li><span><strong>{{ t.nombre }}</strong>@if (t.descripcion) { <small>{{ t.descripcion }}</small> }</span>
                <b>{{ t.precio | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }}</b></li>
            }
          </ul>
          @if (extras().length) {
            <p class="nota">Extras: @for (e of extras(); track e.id) { {{ e.nombre }} {{ e.precio | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }}@if (!$last) {, } }</p>
          }
        </div>
      }
    </section>
  `,
  styles: `
    .taxi { --sitio: #e8590c; max-width: 60rem; margin: 1rem auto; padding: 0 1rem; display: grid; gap: 1rem; grid-template-columns: repeat(auto-fit, minmax(18rem, 1fr)); align-items: start; }
    h2 { grid-column: 1 / -1; margin: 0; font-size: 1.4rem; }
    form, .tarifas { background: var(--superficie, #fff); border: 1px solid var(--linea, #e5ddd2); border-top: 5px solid var(--sitio); border-radius: 1rem; padding: 1rem; display: grid; gap: .75rem; }
    label { display: grid; gap: .25rem; font-weight: 600; }
    label small { font-weight: 400; color: var(--tinta-suave, #6b6259); }
    input:not([type=radio]) { font: inherit; padding: .6rem .75rem; border: 1px solid var(--linea, #d8cfc4); border-radius: .6rem; }
    .cuando { border: 0; padding: 0; margin: 0; display: flex; flex-wrap: wrap; gap: .5rem 1rem; align-items: center; }
    .cuando legend { font-weight: 600; margin-bottom: .25rem; }
    .op { display: inline-flex; flex-direction: row; align-items: center; gap: .35rem; font-weight: 500; }
    .hora { flex: 1 1 12rem; }
    .precio { margin: 0; padding: .55rem .75rem; border-radius: .6rem; background: color-mix(in srgb, var(--sitio) 12%, #fff); }
    .falta { margin: 0; color: #c92a2a; }
    .acciones { display: flex; flex-wrap: wrap; gap: .5rem; }
    .btn-wa, .btn-tel { flex: 1 1 10rem; text-align: center; font: inherit; font-weight: 700; padding: .75rem 1rem; border-radius: 999px; cursor: pointer; text-decoration: none; }
    .btn-wa { border: 0; background: #25d366; color: #fff; }
    .btn-tel { border: 2px solid var(--sitio); color: var(--sitio); background: transparent; }
    .nota { margin: 0; font-size: .85rem; color: var(--tinta-suave, #6b6259); }
    .tarifas h3 { margin: 0; font-size: 1.05rem; }
    .tarifas ul { list-style: none; margin: 0; padding: 0; display: grid; gap: .5rem; }
    .tarifas li { display: flex; justify-content: space-between; gap: 1rem; padding: .5rem 0; border-bottom: 1px dashed var(--linea, #e5ddd2); }
    .tarifas li small { display: block; color: var(--tinta-suave, #6b6259); font-size: .82rem; }
  `,
})
export class PedirTaxi {
  readonly negocio = input.required<Negocio>();
  readonly tarifas = input<Producto[]>([]);

  private readonly coloniasSrv = inject(ColoniasService);
  protected readonly colonias = computed(() => this.coloniasSrv.lista.value() ?? []);
  protected readonly telefono = enlaceTelefono;

  protected readonly origen = signal('');
  protected readonly referencia = signal('');
  protected readonly destino = signal('');
  protected readonly programar = signal(false);
  protected readonly hora = signal('');
  protected readonly falta = signal<string | null>(null);

  protected readonly zonas = computed(() => this.tarifas().filter((t) => t.unidadPrecio !== 'extra').sort((a, b) => a.precio - b.precio));
  protected readonly extras = computed(() => this.tarifas().filter((t) => t.unidadPrecio === 'extra'));
  /** Tarifa de la zona de la colonia de destino, si está en el catálogo y tiene zona asignada. */
  protected readonly tarifaDestino = computed(() => {
    const d = clave(this.destino());
    const c = d ? this.colonias().find((x) => clave(x.nombre) === d) : undefined;
    const z = clave(c?.zona);
    return z ? this.zonas().find((t) => clave(t.nombre) === z) : undefined;
  });

  protected pedir(): void {
    if (!this.origen().trim()) return this.falta.set('Escribe dónde te recogemos.');
    if (!this.destino().trim()) return this.falta.set('Escribe a dónde vas.');
    if (this.programar() && !this.hora().trim()) return this.falta.set('Escribe el día y la hora.');
    this.falta.set(null);
    const n = this.negocio();
    const msg = mensajeTaxi(n.nombre, this.origen(), this.destino(), this.referencia(), this.programar() ? this.hora() : 'Ahora');
    window.open(enlaceWhatsapp(n.whatsapp, msg), '_blank', 'noopener');
  }
}
