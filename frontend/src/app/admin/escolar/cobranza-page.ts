import { Component, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { AdminApi } from '../admin.api';
import { SesionService } from '../sesion';
import { mensajeDeError } from '../autorizacion';
import { NegocioTabs } from '../negocios/negocio-tabs';
import { EscolarApi } from './escolar.api';
import { ESTILOS_ESCOLAR } from './escolar.estilos';
import {
  Adeudo, ClaveNivel, Concepto, EdicionConcepto, NIVELES, ReglasCobranza, TIPOS_CONCEPTO, TipoConcepto, hoyEnMexico,
  nombreNivel, periodoDe, pesos, telefonoLegible, valorSiHay,
} from './escolar.model';
import { Dialogo } from '../../compartido/dialogo';

const CONCEPTO_VACIO: EdicionConcepto = { nombre: '', tipo: 'COLEGIATURA', nivel: null, monto: 0, activo: true };

/** Mensaje de WhatsApp para recordarle un adeudo al tutor que paga. */
export function recordatorio(a: Adeudo, escuela: string): string {
  const saludo = a.tutor ? `Hola, ${a.tutor.split(' ')[0]}.` : 'Hola.';
  return `${saludo} Le escribimos de ${escuela}: ${a.alumno} tiene ${pesos(a.saldoVencido)} vencidos. `
    + 'Si ya pagó, por favor ignore este mensaje. ¡Gracias!';
}

/** Enlace de WhatsApp con el mensaje ya escrito; null si no hay teléfono. */
export function enlaceWhatsApp(telefono: string | null, texto: string): string | null {
  const digitos = (telefono ?? '').replace(/\D/g, '');
  if (!digitos) return null;
  const numero = digitos.length === 10 ? '52' + digitos : digitos;
  return `https://wa.me/${numero}?text=${encodeURIComponent(texto)}`;
}

/**
 * Cobranza de la escuela: reglas (día límite y recargo), conceptos de cobro, generar la colegiatura
 * del mes para todos los inscritos y la lista de adeudos para cobrar.
 */
@Component({
  selector: 'app-cobranza-page',
  imports: [NegocioTabs, RouterLink],
  template: `
    @if (!personal()) { <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="escolar-cobranza" /> }

    <header class="escolar-cabeza">
      <h2 class="subtitulo">{{ personal() ? 'Adeudos' : 'Cobranza y caja' }}</h2>
      <p class="guia">{{ personal() ? 'Recuerda el pago por WhatsApp o toca «Cobrar» para registrar el pago en caja.'
        : 'Recuerda el pago por WhatsApp o cobra en caja. El recargo se suma solo después de la fecha límite.' }}</p>
    </header>
    @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
    @if (aviso(); as a) { <p class="exito" role="status">{{ a }}</p> }

    @if (lista(); as lista) {
      <dl class="kpis">
        <div [class.mal]="lista.length > 0"><dt>vencido en total</dt><dd>{{ pesos(totalVencido()) }}</dd></div>
        <div><dt>{{ lista.length === 1 ? 'alumno con adeudo vencido' : 'alumnos con adeudo vencido' }}</dt><dd>{{ lista.length }}</dd></div>
      </dl>
    }
    <section class="ficha" aria-labelledby="t-adeudos">
      <h3 id="t-adeudos">Adeudos vencidos</h3>
      @if (lista(); as lista) {
        @if (lista.length) {
          <table class="tabla-escolar apila">
            <thead><tr><th>Alumno</th><th>Tutor que paga</th><th class="num">Vencido</th><th class="num">Saldo</th><th></th></tr></thead>
            <tbody>
              @for (a of lista; track a.alumnoId) {
                <tr>
                  <td><a [routerLink]="cuentaDe(a)">{{ a.alumno }}</a>
                    <small>{{ a.grupo ?? 'Sin grupo' }} · {{ a.cargosVencidos }} {{ a.cargosVencidos === 1 ? 'cargo vencido' : 'cargos vencidos' }}</small></td>
                  <td data-l="Tutor">{{ a.tutor ?? 'Sin tutor' }}@if (a.telefono) { <small>{{ telefono(a.telefono) }}</small> }</td>
                  <td class="num" data-l="Vencido"><strong class="rojo">{{ pesos(a.saldoVencido) }}</strong></td>
                  <td class="num" data-l="Saldo">{{ pesos(a.saldo) }}</td>
                  <td class="num"><span class="botones">
                    @if (whatsapp(a); as url) { <a class="btn wa" [href]="url" target="_blank" rel="noopener" [attr.aria-label]="'Recordar por WhatsApp a ' + a.tutor">Recordar</a> }
                    <a class="btn primario" [routerLink]="cuentaDe(a)" fragment="t-cuenta" [attr.aria-label]="'Cobrar a ' + a.alumno">Cobrar</a>
                  </span></td>
                </tr>
              }
            </tbody>
          </table>
        } @else {
          <p class="ayuda">Nadie debe nada vencido. ¡Todo al corriente!</p>
        }
      } @else if (adeudos.error(); as e) {
        <p class="error" role="alert">{{ mensaje(e) }}</p>
      } @else {
        <p class="ayuda">Cargando…</p>
      }
    </section>

    @if (!personal()) {
    <div class="dos">
    <section class="ficha" aria-labelledby="t-generar">
      <h3 id="t-generar">Generar cargos del mes</h3>
      <p class="ayuda">Crea el cargo a todos los alumnos inscritos en el ciclo actual (del nivel del concepto). Si ya lo tienen, no se repite.
        La beca de cada alumno se descuenta de la colegiatura.</p>
      <form class="formulario" (submit)="$event.preventDefault(); generar()">
        <label>Concepto
          <select [value]="conceptoGenerar() ?? ''" (change)="conceptoGenerar.set(+$any($event.target).value || null)">
            <option value="">Elige…</option>
            @for (k of activos(); track k.id) { <option [value]="k.id">{{ k.nombre }} · {{ pesos(k.monto) }}</option> }
          </select>
        </label>
        <label>Mes <input type="month" [value]="periodo()" (input)="periodo.set($any($event.target).value)" /></label>
        <div class="acciones"><button type="submit" class="btn primario" [disabled]="ocupado() || !conceptoGenerar()">Generar cargos</button></div>
      </form>
    </section>
    <section class="ficha" aria-labelledby="t-reglas">
      <h3 id="t-reglas">Reglas de pago</h3>
      <form class="formulario" (submit)="$event.preventDefault(); guardarReglas()" novalidate>
        <label>Día límite de pago
          <input type="number" min="1" max="28" step="1" [value]="dia()" (input)="dia.set(+$any($event.target).value)" />
        </label>
        <label>Recargo fijo (pesos)
          <input type="number" min="0" step="1" [value]="recargoMonto()" (input)="recargoMonto.set(+$any($event.target).value)" />
        </label>
        <label>Recargo (% de lo que se debe)
          <input type="number" min="0" max="100" step="0.5" [value]="recargoPorcentaje()" (input)="recargoPorcentaje.set(+$any($event.target).value)" />
        </label>
        <p class="ayuda ancho">{{ ejemplo() }}</p>
        <div class="acciones"><button type="submit" class="btn primario" [disabled]="ocupado()">Guardar reglas</button></div>
      </form>
    </section>
    </div>

    <section class="ficha" aria-labelledby="t-conceptos">
      <h3 id="t-conceptos">Conceptos de cobro</h3>
      <ul class="lista">
        @for (k of conceptos.value() ?? []; track k.id) {
          <li [class.apagado]="!k.activo">
            <div><strong>{{ k.nombre }}</strong> · {{ pesos(k.monto) }}
              <small>{{ tipo(k.tipo) }} · {{ nivel(k.nivel) }}{{ k.activo ? '' : ' · desactivado' }}</small></div>
            <button type="button" class="btn" (click)="editar(k)">Editar</button>
          </li>
        } @empty {
          <li class="ayuda">Agrega la colegiatura de cada nivel y lo demás que cobra la escuela (inscripción, uniformes…).</li>
        }
      </ul>
      <form class="formulario" (submit)="$event.preventDefault(); guardarConcepto()" novalidate>
        <p class="ancho"><strong>{{ editando() ? 'Editar concepto' : 'Nuevo concepto' }}</strong></p>
        <label class="ancho">Nombre <input maxlength="80" [value]="concepto().nombre" (input)="campo('nombre', $any($event.target).value)" placeholder="Colegiatura primaria" /></label>
        <label>Tipo
          <select [value]="concepto().tipo" (change)="campo('tipo', $any($event.target).value)">
            @for (t of tipos; track t.clave) { <option [value]="t.clave">{{ t.nombre }}</option> }
          </select>
        </label>
        <label>Nivel
          <select [value]="concepto().nivel ?? ''" (change)="campo('nivel', $any($event.target).value || null)">
            <option value="">Todos</option>
            @for (n of niveles; track n.clave) { <option [value]="n.clave">{{ n.nombre }}</option> }
          </select>
        </label>
        <label>Monto <input type="number" min="0.01" step="0.01" inputmode="decimal" [value]="concepto().monto || ''" (input)="campo('monto', +$any($event.target).value)" /></label>
        <label class="en-linea"><input type="checkbox" [checked]="concepto().activo" (change)="campo('activo', $any($event.target).checked)" /> Activo</label>
        @if (concepto().tipo === 'COLEGIATURA') { <p class="ayuda ancho">Solo la colegiatura es deducible para los padres y solo a ella se le aplican beca y recargo.</p> }
        <div class="acciones">
          @if (editando()) { <button type="button" class="btn" (click)="nuevo()">Cancelar</button> }
          <button type="submit" class="btn primario" [disabled]="ocupado()">{{ editando() ? 'Guardar' : 'Agregar concepto' }}</button>
        </div>
      </form>
    </section>

    }
  `,
  styles: [ESTILOS_ESCOLAR],
})
export class CobranzaPage {
  readonly slug = input.required<string>();
  /** Pantalla de caja (/admin/escuela/…/adeudos): solo la lista de adeudos. */
  readonly personal = input(false);
  private readonly dialogo = inject(Dialogo);
  private readonly sesion = inject(SesionService);

  private readonly admin = inject(AdminApi);
  private readonly api = inject(EscolarApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly pesos = pesos;
  protected readonly tipos = TIPOS_CONCEPTO;
  protected readonly niveles = NIVELES;

  protected readonly negocio = rxResource({
    params: () => (this.personal() ? undefined : this.slug()),
    stream: ({ params }) => this.admin.negocio(params),
  });
  protected readonly reglas = rxResource({
    params: () => (this.personal() ? undefined : this.slug()),
    stream: ({ params }) => this.api.reglas(params),
  });
  protected readonly conceptos = rxResource({
    params: () => (this.personal() ? undefined : this.slug()),
    stream: ({ params }) => this.api.conceptos(params),
  });
  protected readonly adeudos = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.adeudos(params) });

  private readonly r = computed<ReglasCobranza | undefined>(() => (this.reglas.hasValue() ? this.reglas.value() : undefined));
  protected readonly dia = linkedSignal(() => this.r()?.diaLimite ?? 10);
  protected readonly recargoMonto = linkedSignal(() => this.r()?.recargoMonto ?? 0);
  protected readonly recargoPorcentaje = linkedSignal(() => this.r()?.recargoPorcentaje ?? 0);
  protected readonly ejemplo = computed(() => {
    const fijo = this.recargoMonto();
    const pct = this.recargoPorcentaje();
    if (!fijo && !pct) return `La colegiatura vence el día ${this.dia()} de cada mes, sin recargo.`;
    const recargo = Math.round((fijo + 2000 * pct / 100) * 100) / 100;
    return `La colegiatura vence el día ${this.dia()}. Una colegiatura de $2,000 sin pagar a tiempo suma ${pesos(recargo)} de recargo (una sola vez).`;
  });

  protected readonly activos = computed(() => (this.conceptos.value() ?? []).filter((k) => k.activo));
  protected readonly lista = computed(() => valorSiHay(this.adeudos));
  protected cuentaDe(a: Adeudo): (string | number)[] {
    return this.personal() ? ['/admin/escuela', this.slug(), 'caja', a.alumnoId]
      : ['/admin/negocios', this.slug(), 'escolar', 'alumnos', a.alumnoId];
  }
  protected readonly totalVencido = computed(() => (this.lista() ?? []).reduce((s, a) => s + a.saldoVencido, 0));

  protected readonly conceptoGenerar = signal<number | null>(null);
  protected readonly periodo = signal(periodoDe(hoyEnMexico()));

  protected readonly concepto = signal<EdicionConcepto>({ ...CONCEPTO_VACIO });
  protected readonly editando = signal<number | null>(null);

  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly aviso = signal<string | null>(null);

  protected readonly telefono = telefonoLegible;

  protected tipo(t: TipoConcepto): string {
    return TIPOS_CONCEPTO.find((x) => x.clave === t)?.nombre ?? t;
  }

  protected nivel(n: ClaveNivel | null): string {
    return nombreNivel(n);
  }

  protected whatsapp(a: Adeudo): string | null {
    const escuela = this.negocio.value()?.nombre ?? this.sesion.usuario()?.negocioNombre ?? 'la escuela';
    return enlaceWhatsApp(a.telefono, recordatorio(a, escuela));
  }

  protected campo<K extends keyof EdicionConcepto>(k: K, v: EdicionConcepto[K]): void {
    this.concepto.update((c) => ({ ...c, [k]: v }));
  }

  protected editar(k: Concepto): void {
    const { id, ...resto } = k;
    this.editando.set(id);
    this.concepto.set(resto);
  }

  protected nuevo(): void {
    this.editando.set(null);
    this.concepto.set({ ...CONCEPTO_VACIO });
  }

  protected guardarConcepto(): void {
    const c = this.concepto();
    if (!c.nombre.trim() || !(c.monto > 0)) {
      this.error.set('Escribe el nombre del concepto y un monto mayor que cero.');
      return;
    }
    const id = this.editando();
    const datos = { ...c, nombre: c.nombre.trim() };
    this.hacer(id ? this.api.editarConcepto(this.slug(), id, datos) : this.api.crearConcepto(this.slug(), datos), () => {
      this.nuevo();
      this.conceptos.reload();
    });
  }

  protected async generar(): Promise<void> {
    const id = this.conceptoGenerar();
    const k = this.activos().find((x) => x.id === id);
    if (!k || !this.periodo()) return;
    if (!(await this.dialogo.confirmar(`Se generará «${k.nombre}» de ${this.periodo()} para todos los inscritos.`,
      { titulo: '¿Generar los cargos?', aceptar: 'Generar cargos' }))) return;
    this.hacer(this.api.generarCargos(this.slug(), k.id, this.periodo()), (r) => {
      this.aviso.set(`Se generaron ${r.generados} cargos por ${pesos(r.total)}`
        + (r.yaExistian ? ` (${r.yaExistian} ya los tenían).` : '.'));
      this.adeudos.reload();
    });
  }

  protected guardarReglas(): void {
    if (this.dia() < 1 || this.dia() > 28) {
      this.error.set('El día límite va del 1 al 28.');
      return;
    }
    this.hacer(this.api.guardarReglas(this.slug(), {
      diaLimite: this.dia(), recargoMonto: this.recargoMonto(), recargoPorcentaje: this.recargoPorcentaje(),
    }), (r) => {
      this.reglas.set(r);
      this.aviso.set('Reglas guardadas.');
      this.adeudos.reload();
    });
  }

  private hacer<T>(op: Observable<T>, despues: (r: T) => void): void {
    this.error.set(null);
    this.aviso.set(null);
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
