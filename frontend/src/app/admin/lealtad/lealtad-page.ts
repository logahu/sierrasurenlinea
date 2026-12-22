import { DatePipe } from '@angular/common';
import { Component, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { AdminApi } from '../admin.api';
import { mensajeDeError } from '../autorizacion';
import { NegocioTabs } from '../negocios/negocio-tabs';
import { LealtadPanelApi } from '../../lealtad/lealtad.api';
import {
  ConfiguracionLealtad, EdicionRecompensa, Recompensa, TarjetaPanel, casillas, textoMovimiento,
} from '../../lealtad/lealtad.model';
import { Dialogo } from '../../compartido/dialogo';

const PREMIO_VACIO: EdicionRecompensa = {
  nombre: '', descripcion: null, puntos: 100, existencias: null, fotoUrl: null, activa: true, orden: 0,
};

/** Ejemplos para el primer premio. */
export const SUGERENCIAS = ['Taza personalizada', 'Juego de plumas', 'Mochila personalizada', 'Llavero', 'Termo'];

/** Ejemplo de la regla con los valores actuales («Un servicio de $230 da 23 puntos y 1 sello…»). */
export function ejemploRegla(c: { sellosActivo: boolean; sellosMeta: number; puntosActivo: boolean; pesosPorPunto: number }, monto = 230): string {
  const partes: string[] = [];
  if (c.puntosActivo) partes.push(`${Math.floor(monto / Math.max(1, c.pesosPorPunto))} puntos`);
  if (c.sellosActivo) partes.push('1 sello');
  if (!partes.length) return '';
  let t = `Un servicio de $${monto} entregado le da ${partes.join(' y ')}.`;
  if (c.sellosActivo) t += ` Con ${c.sellosMeta} sellos, el siguiente servicio es gratis.`;
  return t;
}

/**
 * Programa de lealtad de un negocio: activarlo o apagarlo, las reglas (sellos para un servicio gratis y
 * puntos para premios), los premios, los canjes por entregar y la tarjeta de un cliente.
 */
@Component({
  selector: 'app-lealtad-page',
  imports: [NegocioTabs, DatePipe],
  template: `
    <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="lealtad" />

    <header class="lealtad-cabeza">
      <h2 class="subtitulo">Programa de lealtad</h2>
      <p class="ayuda">Cada servicio entregado suma sellos y puntos a la tarjeta del cliente. Valen solo en este negocio.</p>
    </header>

    @if (config.error(); as e) {
      <p class="error" role="alert">{{ mensaje(e) }}</p>
    } @else if (config.value(); as c) {
      <form class="ficha" (submit)="$event.preventDefault(); guardar()" novalidate>
        <label class="en-linea interruptor-grande">
          <input type="checkbox" role="switch" [checked]="activo()" (change)="activo.set($any($event.target).checked)" />
          <strong>{{ activo() ? 'Programa activo' : 'Programa apagado' }}</strong>
        </label>
        <p class="ayuda">Apagado no se ganan puntos ni sellos y no se canjean premios. Lo que los clientes ya juntaron se conserva.</p>

        <div class="lealtad-dos">
          <fieldset>
            <legend>Sellos: servicio gratis</legend>
            <label class="en-linea">
              <input type="checkbox" role="switch" [checked]="sellosActivo()" (change)="sellosActivo.set($any($event.target).checked)" />
              Dar un servicio gratis
            </label>
            @if (sellosActivo()) {
              <label>Cada cuántos servicios
                <input type="number" min="2" max="50" step="1" inputmode="numeric" [value]="sellosMeta()"
                       (input)="sellosMeta.set(+$any($event.target).value)" />
              </label>
              <label>Tope del servicio gratis (pesos) <small>(opcional)</small>
                <input type="number" min="0" step="1" inputmode="numeric" [value]="gratisTope() ?? ''"
                       (input)="gratisTope.set(numero($any($event.target).value))" />
                <small>Si el servicio cuesta más, el cliente paga la diferencia.</small>
              </label>
            }
          </fieldset>
          <fieldset>
            <legend>Puntos: premios</legend>
            <label class="en-linea">
              <input type="checkbox" role="switch" [checked]="puntosActivo()" (change)="puntosActivo.set($any($event.target).checked)" />
              Dar puntos para premios
            </label>
            @if (puntosActivo()) {
              <label>1 punto por cada (pesos)
                <input type="number" min="1" max="1000" step="1" inputmode="numeric" [value]="pesosPorPunto()"
                       (input)="pesosPorPunto.set(+$any($event.target).value)" />
              </label>
            }
          </fieldset>
        </div>
        @if (ejemplo(); as e) { <p class="ayuda lealtad-ejemplo">{{ e }}</p> }
        <label>Condiciones que ve el cliente <small>(opcional)</small>
          <textarea rows="2" maxlength="600" [value]="terminos()" (input)="terminos.set($any($event.target).value)"
                    placeholder="Ejemplo: los puntos no son canjeables por dinero. Premios sujetos a existencias."></textarea>
        </label>
        @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
        @if (guardado()) { <p class="exito" role="status">Guardado.</p> }
        <div class="acciones">
          <span class="ayuda">{{ c.clientes }} {{ c.clientes === 1 ? 'cliente tiene' : 'clientes tienen' }} tarjeta</span>
          <button type="submit" class="btn primario" [disabled]="ocupado()">{{ ocupado() ? 'Guardando…' : 'Guardar' }}</button>
        </div>
      </form>

      <section class="ficha" aria-labelledby="t-canjes">
        <h3 id="t-canjes">Premios por entregar @if (canjes.value()?.length) { <span class="globo">{{ canjes.value()!.length }}</span> }</h3>
        @if (canjes.value(); as lista) {
          @if (!lista.length) {
            <p class="ayuda">No hay premios pendientes. Cuando un cliente canjee sus puntos aparecerá aquí.</p>
          } @else {
            <ul class="lealtad-lista">
              @for (k of lista; track k.id) {
                <li>
                  <div><strong>{{ k.recompensa }}</strong> · {{ k.clienteNombre }} ({{ k.clienteTelefono }})
                    <small>{{ -k.puntos }} puntos · {{ k.creado | date: 'd MMM, HH:mm' }}</small></div>
                  <div class="acciones-fila">
                    <button type="button" class="btn primario" (click)="cerrar(k.id, 'ENTREGADO')" [disabled]="ocupado()">Entregado</button>
                    <button type="button" class="btn" (click)="cerrar(k.id, 'CANCELADO')" [disabled]="ocupado()">Cancelar</button>
                  </div>
                </li>
              }
            </ul>
          }
        }
      </section>

      <section class="ficha" aria-labelledby="t-tarjeta">
        <h3 id="t-tarjeta">Tarjeta de un cliente</h3>
        <form class="lealtad-buscar" (submit)="$event.preventDefault(); buscar()">
          <label>Teléfono del cliente
            <input type="tel" inputmode="tel" maxlength="15" [value]="telefono()" (input)="telefono.set($any($event.target).value)" placeholder="951 123 4567" />
          </label>
          <button type="submit" class="btn">Buscar</button>
        </form>
        @if (errorTarjeta(); as e) { <p class="error" role="alert">{{ e }}</p> }
        @if (tarjeta(); as t) {
          <div class="tarjeta-cliente">
            <p><strong>{{ t.nombre }}</strong> · {{ t.saldo.puntos }} puntos · {{ t.saldo.sellos % t.saldo.sellosMeta }}/{{ t.saldo.sellosMeta }} sellos</p>
            <div class="sellos" aria-label="Sellos">
              @for (s of casillas(t.saldo); track $index) { <span [class.lleno]="s"></span> }
            </div>
            @if (t.saldo.gratisDisponibles > 0) {
              <form class="lealtad-buscar" (submit)="$event.preventDefault(); darGratis()">
                <label>Folio del pedido gratis <small>(opcional)</small>
                  <input [value]="folio()" (input)="folio.set($any($event.target).value)" placeholder="ENC-00012" />
                </label>
                <button type="submit" class="btn primario" [disabled]="ocupado()">Aplicar servicio gratis ({{ t.saldo.gratisDisponibles }})</button>
              </form>
            } @else {
              <p class="ayuda">Le faltan {{ t.saldo.sellosParaElSiguiente }} servicios para el gratis.</p>
            }
            <details>
              <summary>Ajuste manual</summary>
              <form class="lealtad-ajuste" (submit)="$event.preventDefault(); ajustar()">
                <label>Puntos <input type="number" step="1" [value]="ajPuntos()" (input)="ajPuntos.set(+$any($event.target).value)" /></label>
                <label>Sellos <input type="number" step="1" [value]="ajSellos()" (input)="ajSellos.set(+$any($event.target).value)" /></label>
                <label class="ancho">Motivo <input maxlength="200" [value]="ajMotivo()" (input)="ajMotivo.set($any($event.target).value)" placeholder="Ejemplo: compensación por retraso" /></label>
                <button type="submit" class="btn" [disabled]="ocupado()">Aplicar ajuste</button>
              </form>
            </details>
            <ul class="lealtad-movs">
              @for (m of t.movimientos; track m.id) {
                <li [class.cancelado]="m.estado === 'CANCELADO'"><span>{{ texto(m) }}@if (m.folio) { · {{ m.folio }} }</span><small>{{ m.creado | date: 'd MMM yyyy' }}</small></li>
              }
            </ul>
          </div>
        }
      </section>

      <section class="ficha" aria-labelledby="t-premios">
        <h3 id="t-premios">Premios</h3>
        @if (!c.puntosActivo) { <p class="ayuda">Activa los puntos para que los clientes vean y canjeen los premios.</p> }
        <ul class="lealtad-lista">
          @for (r of recompensas.value() ?? []; track r.id) {
            <li [class.oculto]="!r.activa">
              <div><strong>{{ r.nombre }}</strong> · {{ r.puntos }} puntos
                <small>{{ r.existencias === null ? 'Sin límite' : r.existencias + ' disponibles' }}{{ r.activa ? '' : ' · oculto' }}</small></div>
              <button type="button" class="btn" (click)="editar(r)">Editar</button>
            </li>
          } @empty {
            <li class="ayuda">Aún no hay premios. Ideas: {{ sugerencias.join(', ') }}.</li>
          }
        </ul>
        <form class="lealtad-premio" (submit)="$event.preventDefault(); guardarPremio()" novalidate>
          <p class="lealtad-premio-titulo">{{ editando() ? 'Editar premio' : 'Nuevo premio' }}</p>
          <label class="ancho">Nombre
            <input maxlength="80" [value]="premio().nombre" (input)="campo('nombre', $any($event.target).value)" placeholder="Taza personalizada" />
          </label>
          <label>Puntos
            <input type="number" min="1" step="1" [value]="premio().puntos" (input)="campo('puntos', +$any($event.target).value)" />
          </label>
          <label>Existencias <small>(vacío = sin límite)</small>
            <input type="number" min="0" step="1" [value]="premio().existencias ?? ''" (input)="campo('existencias', numero($any($event.target).value))" />
          </label>
          <label class="ancho">Descripción <small>(opcional)</small>
            <input maxlength="300" [value]="premio().descripcion ?? ''" (input)="campo('descripcion', $any($event.target).value || null)" placeholder="Con el logo del negocio" />
          </label>
          <label class="en-linea"><input type="checkbox" [checked]="premio().activa" (change)="campo('activa', $any($event.target).checked)" /> Visible para los clientes</label>
          @if (errorPremio(); as e) { <p class="error ancho" role="alert">{{ e }}</p> }
          <div class="acciones ancho">
            @if (editando()) { <button type="button" class="btn" (click)="nuevoPremio()">Cancelar</button> }
            <button type="submit" class="btn primario" [disabled]="ocupado()">{{ editando() ? 'Guardar premio' : 'Agregar premio' }}</button>
          </div>
        </form>
      </section>
    } @else {
      <p class="ayuda" role="status">Cargando…</p>
    }
  `,
  styles: `
    .lealtad-cabeza .subtitulo { margin: 0 0 .25rem; }
    .ficha { margin-bottom: 1rem; }
    .ficha h3 { margin: 0 0 .6rem; font-size: 1.05rem; display: flex; align-items: center; gap: .5rem; }
    .interruptor-grande { font-size: 1.05rem; }
    .lealtad-dos { display: grid; grid-template-columns: repeat(auto-fit, minmax(15rem, 1fr)); gap: .9rem; align-items: start; }
    .lealtad-dos fieldset { display: grid; gap: .6rem; align-content: start; }
    .lealtad-ejemplo { padding: .6rem .8rem; border-radius: var(--panel-radio); background: color-mix(in srgb, var(--follaje) 10%, var(--superficie)); }
    .globo { font-size: .8rem; min-width: 1.5rem; padding: .1rem .45rem; border-radius: 999px; background: var(--cempasuchil); color: #000; text-align: center; }
    .lealtad-lista { list-style: none; margin: 0 0 .8rem; padding: 0; display: grid; gap: .5rem; }
    .lealtad-lista li { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: .5rem; padding: .6rem .8rem; border: 1px solid var(--linea); border-radius: var(--panel-radio); }
    .lealtad-lista li.oculto { opacity: .6; }
    .lealtad-lista small { display: block; color: var(--tinta-suave); }
    .acciones-fila { display: flex; gap: .4rem; }
    .lealtad-buscar { display: flex; flex-wrap: wrap; align-items: end; gap: .6rem; }
    .lealtad-buscar label { flex: 1 1 12rem; }
    .tarjeta-cliente { margin-top: .8rem; display: grid; gap: .6rem; }
    .tarjeta-cliente p { margin: 0; }
    .sellos { display: flex; flex-wrap: wrap; gap: .35rem; }
    .sellos span { width: 1.6rem; height: 1.6rem; border-radius: 50%; border: 2px dashed var(--linea); }
    .sellos span.lleno { border: 2px solid var(--follaje); background: var(--follaje); }
    .lealtad-ajuste, .lealtad-premio { display: grid; grid-template-columns: repeat(auto-fit, minmax(10rem, 1fr)); gap: .6rem; align-items: end; margin-top: .5rem; }
    .lealtad-ajuste .ancho, .lealtad-premio .ancho { grid-column: 1 / -1; }
    .lealtad-premio { border-top: 1px dashed var(--linea); padding-top: .8rem; }
    .lealtad-premio-titulo { grid-column: 1 / -1; margin: 0; font-weight: 700; }
    .lealtad-movs { list-style: none; margin: 0; padding: 0; font-size: .9rem; display: grid; gap: .25rem; }
    .lealtad-movs li { display: flex; justify-content: space-between; gap: 1rem; border-bottom: 1px dotted var(--linea); padding: .25rem 0; }
    .lealtad-movs li.cancelado span { text-decoration: line-through; color: var(--tinta-suave); }
    .lealtad-movs small { color: var(--tinta-suave); white-space: nowrap; }
    textarea { font: inherit; }
  `,
})
export class LealtadPage {
  readonly slug = input.required<string>();

  private readonly dialogo = inject(Dialogo);
  private readonly admin = inject(AdminApi);
  private readonly api = inject(LealtadPanelApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly casillas = casillas;
  protected readonly texto = textoMovimiento;
  protected readonly sugerencias = SUGERENCIAS;

  protected readonly negocio = rxResource({ params: () => this.slug(), stream: ({ params }) => this.admin.negocio(params) });
  protected readonly config = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.configuracion(params) });
  protected readonly canjes = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.canjes(params) });
  protected readonly recompensas = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.recompensas(params) });

  private readonly c = computed<ConfiguracionLealtad | undefined>(() => (this.config.hasValue() ? this.config.value() : undefined));
  protected readonly activo = linkedSignal(() => this.c()?.activo ?? false);
  protected readonly sellosActivo = linkedSignal(() => this.c()?.sellosActivo ?? true);
  protected readonly sellosMeta = linkedSignal(() => this.c()?.sellosMeta ?? 10);
  protected readonly gratisTope = linkedSignal<number | null>(() => this.c()?.gratisTope ?? null);
  protected readonly puntosActivo = linkedSignal(() => this.c()?.puntosActivo ?? true);
  protected readonly pesosPorPunto = linkedSignal(() => this.c()?.pesosPorPunto ?? 10);
  protected readonly terminos = linkedSignal(() => this.c()?.terminos ?? '');

  protected readonly ejemplo = computed(() =>
    ejemploRegla({ sellosActivo: this.sellosActivo(), sellosMeta: this.sellosMeta(), puntosActivo: this.puntosActivo(), pesosPorPunto: this.pesosPorPunto() }),
  );

  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly guardado = signal(false);

  protected readonly telefono = signal('');
  protected readonly folio = signal('');
  protected readonly tarjeta = signal<TarjetaPanel | null>(null);
  protected readonly errorTarjeta = signal<string | null>(null);
  protected readonly ajPuntos = signal(0);
  protected readonly ajSellos = signal(0);
  protected readonly ajMotivo = signal('');

  protected readonly premio = signal<EdicionRecompensa>({ ...PREMIO_VACIO });
  protected readonly editando = signal<number | null>(null);
  protected readonly errorPremio = signal<string | null>(null);

  protected numero(v: string): number | null {
    const n = Number(v);
    return v === '' || Number.isNaN(n) ? null : n;
  }

  protected guardar(): void {
    this.error.set(null);
    this.guardado.set(false);
    if (this.activo() && !this.sellosActivo() && !this.puntosActivo()) {
      this.error.set('Activa los sellos, los puntos o ambos.');
      return;
    }
    if (this.sellosMeta() < 2 || this.sellosMeta() > 50) {
      this.error.set('La meta de sellos va de 2 a 50 servicios.');
      return;
    }
    this.ocupado.set(true);
    this.api.guardar(this.slug(), {
      activo: this.activo(), sellosActivo: this.sellosActivo(), sellosMeta: this.sellosMeta(), gratisTope: this.gratisTope(),
      puntosActivo: this.puntosActivo(), pesosPorPunto: this.pesosPorPunto(), terminos: this.terminos().trim() || null,
    }).subscribe({
      next: (c) => {
        this.config.set(c);
        this.ocupado.set(false);
        this.guardado.set(true);
      },
      error: (e) => this.fallo(this.error, e),
    });
  }

  protected async cerrar(id: number, estado: 'ENTREGADO' | 'CANCELADO'): Promise<void> {
    if (estado === 'CANCELADO' && !(await this.dialogo.confirmar('Los puntos regresan a la tarjeta del cliente.',
      { titulo: '¿Cancelar el canje?', aceptar: 'Cancelar canje', cancelar: 'No, regresar', peligro: true }))) return;
    this.ocupado.set(true);
    this.api.cerrarCanje(this.slug(), id, estado).subscribe({
      next: () => {
        this.ocupado.set(false);
        this.canjes.reload();
        this.recompensas.reload();
        if (this.tarjeta()) this.buscar();
      },
      error: (e) => this.fallo(this.error, e),
    });
  }

  protected buscar(): void {
    this.errorTarjeta.set(null);
    this.api.tarjeta(this.slug(), this.telefono()).subscribe({
      next: (t) => this.tarjeta.set(t),
      error: (e) => {
        this.tarjeta.set(null);
        this.errorTarjeta.set(mensajeDeError(e));
      },
    });
  }

  protected darGratis(): void {
    const t = this.tarjeta();
    if (!t) return;
    this.ocupado.set(true);
    this.api.servicioGratis(this.slug(), t.telefono, this.folio().trim() || null).subscribe({
      next: (nueva) => {
        this.tarjeta.set(nueva);
        this.folio.set('');
        this.ocupado.set(false);
      },
      error: (e) => this.fallo(this.errorTarjeta, e),
    });
  }

  protected ajustar(): void {
    const t = this.tarjeta();
    if (!t) return;
    if (!this.ajMotivo().trim()) {
      this.errorTarjeta.set('Escribe el motivo del ajuste.');
      return;
    }
    this.ocupado.set(true);
    this.api.ajuste(this.slug(), t.telefono, this.ajPuntos(), this.ajSellos(), this.ajMotivo().trim()).subscribe({
      next: (nueva) => {
        this.tarjeta.set(nueva);
        this.ajPuntos.set(0);
        this.ajSellos.set(0);
        this.ajMotivo.set('');
        this.errorTarjeta.set(null);
        this.ocupado.set(false);
      },
      error: (e) => this.fallo(this.errorTarjeta, e),
    });
  }

  protected campo<K extends keyof EdicionRecompensa>(k: K, v: EdicionRecompensa[K]): void {
    this.premio.update((p) => ({ ...p, [k]: v }));
  }

  protected editar(r: Recompensa): void {
    const { id, ...resto } = r;
    this.editando.set(id);
    this.premio.set(resto);
    this.errorPremio.set(null);
  }

  protected nuevoPremio(): void {
    this.editando.set(null);
    this.premio.set({ ...PREMIO_VACIO });
    this.errorPremio.set(null);
  }

  protected guardarPremio(): void {
    const p = this.premio();
    if (!p.nombre.trim()) {
      this.errorPremio.set('Escribe el nombre del premio.');
      return;
    }
    if (!(p.puntos >= 1)) {
      this.errorPremio.set('El premio debe costar al menos 1 punto.');
      return;
    }
    this.ocupado.set(true);
    const id = this.editando();
    const op = id ? this.api.guardarRecompensa(this.slug(), id, p) : this.api.crearRecompensa(this.slug(), p);
    op.subscribe({
      next: () => {
        this.ocupado.set(false);
        this.nuevoPremio();
        this.recompensas.reload();
      },
      error: (e) => this.fallo(this.errorPremio, e),
    });
  }

  private fallo(destino: { set(v: string | null): void }, e: unknown): void {
    destino.set(mensajeDeError(e));
    this.ocupado.set(false);
  }
}
