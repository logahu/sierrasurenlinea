import { DatePipe } from '@angular/common';
import { Component, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { mensajeDeError } from '../admin/autorizacion';
import { LealtadClienteApi } from '../lealtad/lealtad.api';
import { Premio, casillas, textoMovimiento } from '../lealtad/lealtad.model';
import { Dialogo } from '../compartido/dialogo';

/**
 * Mis tarjetas de lealtad: una por negocio (los puntos valen solo ahí). En la tarjeta de un negocio se ven
 * los sellos para el servicio gratis, los puntos, los premios que alcanzan y el historial.
 */
@Component({
  selector: 'app-lealtad-cliente-page',
  imports: [RouterLink, DatePipe],
  styleUrl: './cuenta.scss',
  styles: `
    .volver { font-size: .9rem; }
    .tarjetas { list-style: none; margin: 0; padding: 0; display: grid; gap: .6rem; }
    .tarjetas a { display: grid; grid-template-columns: 1fr auto; gap: .15rem 1rem; padding: .8rem 1rem; border: 1px solid var(--linea); border-radius: .85rem; color: var(--tinta); text-decoration: none; }
    .tarjetas small { color: var(--tinta-suave); }
    .tarjetas strong.puntos { color: var(--follaje); }
    .sellos { display: flex; flex-wrap: wrap; gap: .4rem; margin: .5rem 0; }
    .sellos span { width: 1.9rem; height: 1.9rem; border-radius: 50%; border: 2px dashed var(--linea); display: grid; place-items: center; font-size: .8rem; }
    .sellos span.lleno { border: 2px solid var(--follaje); background: var(--follaje); color: #fff; }
    .gratis { padding: .6rem .8rem; border-radius: .85rem; background: color-mix(in srgb, var(--follaje) 14%, var(--superficie)); font-weight: 600; }
    .saldo { font-size: 1.6rem; font-weight: 700; margin: .2rem 0; }
    .premios { list-style: none; margin: 0; padding: 0; display: grid; gap: .5rem; }
    .premios li { display: flex; justify-content: space-between; align-items: center; gap: .75rem; padding: .7rem .9rem; border: 1px solid var(--linea); border-radius: .85rem; }
    .premios small { display: block; color: var(--tinta-suave); }
    .movs { list-style: none; margin: 0; padding: 0; font-size: .9rem; }
    .movs li { display: flex; justify-content: space-between; gap: 1rem; padding: .35rem 0; border-bottom: 1px dotted var(--linea); }
    .movs li.cancelado span { text-decoration: line-through; color: var(--tinta-suave); }
    .movs small { color: var(--tinta-suave); white-space: nowrap; }
    .terminos { font-size: .85rem; color: var(--tinta-suave); }
  `,
  template: `
    <section class="tarjeta-cuenta ancha">
      @if (negocio(); as slug) {
        <p class="volver"><a routerLink="/cuenta/lealtad">← Mis tarjetas</a></p>
        @if (tarjeta.error(); as e) {
          <p class="error" role="alert">{{ mensaje(e) }}</p>
        } @else if (tarjeta.value(); as t) {
          <h1>{{ t.programa.negocioNombre }}</h1>
          @if (!t.programa.activo) { <p class="intro">El programa está en pausa: tus puntos y sellos se conservan.</p> }

          @if (t.programa.sellosActivo) {
            <h2>Sellos</h2>
            <div class="sellos" [attr.aria-label]="(t.saldo.sellos % t.saldo.sellosMeta) + ' de ' + t.saldo.sellosMeta + ' sellos'">
              @for (s of casillas(t.saldo); track $index) { <span [class.lleno]="s">{{ s ? '✓' : $index + 1 }}</span> }
            </div>
            @if (t.saldo.gratisDisponibles > 0) {
              <p class="gratis">🎉 Tienes {{ t.saldo.gratisDisponibles === 1 ? 'un servicio gratis' : t.saldo.gratisDisponibles + ' servicios gratis' }}. Pídelo al negocio en tu siguiente servicio@if (t.programa.gratisTope) { (cubre hasta \${{ t.programa.gratisTope }})}.</p>
            } @else {
              <p class="intro">Te faltan {{ t.saldo.sellosParaElSiguiente }} para tu servicio gratis.</p>
            }
          }

          @if (t.programa.puntosActivo) {
            <h2>Puntos</h2>
            <p class="saldo">{{ t.saldo.puntos }} puntos</p>
            <p class="intro">Ganas 1 punto por cada \${{ t.programa.pesosPorPunto }} de cada servicio entregado.</p>
            @if (avisoCanje(); as a) { <p class="exito" role="status">{{ a }}</p> }
            @if (errorCanje(); as e) { <p class="error" role="alert">{{ e }}</p> }
            <ul class="premios">
              @for (p of t.programa.premios; track p.id) {
                <li>
                  <div><strong>{{ p.nombre }}</strong> · {{ p.puntos }} puntos
                    @if (p.descripcion) { <small>{{ p.descripcion }}</small> }
                    @if (p.agotado) { <small>Agotado</small> } @else if (p.puntos > t.saldo.puntos) { <small>Te faltan {{ p.puntos - t.saldo.puntos }} puntos</small> }
                  </div>
                  <button type="button" class="btn primario" [disabled]="!t.programa.activo || p.agotado || p.puntos > t.saldo.puntos || ocupado()"
                          (click)="canjear(slug, p)">Canjear</button>
                </li>
              } @empty {
                <li class="nota">Este negocio aún no publica premios.</li>
              }
            </ul>
          }

          <h2>Movimientos</h2>
          <ul class="movs">
            @for (m of t.movimientos; track m.id) {
              <li [class.cancelado]="m.estado === 'CANCELADO'"><span>{{ texto(m) }}</span><small>{{ m.creado | date: 'd MMM yyyy' }}</small></li>
            } @empty {
              <li class="nota">Aún no tienes movimientos. Ganas sellos y puntos cuando tu pedido queda entregado.</li>
            }
          </ul>
          @if (t.programa.terminos) { <p class="terminos">{{ t.programa.terminos }}</p> }
        } @else {
          <p role="status">Cargando…</p>
        }
      } @else {
        <p class="volver"><a routerLink="/cuenta">← Mi cuenta</a></p>
        <h1>Mis tarjetas de lealtad</h1>
        <p class="intro">En los negocios con programa de lealtad, cada servicio entregado te da sellos y puntos. Valen solo en el negocio donde los ganaste.</p>
        @if (tarjetas.error(); as e) {
          <p class="error" role="alert">{{ mensaje(e) }}</p>
        } @else if (tarjetas.value(); as lista) {
          <ul class="tarjetas">
            @for (t of lista; track t.negocioSlug) {
              <li>
                <a [routerLink]="['/cuenta/lealtad', t.negocioSlug]">
                  <strong>{{ t.negocioNombre }}</strong><strong class="puntos">{{ t.saldo.puntos }} pts</strong>
                  <small>{{ t.saldo.sellos % t.saldo.sellosMeta }}/{{ t.saldo.sellosMeta }} sellos
                    @if (t.saldo.gratisDisponibles) { · 🎉 servicio gratis disponible }
                    @if (!t.activo) { · en pausa }</small>
                </a>
              </li>
            } @empty {
              <li class="nota">Aún no tienes tarjetas. Aparecen cuando te entregan tu primer pedido en un negocio con programa de lealtad.</li>
            }
          </ul>
        } @else {
          <p role="status">Cargando…</p>
        }
      }
    </section>
  `,
})
export class LealtadClientePage {
  /** Slug del negocio (/cuenta/lealtad/:negocio); vacío = la lista de tarjetas. */
  readonly negocio = input<string>();

  private readonly dialogo = inject(Dialogo);
  private readonly api = inject(LealtadClienteApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly casillas = casillas;
  protected readonly texto = textoMovimiento;

  protected readonly tarjetas = rxResource({
    params: () => (this.negocio() ? undefined : true),
    stream: () => this.api.misTarjetas(),
  });
  protected readonly tarjeta = rxResource({
    params: () => this.negocio(),
    stream: ({ params }) => this.api.miTarjeta(params),
  });

  protected readonly ocupado = signal(false);
  protected readonly avisoCanje = signal<string | null>(null);
  protected readonly errorCanje = signal<string | null>(null);

  protected async canjear(slug: string, p: Premio): Promise<void> {
    if (!(await this.dialogo.confirmar(`Se descuentan ${p.puntos} puntos de tu tarjeta.`,
      { titulo: `¿Canjear por ${p.nombre}?`, aceptar: 'Canjear' }))) return;
    this.avisoCanje.set(null);
    this.errorCanje.set(null);
    this.ocupado.set(true);
    this.api.canjear(slug, p.id).subscribe({
      next: (t) => {
        this.tarjeta.set(t);
        this.avisoCanje.set(`Listo: pediste ${p.nombre}. El negocio te avisará cuando esté listo para entregártelo.`);
        this.ocupado.set(false);
      },
      error: (e) => {
        this.errorCanje.set(mensajeDeError(e));
        this.ocupado.set(false);
      },
    });
  }
}
