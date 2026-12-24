import { HttpClient } from '@angular/common/http';
import { Component, computed, inject, input } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { environment } from '../../../environments/environment';
import { AdminApi } from '../admin.api';
import { mensajeDeError } from '../autorizacion';
import { DestinoQr, dibujarCartel, enlaceQr, modulosQr, trazoQr } from './codigo-qr';
import { NegocioTabs } from './negocio-tabs';

interface Conteo { hoy: number; ultimos30: number; total: number }

/** Códigos QR para imprimir: uno lleva a la página del negocio y otro a dejar su reseña en Google. */
@Component({
  selector: 'app-codigos-qr-page',
  imports: [NegocioTabs, RouterLink],
  template: `
    <app-negocio-tabs [slug]="slug()" [negocio]="n()" seccion="qr" />
    <header><h2 class="subtitulo">Códigos QR</h2>
      <p class="ayuda">Descárgalos, imprímelos y ponlos en el mostrador, la entrada o tus tarjetas. Se abren con la cámara del celular.</p></header>
    @if (negocio.error(); as e) { <p class="error" role="alert">{{ mensaje(e) }}</p> }
    @if (n(); as n) {
      <div class="tarjetas">
        @for (q of codigos(); track q.destino) {
          <section class="tarjeta" [attr.aria-label]="q.titulo">
            @if (q.falta) {
              <div class="cuadro vacio"><p>Falta el enlace de reseñas de Google.</p></div>
              <h3>{{ q.titulo }}</h3>
              <p class="ayuda">Agrégalo en los datos del negocio y aquí aparece su código.</p>
              <a class="btn primario" [routerLink]="['/admin/negocios', n.slug, 'datos', 'google']">Agregar enlace</a>
            } @else {
              <div class="cuadro"><svg [attr.viewBox]="'0 0 ' + q.lado + ' ' + q.lado" role="img" [attr.aria-label]="'Código QR: ' + q.enlace" shape-rendering="crispEdges">
                <rect width="100%" height="100%" fill="#fff" /><path [attr.d]="q.trazo" fill="#000" /></svg></div>
              <h3>{{ q.titulo }}</h3>
              <p class="ayuda">{{ q.explica }}</p>
              @if (q.conteo; as c) {
                <p class="conteo"><strong>{{ c.ultimos30 }}</strong> {{ c.ultimos30 === 1 ? 'escaneo' : 'escaneos' }} en 30 días
                  <small>{{ c.hoy }} hoy · {{ c.total }} en total</small></p>
              }
              <button type="button" class="btn primario" (click)="descargar(q)">Descargar para imprimir</button>
            }
          </section>
        }
      </div>
      @if (escaneos.error()) { <p class="error" role="alert">No se pudo cargar cuántas veces se han escaneado.</p> }
      <p class="ayuda">Si cambias tu enlace de reseñas, los códigos ya impresos siguen sirviendo. No se cuentan los escaneos hechos con tu sesión del panel abierta.</p>
    }
  `,
  styles: `
    .tarjetas { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 16rem), 20rem)); gap: 1rem; margin: 1rem 0; }
    .tarjeta { display: grid; gap: .6rem; align-content: start; padding: 1.1rem; background: var(--superficie); border: 1px solid var(--linea); border-radius: 1rem; }
    .tarjeta > * { margin: 0; } .tarjeta h3 { font-family: var(--font-display); font-size: 1.2rem; }
    .cuadro { padding: .5rem; background: #fff; border: 1px solid var(--linea); border-radius: .8rem; }
    .cuadro svg { display: block; width: 100%; }
    .vacio { display: grid; place-items: center; aspect-ratio: 1; padding: 1.5rem; text-align: center; background: var(--fondo-alt); }
    .conteo strong { font-family: var(--font-display); font-size: 1.5rem; }
    .conteo small { display: block; color: var(--tinta-suave); }
    .btn { justify-self: start; text-decoration: none; }
  `,
})
export class CodigosQrPage {
  readonly slug = input.required<string>();

  private readonly api = inject(AdminApi);
  private readonly http = inject(HttpClient);
  protected readonly mensaje = mensajeDeError;
  protected readonly negocio = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.negocio(params) });
  protected readonly n = computed(() => (this.negocio.hasValue() ? this.negocio.value() : undefined));
  protected readonly escaneos = rxResource({
    params: () => this.slug(),
    stream: ({ params }) => this.http.get<Record<DestinoQr, Conteo>>(`${environment.apiUrl}/admin/qr/${params}`),
  });

  protected readonly codigos = computed(() => {
    const n = this.n();
    if (!n) return [];
    const cita = n.modoPedido === 'CITA';
    const conteos = this.escaneos.hasValue() ? this.escaneos.value() : undefined;
    return ([
      { destino: 'agendar', titulo: cita ? 'Para agendar' : 'Para ver tu página', cartel: cita ? 'Agenda tu cita aquí' : 'Conócenos en línea', falta: false,
        explica: cita ? 'Abre tu página con los horarios libres, aunque el local esté cerrado.' : 'Abre tu página con lo que ofreces y cómo contactarte.' },
      { destino: 'resena', titulo: 'Para dejar una reseña', cartel: 'Déjanos tu reseña en Google', falta: !n.googleResenasUrl,
        explica: 'Abre Google para escribir la reseña de tu negocio.' },
    ] as const).map((q) => {
      const enlace = enlaceQr(n.slug, q.destino);
      const modulos = modulosQr(enlace);
      return { ...q, enlace, modulos, conteo: conteos?.[q.destino], ...trazoQr(modulos) };
    });
  });

  protected async descargar(q: { destino: DestinoQr; cartel: string; modulos: boolean[][] }): Promise<void> {
    const n = this.n()!;
    await document.fonts?.ready;
    const lienzo = document.createElement('canvas');
    dibujarCartel(lienzo, { negocio: n.nombre, titulo: q.cartel, nota: 'Apunta la cámara de tu celular al código', color: n.colorPrimario ?? '#2f6b4f', modulos: q.modulos });
    const a = document.createElement('a');
    a.href = lienzo.toDataURL('image/png');
    a.download = `qr-${q.destino}-${n.slug}.png`;
    a.click();
  }
}
