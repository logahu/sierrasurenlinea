import { DatePipe } from '@angular/common';
import { Component, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { AdminApi } from '../admin.api';
import { mensajeDeError } from '../autorizacion';
import { NegocioTabs } from '../negocios/negocio-tabs';
import { EscolarApi } from './escolar.api';
import { enlaceWhatsApp } from './cobranza-page';
import { ESTILOS_ESCOLAR } from './escolar.estilos';
import { InvitacionPortal, textoPortal } from './portal.model';
import {
  AlumnoDetalle, Cargo, EstadoDeCuenta, FORMAS_PAGO, FormaPago, PARENTESCOS, Parentesco, PagoEscolar, hoyEnMexico, nombreForma, pesos, saldoDe, telefonoLegible,
} from './escolar.model';
import { Dialogo } from '../../compartido/dialogo';

/**
 * Expediente de un alumno: sus datos, tutores e inscripción, y su cuenta: beca, cargos, pagos en caja
 * (con folio de recibo) y cancelaciones.
 */
@Component({
  selector: 'app-alumno-page',
  imports: [NegocioTabs, RouterLink, DatePipe],
  template: `
    @if (!personal()) { <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="escolar-alumnos" /> }
    <p class="migas"><a [routerLink]="personal() ? ['/admin/escuela', slug(), 'caja'] : ['/admin/negocios', slug(), 'escolar', 'alumnos']">{{ personal() ? 'Caja' : 'Alumnos' }}</a> / {{ a()?.nombre ?? '…' }}</p>
    @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }

    @if (detalle.error(); as e) {
      <p class="error" role="alert">{{ mensaje(e) }}</p>
    } @else if (a(); as al) {
      <header class="escolar-cabeza">
        <h2 class="subtitulo">{{ al.nombre }} {{ al.apellidoPaterno }} {{ al.apellidoMaterno ?? '' }}
          @if (al.estado !== 'ACTIVO') { <span class="chip-escolar alerta">{{ al.estado === 'BAJA' ? 'Dado de baja' : 'Egresado' }}</span> }
        </h2>
@if (personal()) { <p class="ayuda">{{ grupoActual() ?? 'Sin grupo en el ciclo actual' }} · CURP {{ al.curp }}</p> }
        @if (personal() && tutorQuePaga(); as t) { <p class="ayuda">Paga: {{ t.nombre }} · {{ telefono(t.telefono) }}</p> }
      </header>

      @if (!personal()) {
      <div class="dos">
      <section class="ficha" aria-labelledby="t-datos">
        <h3 id="t-datos">Datos</h3>
        <p class="datos">CURP <strong>{{ al.curp }}</strong> <span class="chip-escolar bien">Válida</span><br>
          Nació el <strong>{{ al.fechaNacimiento | date: "d 'de' MMMM 'de' y" }}</strong><br>
          Grupo: <strong>{{ grupoActual() ?? 'sin grupo en el ciclo actual' }}</strong>
          @if (beca(); as b) { <br>Beca: <strong>{{ b.porcentaje }} %</strong> en colegiaturas }</p>
        @if (grupoActual()) { <p><a class="btn" [routerLink]="['boleta']">Ver boleta</a></p> }
        <details [open]="!grupoActual() && al.estado === 'ACTIVO'">
          <summary>{{ grupoActual() ? 'Cambiar de grupo' : 'Inscribir en un grupo' }}</summary>
        @if (al.estado === 'ACTIVO') {
          <form class="formulario" (submit)="$event.preventDefault(); inscribir()">
            <label>Grupo del ciclo actual
              <select [value]="grupoElegido() ?? ''" (change)="grupoElegido.set(+$any($event.target).value || null)">
                <option value="">Elige…</option>
                @for (g of grupos.value() ?? []; track g.id) {
                  @if (g.activo) { <option [value]="g.id">{{ g.etiqueta }} ({{ g.inscritos }}{{ g.cupo ? '/' + g.cupo : '' }})</option> }
                }
              </select>
            </label>
            <div class="acciones"><button type="submit" class="btn primario" [disabled]="ocupado() || !grupoElegido()">{{ grupoActual() ? 'Cambiar de grupo' : 'Inscribir' }}</button></div>
          </form>
        }
        @if (al.inscripciones.length) {
          <ul class="lista">
            @for (i of al.inscripciones; track i.id) {
              <li [class.apagado]="i.estado === 'BAJA'"><span>{{ i.ciclo }} · {{ i.grupo }}@if (i.estado === 'BAJA') { · baja }</span></li>
            }
          </ul>
        }
        </details>
        <details>
          <summary>Editar datos o dar de baja</summary>
        <form class="formulario" (submit)="$event.preventDefault(); guardarDatos(al)" novalidate>
          <label>Nombre(s) <input #n maxlength="60" [value]="al.nombre" /></label>
          <label>Apellido paterno <input #ap maxlength="40" [value]="al.apellidoPaterno" /></label>
          <label>Apellido materno <input #am maxlength="40" [value]="al.apellidoMaterno ?? ''" /></label>
          <label>CURP <input #cu maxlength="18" [value]="al.curp" (input)="cu.value = cu.value.toUpperCase()" /></label>
          <div class="acciones">
            @if (al.estado === 'ACTIVO') {
              <button type="button" class="btn peligro" [disabled]="ocupado()" (click)="baja(al)">Dar de baja</button>
            } @else {
              <button type="button" class="btn" [disabled]="ocupado()" (click)="reactivar()">Reactivar</button>
            }
            <button type="submit" class="btn primario" [disabled]="ocupado()" (click)="datos = { nombre: n.value, apellidoPaterno: ap.value, apellidoMaterno: am.value, curp: cu.value }">Guardar datos</button>
          </div>
        </form>
        </details>
      </section>

      <section class="ficha" aria-labelledby="t-tutores">
        <h3 id="t-tutores">Tutores</h3>
        <ul class="lista">
          @for (t of al.tutores; track t.id) {
            <li>
              <div><strong>{{ t.nombre }}</strong> · {{ parentesco(t.parentesco) }} @if (t.paga) { <span class="chip-escolar bien">Paga</span> }
                @if (portal(t.portal); as p) { <span class="chip-escolar" [class.bien]="t.portal === 'LIGADO'" [class.oro]="t.portal === 'INVITADO'">{{ p }}</span> } @else { <span class="chip-escolar">Sin invitar</span> }
                <small>{{ telefono(t.telefono) }}@if (t.correo) { · {{ t.correo }} }</small></div>
              <span class="botones-tutor">
                <button type="button" class="btn" [class.primario]="!t.portal" [disabled]="ocupado()" (click)="invitar(t.id)">
                  {{ t.portal === 'INVITADO' ? 'Nuevo código' : t.portal === 'LIGADO' ? 'Reenviar invitación' : 'Invitar al portal' }}</button>
                @if (t.portal) {
                  <button type="button" class="btn" [disabled]="ocupado()" (click)="quitarAcceso(t.id, t.nombre)">Quitar acceso</button>
                }
                <button type="button" class="btn" [disabled]="ocupado()" (click)="quitarTutor(t.id, t.nombre)">Quitar</button>
              </span>
              @if (invitacion(); as inv) {
                @if (inv.tutorId === t.id) {
                  <div class="invitacion" role="status">
                    <p>Código para <strong>{{ inv.tutor }}</strong>: <strong class="codigo">{{ inv.codigo }}</strong>
                      <small>Vence el {{ inv.vence | date: "d 'de' MMMM" }}. Solo se muestra ahora; si se pierde, genera otro.</small></p>
                    <p class="ayuda">El tutor crea su cuenta en el sitio con el teléfono {{ telefono(inv.telefono) }} y escribe el código
                      en «Mi cuenta → Mi escuela». Con eso ve calificaciones, asistencia, pagos y circulares de sus hijos en esta escuela.</p>
                    @if (whatsapp(inv); as url) { <a class="btn wa" [href]="url" target="_blank" rel="noopener">Mandar por WhatsApp</a> }
                  </div>
                }
              }
            </li>
          } @empty {
            <li class="ayuda">Sin tutores. El primero que agregues será el que paga.</li>
          }
        </ul>
        <details [open]="!al.tutores.length">
          <summary>Agregar tutor</summary>
        <form class="formulario" (submit)="$event.preventDefault(); agregarTutor()" novalidate>
          <label>Nombre <input maxlength="80" [value]="tNombre()" (input)="tNombre.set($any($event.target).value)" /></label>
          <label>Teléfono (WhatsApp) <input type="tel" inputmode="tel" maxlength="15" [value]="tTelefono()" (input)="tTelefono.set($any($event.target).value)" placeholder="951 123 4567" /></label>
          <label>Correo <small>(opcional)</small> <input type="email" maxlength="120" [value]="tCorreo()" (input)="tCorreo.set($any($event.target).value)" /></label>
          <label>Parentesco
            <select [value]="tParentesco()" (change)="tParentesco.set($any($event.target).value)">
              @for (p of parentescos; track p.clave) { <option [value]="p.clave">{{ p.nombre }}</option> }
            </select>
          </label>
          <label class="en-linea ancho"><input type="checkbox" [checked]="tPaga()" (change)="tPaga.set($any($event.target).checked)" /> Es quien paga (recibe los cobros y, más adelante, las facturas)</label>
          <div class="acciones"><button type="submit" class="btn" [disabled]="ocupado()">Agregar tutor</button></div>
        </form>
        </details>
      </section>
      </div>
      }

      <section class="ficha" aria-labelledby="t-cuenta">
        <h3 id="t-cuenta">Estado de cuenta</h3>
        @if (cuenta.value(); as c) {
          <div class="cifras">
            <div><strong>{{ pesos(c.saldo) }}</strong><small>Debe en total</small></div>
            <div><strong [class.rojo]="c.saldoVencido > 0">{{ pesos(c.saldoVencido) }}</strong><small>Vencido</small></div>
            <div><strong>{{ c.beca ? c.beca.porcentaje + ' %' : 'Sin beca' }}</strong><small>Beca {{ c.beca?.ciclo ?? '' }}</small></div>
          </div>
          <div class="desplazable">
            <table class="tabla-escolar apila">
              <thead><tr><th>Concepto</th><th>Vence</th><th>Estado</th><th class="num">Importe</th><th class="num">Pagado</th><th class="num">Saldo</th>@if (!personal()) { <th></th> }</tr></thead>
              <tbody>
                @for (g of c.cargos; track g.id) {
                  <tr [class.cerrado]="g.estado !== 'PENDIENTE'">
                    <td><label class="en-linea cargo">@if (g.estado === 'PENDIENTE') {
                      <input type="checkbox" [attr.aria-label]="'Pagar ' + g.descripcion" [checked]="elegidos().has(g.id)" (change)="elegir(g.id)" />
                    }<span>{{ g.descripcion }}
                      @if (g.descuento > 0) { <small>Beca −{{ pesos(g.descuento) }}</small> }
                      @if (g.recargo > 0) { <small class="rojo">+ recargo {{ pesos(g.recargo) }}</small> }</span></label></td>
                    <td class="fecha" data-l="Vence">{{ g.vence | date: 'd MMM y' }}</td>
                    <td data-l="Estado"><span class="chip-escolar" [class.bien]="g.estado === 'PAGADO'" [class.alerta]="g.vencido">{{
                      g.estado === 'PAGADO' ? 'Pagado' : g.estado === 'CANCELADO' ? 'Cancelado' : g.vencido ? 'Vencido' : 'Pendiente' }}</span></td>
                    <td class="num sobra" data-l="Importe">{{ pesos(g.monto) }}</td>
                    <td class="num" [class.sobra]="!g.pagado || g.estado !== 'PENDIENTE'" data-l="Pagado">{{ pesos(g.pagado) }}</td>
                    <td class="num" data-l="Saldo"><strong>{{ pesos(g.saldo) }}</strong></td>
                    @if (!personal()) {
                      <td class="num">@if (g.estado === 'PENDIENTE' && g.pagado === 0) {
                        <button type="button" class="btn peligro" [disabled]="ocupado()" (click)="cancelarCargo(g)">Cancelar</button>
                      }</td>
                    }
                  </tr>
                } @empty {
                  <tr><td colspan="7" class="ayuda">Sin cargos todavía.</td></tr>
                }
              </tbody>
            </table>
          </div>

          @if (c.saldo > 0) {
            <form class="formulario pago" (submit)="$event.preventDefault(); pagar(c)" novalidate>
              <p class="ancho"><strong>Registrar pago</strong> ·
                <small class="ayuda">{{ elegidos().size ? 'Se aplica a los cargos marcados.' : 'Se aplica a lo más antiguo primero.' }}</small></p>
              <label>Monto
                <input type="number" min="0.01" step="0.01" inputmode="decimal" [value]="monto() ?? ''" (input)="monto.set(numero($any($event.target).value))"
                       [placeholder]="sugerido(c)" />
              </label>
              <label>Forma
                <select [value]="forma()" (change)="forma.set($any($event.target).value)">
                  @for (f of formas; track f.clave) { <option [value]="f.clave">{{ f.nombre }}</option> }
                </select>
              </label>
              <label>Referencia <small>(opcional)</small>
                <input maxlength="60" [value]="referencia()" (input)="referencia.set($any($event.target).value)" placeholder="Folio SPEI, últimos 4 de la tarjeta…" />
              </label>
              <label>Fecha <input type="date" [max]="hoy" [value]="fecha()" (input)="fecha.set($any($event.target).value)" /></label>
              @if (forma() === 'EFECTIVO') { <p class="ayuda ancho">En efectivo la colegiatura no es deducible para los padres.</p> }
              <div class="acciones"><button type="submit" class="btn primario" [disabled]="ocupado()">Cobrar {{ pesos(monto() ?? sugeridoNumero(c)) }}</button></div>
            </form>
          }
          @if (recibo(); as r) {
            <p class="exito" role="status">Pago registrado con folio <strong>{{ r.folio }}</strong> por {{ pesos(r.monto) }}. <a [routerLink]="reciboDe(r)">Ver recibo</a></p>
          }

          <details>
            <summary>Cargo suelto (uniforme, libro, excursión…)</summary>
            <form class="formulario" (submit)="$event.preventDefault(); cargar()">
              <label>Concepto
                <select [value]="conceptoSuelto() ?? ''" (change)="conceptoSuelto.set(+$any($event.target).value || null)">
                  <option value="">Elige…</option>
                  @for (k of conceptosActivos(); track k.id) { <option [value]="k.id">{{ k.nombre }} · {{ pesos(k.monto) }}</option> }
                </select>
              </label>
              <label>Monto <small>(vacío = el del concepto)</small>
                <input type="number" min="0.01" step="0.01" [value]="montoSuelto() ?? ''" (input)="montoSuelto.set(numero($any($event.target).value))" />
              </label>
              <label class="ancho">Descripción <small>(opcional)</small>
                <input maxlength="120" [value]="descripcionSuelto()" (input)="descripcionSuelto.set($any($event.target).value)" placeholder="Uniforme deportivo talla 8" />
              </label>
              <div class="acciones"><button type="submit" class="btn" [disabled]="ocupado() || !conceptoSuelto()">Agregar cargo</button></div>
            </form>
          </details>

          @if (!personal()) {
          <details>
            <summary>Beca del ciclo actual</summary>
            <form class="formulario" (submit)="$event.preventDefault(); guardarBeca()">
              <label>Porcentaje <small>(0 la quita)</small>
                <input type="number" min="0" max="100" step="1" [value]="becaPorcentaje()" (input)="becaPorcentaje.set(+$any($event.target).value)" />
              </label>
              <label class="ancho">Motivo <small>(opcional)</small>
                <input maxlength="120" [value]="becaMotivo()" (input)="becaMotivo.set($any($event.target).value)" placeholder="Hermanos, excelencia, convenio…" />
              </label>
              <p class="ayuda ancho">Se descuenta de las colegiaturas que se generen de aquí en adelante.</p>
              <div class="acciones"><button type="submit" class="btn" [disabled]="ocupado()">Guardar beca</button></div>
            </form>
          </details>
          }

          @if (c.pagos.length) {
            <h4>Pagos</h4>
            <ul class="lista">
              @for (p of c.pagos; track p.id) {
                <li [class.apagado]="p.estado === 'CANCELADO'">
                  <div><strong>Folio {{ p.folio }}</strong> · {{ pesos(p.monto) }} · {{ forma_(p.forma) }} · {{ p.fecha | date: 'd MMM y' }}
                    <small>{{ aplicadoA(p) }}@if (p.referencia) { · Ref. {{ p.referencia }} }@if (p.estado === 'CANCELADO') { · Cancelado: {{ p.motivoCancelacion }} }</small></div>
                  <span class="botones-tutor">
                    <a class="btn" [routerLink]="reciboDe(p)" [attr.aria-label]="'Ver recibo folio ' + p.folio">Recibo</a>
                    @if (p.estado === 'APLICADO' && p.forma !== 'EN_LINEA' && !personal()) {
                      <button type="button" class="btn peligro" [disabled]="ocupado()" (click)="cancelarPago(p)">Cancelar</button>
                    }
                  </span>
                </li>
              }
            </ul>
          }
        } @else {
          <p class="ayuda">Cargando la cuenta…</p>
        }
      </section>

    } @else {
      <p class="ayuda" role="status">Cargando…</p>
    }
  `,
  styles: [ESTILOS_ESCOLAR, `
    .botones-tutor { display: inline-flex; flex-wrap: wrap; gap: .4rem; }
    .invitacion { flex: 1 1 100%; padding: .7rem .9rem; border-radius: var(--panel-radio); border: 1px dashed var(--follaje);
                  background: color-mix(in srgb, var(--follaje) 8%, var(--superficie)); }
    .invitacion p { margin: 0 0 .5rem; }
    .invitacion a.btn.primario { color: #fff; }
    .invitacion .codigo { font-size: 1.3rem; letter-spacing: .12em; font-family: ui-monospace, monospace; }
    .migas { margin: 0 0 .5rem; }
    .datos { line-height: 1.75; }
    .cargo { font-weight: 400; font-size: inherit; }
    .pago { margin-top: .9rem; padding-top: .8rem; border-top: 1px dashed var(--linea); }
    .pago p { margin: 0; }
    details .lista { margin-top: .8rem; }
  `],
})
export class AlumnoPage {
  readonly slug = input.required<string>();
  /** Id del alumno (de la ruta). */
  readonly alumno = input.required<string>();
  /** Pantalla de caja (/admin/escuela/…/caja/:id): solo la cuenta para cobrar; sin becas, cancelaciones ni expediente. */
  readonly personal = input(false);

  private readonly dialogo = inject(Dialogo);
  private readonly admin = inject(AdminApi);
  private readonly api = inject(EscolarApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly pesos = pesos;
  protected readonly formas = FORMAS_PAGO;
  protected readonly parentescos = PARENTESCOS;
  protected readonly hoy = hoyEnMexico();

  private readonly id = computed(() => Number(this.alumno()));
  protected readonly negocio = rxResource({
    params: () => (this.personal() ? undefined : this.slug()),
    stream: ({ params }) => this.admin.negocio(params),
  });
  protected readonly detalle = rxResource({
    params: () => ({ slug: this.slug(), id: this.id() }),
    stream: ({ params }) => this.api.alumno(params.slug, params.id),
  });
  protected readonly cuenta = rxResource({
    params: () => ({ slug: this.slug(), id: this.id() }),
    stream: ({ params }) => this.api.estadoDeCuenta(params.slug, params.id),
  });
  protected readonly grupos = rxResource({
    params: () => (this.personal() ? undefined : this.slug()),
    stream: ({ params }) => this.api.grupos(params),
  });
  protected readonly conceptos = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.conceptos(params) });

  protected readonly a = computed<AlumnoDetalle | undefined>(() => (this.detalle.hasValue() ? this.detalle.value() : undefined));
  /** Su grupo del ciclo actual (caja no carga los grupos: toma la inscripción más reciente). */
  protected readonly grupoActual = computed(() => {
    const inscrito = this.a()?.inscripciones.filter((i) => i.estado === 'INSCRITO') ?? [];
    if (this.personal()) return inscrito[0]?.grupo ?? null;
    const ids = new Set((this.grupos.value() ?? []).map((g) => g.id));
    return inscrito.find((i) => ids.has(i.grupoId))?.grupo ?? null;
  });
  protected readonly beca = computed(() => (this.cuenta.hasValue() ? this.cuenta.value().beca : null));
  protected readonly tutorQuePaga = computed(() => this.a()?.tutores.find((t) => t.paga) ?? null);
  protected readonly conceptosActivos = computed(() => (this.conceptos.value() ?? []).filter((k) => k.activo));

  protected readonly elegidos = signal<ReadonlySet<number>>(new Set());
  protected readonly monto = signal<number | null>(null);
  protected readonly forma = signal<FormaPago>('EFECTIVO');
  protected readonly referencia = signal('');
  protected readonly fecha = signal(this.hoy);
  protected readonly recibo = signal<PagoEscolar | null>(null);

  protected readonly conceptoSuelto = signal<number | null>(null);
  protected readonly montoSuelto = signal<number | null>(null);
  protected readonly descripcionSuelto = signal('');

  protected readonly becaPorcentaje = linkedSignal(() => (this.cuenta.hasValue() ? this.cuenta.value().beca?.porcentaje ?? 0 : 0));
  protected readonly becaMotivo = linkedSignal(() => (this.cuenta.hasValue() ? this.cuenta.value().beca?.motivo ?? '' : ''));

  protected readonly grupoElegido = signal<number | null>(null);

  protected readonly tNombre = signal('');
  protected readonly tTelefono = signal('');
  protected readonly tCorreo = signal('');
  protected readonly tParentesco = signal<Parentesco>('MADRE');
  protected readonly tPaga = signal(false);

  /** Lo que se escribió en «Datos del alumno» al pulsar Guardar. */
  protected datos = { nombre: '', apellidoPaterno: '', apellidoMaterno: '', curp: '' };

  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);

  protected numero(v: string): number | null {
    const n = Number(v);
    return v === '' || Number.isNaN(n) ? null : n;
  }

  protected readonly forma_ = nombreForma;

  protected readonly telefono = telefonoLegible;

  protected parentesco(p: Parentesco): string {
    return PARENTESCOS.find((x) => x.clave === p)?.nombre ?? p;
  }

  protected reciboDe(p: PagoEscolar): (string | number)[] {
    return this.personal() ? ['/admin/escuela', this.slug(), 'caja', this.id(), 'recibos', p.id]
      : ['/admin/negocios', this.slug(), 'escolar', 'alumnos', this.id(), 'recibos', p.id];
  }

  protected aplicadoA(p: PagoEscolar): string {
    return p.aplicado.map((x) => `${x.descripcion} ${pesos(x.monto)}`).join(', ');
  }

  protected elegir(id: number): void {
    const s = new Set(this.elegidos());
    if (s.has(id)) s.delete(id); else s.add(id);
    this.elegidos.set(s);
    this.monto.set(null);
  }

  /** Lo que se cobra si no se escribe monto: lo marcado o, sin marcar, todo lo vencido (o todo). */
  protected sugeridoNumero(c: EstadoDeCuenta): number {
    if (this.elegidos().size) return saldoDe(c.cargos, this.elegidos());
    return c.saldoVencido > 0 ? c.saldoVencido : c.saldo;
  }

  protected sugerido(c: EstadoDeCuenta): string {
    return String(this.sugeridoNumero(c));
  }

  protected pagar(c: EstadoDeCuenta): void {
    const monto = this.monto() ?? this.sugeridoNumero(c);
    if (!(monto > 0)) {
      this.error.set('Escribe el monto del pago.');
      return;
    }
    this.recibo.set(null);
    this.hacer(this.api.pagar(this.slug(), this.id(), {
      monto, forma: this.forma(), referencia: this.referencia().trim() || null, fecha: this.fecha() || null,
      cargos: [...this.elegidos()],
    }), (p) => {
      this.recibo.set(p);
      this.elegidos.set(new Set());
      this.monto.set(null);
      this.referencia.set('');
      this.cuenta.reload();
    });
  }

  protected async cancelarPago(p: PagoEscolar): Promise<void> {
    const motivo = await this.dialogo.pedirTexto(`Folio ${p.folio} por ${pesos(p.monto)}. Lo pagado vuelve a quedar como adeudo.`, {
      titulo: 'Cancelar el pago', etiqueta: 'Motivo', multilinea: true, obligatorio: true,
      aceptar: 'Cancelar pago', cancelar: 'No, regresar', peligro: true });
    if (!motivo) return;
    this.hacer(this.api.cancelarPago(this.slug(), p.id, motivo), () => this.cuenta.reload());
  }

  protected async cancelarCargo(g: Cargo): Promise<void> {
    if (!(await this.dialogo.confirmar(`«${g.descripcion}» por ${pesos(g.saldo)}.`,
      { titulo: '¿Cancelar el cargo?', aceptar: 'Cancelar cargo', cancelar: 'No, regresar', peligro: true }))) return;
    this.hacer(this.api.cancelarCargo(this.slug(), this.id(), g.id), (c) => this.cuenta.set(c));
  }

  protected cargar(): void {
    const concepto = this.conceptoSuelto();
    if (!concepto) return;
    this.hacer(this.api.cargar(this.slug(), this.id(), concepto, this.montoSuelto(), this.descripcionSuelto().trim() || null), (c) => {
      this.cuenta.set(c);
      this.conceptoSuelto.set(null);
      this.montoSuelto.set(null);
      this.descripcionSuelto.set('');
    });
  }

  protected guardarBeca(): void {
    this.hacer(this.api.guardarBeca(this.slug(), this.id(), this.becaPorcentaje(), this.becaMotivo().trim() || null),
      () => this.cuenta.reload());
  }

  protected inscribir(): void {
    const g = this.grupoElegido();
    if (!g) return;
    this.hacer(this.api.inscribir(this.slug(), this.id(), g), (d) => {
      this.detalle.set(d);
      this.grupoElegido.set(null);
      this.grupos.reload();
    });
  }

  protected agregarTutor(): void {
    if (!this.tNombre().trim() || !this.tTelefono().trim()) {
      this.error.set('Escribe el nombre y el teléfono del tutor.');
      return;
    }
    this.hacer(this.api.agregarTutor(this.slug(), this.id(), {
      nombre: this.tNombre().trim(), telefono: this.tTelefono().trim(), correo: this.tCorreo().trim() || null,
      parentesco: this.tParentesco(), paga: this.tPaga(),
    }), (d) => {
      this.detalle.set(d);
      this.tNombre.set('');
      this.tTelefono.set('');
      this.tCorreo.set('');
      this.tPaga.set(false);
    });
  }

  protected readonly portal = textoPortal;
  protected readonly invitacion = signal<InvitacionPortal | null>(null);

  protected invitar(tutor: number): void {
    this.hacer(this.api.invitarAlPortal(this.slug(), tutor), (inv) => {
      this.invitacion.set(inv);
      this.detalle.reload();
    });
  }

  protected whatsapp(inv: InvitacionPortal): string | null {
    return enlaceWhatsApp(inv.telefono, inv.mensaje);
  }

  protected async quitarAcceso(tutor: number, nombre: string): Promise<void> {
    if (!(await this.dialogo.confirmar(`${nombre} dejará de ver a sus hijos de esta escuela en el portal de padres.`,
      { titulo: 'Quitar acceso al portal', aceptar: 'Quitar acceso', peligro: true }))) return;
    this.hacer(this.api.quitarAccesoAlPortal(this.slug(), tutor), () => {
      this.invitacion.set(null);
      this.detalle.reload();
    });
  }

  protected async quitarTutor(tutor: number, nombre: string): Promise<void> {
    if (!(await this.dialogo.confirmar(`${nombre} dejará de ser tutor de este alumno.`,
      { titulo: 'Quitar tutor', aceptar: 'Quitar tutor', peligro: true }))) return;
    this.hacer(this.api.quitarTutor(this.slug(), this.id(), tutor), (d) => this.detalle.set(d));
  }

  protected guardarDatos(al: AlumnoDetalle): void {
    const d = this.datos;
    this.hacer(this.api.editarAlumno(this.slug(), al.id, {
      nombre: d.nombre.trim(), apellidoPaterno: d.apellidoPaterno.trim(), apellidoMaterno: d.apellidoMaterno.trim() || null,
      curp: d.curp.trim(), fechaNacimiento: null,
    }), (nuevo) => this.detalle.set(nuevo));
  }

  protected async baja(al: AlumnoDetalle): Promise<void> {
    if (!(await this.dialogo.confirmar(`${al.nombre} deja su lugar en el grupo. Su expediente y su cuenta se conservan.`,
      { titulo: 'Dar de baja', aceptar: 'Dar de baja', peligro: true }))) return;
    this.hacer(this.api.baja(this.slug(), al.id), (d) => {
      this.detalle.set(d);
      this.grupos.reload();
    });
  }

  protected reactivar(): void {
    this.hacer(this.api.reactivar(this.slug(), this.id()), (d) => this.detalle.set(d));
  }

  private hacer<T>(op: Observable<T>, despues: (r: T) => void): void {
    this.error.set(null);
    this.ocupado.set(true);
    op.subscribe({
      next: (r) => {
        this.ocupado.set(false);
        despues(r);
      },
      error: (e) => {
        this.error.set(mensajeDeError(e));
        this.ocupado.set(false);
      },
    });
  }
}
