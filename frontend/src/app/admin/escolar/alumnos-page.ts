import { Component, computed, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { AdminApi } from '../admin.api';
import { mensajeDeError } from '../autorizacion';
import { NegocioTabs } from '../negocios/negocio-tabs';
import { EscolarApi } from './escolar.api';
import { ESTILOS_ESCOLAR } from './escolar.estilos';
import { PLANTILLA_CSV, ResultadoImportacion, pesos, resumenImportacion, valorSiHay } from './escolar.model';

/**
 * Alumnos de la escuela: búsqueda por nombre o CURP, lista por grupo, alta de uno en uno e
 * importación de muchos desde un CSV (con vista previa antes de guardar).
 */
@Component({
  selector: 'app-alumnos-page',
  imports: [NegocioTabs, RouterLink],
  template: `
    @if (!personal()) { <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="escolar-alumnos" /> }

    <header class="escolar-cabeza">
      <h2 class="subtitulo">{{ personal() ? 'Caja' : 'Alumnos' }}</h2>
      <p class="guia">{{ personal() ? 'Busca al alumno por su nombre o su CURP para ver lo que debe y cobrar.'
        : 'Toca un nombre para abrir su expediente, ver su cuenta o invitar a la familia al portal.' }}</p>
    </header>

    <form class="filtros" role="search" (submit)="$event.preventDefault(); buscar()">
      <label class="busca">Nombre o CURP
        <input type="search" [value]="texto()" (input)="texto.set($any($event.target).value); texto() || buscar()" placeholder="Ana Pérez" />
      </label>
      @if (!personal()) {
        <label>Grupo
          <select [value]="grupo() ?? ''" (change)="grupo.set(+$any($event.target).value || null); buscar()">
            <option value="">Todos los grupos</option>
            @for (g of grupos.value() ?? []; track g.id) { <option [value]="g.id">{{ g.etiqueta }} ({{ g.inscritos }})</option> }
          </select>
        </label>
      }
      <button type="submit" class="btn primario">Buscar</button>
    </form>
    @if (alumnos.error(); as e) { <p class="error" role="alert">{{ mensaje(e) }}</p> }
    <section class="ficha" aria-label="Lista de alumnos">
      <table class="tabla-escolar apila">
        <thead><tr><th>Alumno</th><th>Grupo</th><th>Tutor</th>@if (!personal()) { <th>Portal</th> }<th class="num">Saldo</th></tr></thead>
        <tbody>
          @for (a of lista(); track a.id) {
            <tr [class.cerrado]="a.estado !== 'ACTIVO'">
              <td><a [routerLink]="[a.id]">{{ a.nombreCompleto }}</a>
                @if (a.estado !== 'ACTIVO') { <span class="chip-escolar">{{ a.estado === 'BAJA' ? 'Baja' : 'Egresado' }}</span> }
                <small>{{ a.curp }}</small></td>
              <td data-l="Grupo">{{ a.grupo ?? 'Sin grupo' }}</td>
              <td data-l="Tutor">{{ a.tutor ?? 'Sin tutor' }}</td>
              @if (!personal()) {
                <td data-l="Portal"><span class="chip-escolar" [class.bien]="a.portal === 'LIGADO'" [class.oro]="a.portal === 'INVITADO'">{{
                  a.portal === 'LIGADO' ? 'En el portal' : a.portal === 'INVITADO' ? 'Invitado' : 'Sin invitar' }}</span></td>
              }
              <td class="num" data-l="Saldo"><strong [class.rojo]="a.saldoVencido > 0">{{ pesos(a.saldo) }}</strong>
                @if (a.saldoVencido > 0) { <small>{{ a.saldoVencido === a.saldo ? 'vencido' : pesos(a.saldoVencido) + ' vencido' }}</small> }</td>
            </tr>
          } @empty {
            <tr><td colspan="5" class="ayuda">{{ alumnos.isLoading() ? 'Cargando…' : 'No hay alumnos con ese filtro.' }}</td></tr>
          }
        </tbody>
      </table>
    </section>

    @if (!personal()) {
    <div class="dos">
    <section class="ficha" id="nuevo" aria-labelledby="t-alta">
      <h3 id="t-alta">Nuevo alumno</h3>
      <form class="formulario" (submit)="$event.preventDefault(); crear()" novalidate>
        <label>Nombre(s) <input maxlength="60" [value]="nombre()" (input)="nombre.set($any($event.target).value)" /></label>
        <label>Apellido paterno <input maxlength="40" [value]="paterno()" (input)="paterno.set($any($event.target).value)" /></label>
        <label>Apellido materno <input maxlength="40" [value]="materno()" (input)="materno.set($any($event.target).value)" /></label>
        <label>CURP <input maxlength="18" autocapitalize="characters" [value]="curp()" (input)="curp.set($any($event.target).value.toUpperCase())" /></label>
        @if (errorAlta(); as e) { <p class="error ancho" role="alert">{{ e }}</p> }
        <div class="acciones">
          <span class="ayuda">La fecha de nacimiento se toma de la CURP. Tutores y grupo se agregan en su expediente.</span>
          <button type="submit" class="btn primario" [disabled]="ocupado()">Dar de alta</button>
        </div>
      </form>
    </section>

    <section class="ficha" aria-labelledby="t-importar">
      <h3 id="t-importar">Importar desde Excel</h3>
      <p class="ayuda">En Excel: Archivo → Guardar como → CSV. Las columnas obligatorias son nombre, apellido_paterno y curp; nivel, grado y grupo
        inscriben al alumno en el ciclo actual. <a [href]="plantilla" download="plantilla-alumnos.csv">Descargar plantilla</a></p>
      <label>Archivo CSV
        <input type="file" accept=".csv,text/csv" (change)="elegirArchivo($any($event.target).files?.[0])" />
      </label>
      @if (resultado(); as r) {
        <p [class]="r.aplicado ? 'exito' : r.errores.length ? 'error' : 'aviso'" role="status">{{ resumen(r) }}</p>
        @if (r.errores.length) {
          <ul class="lista">
            @for (e of r.errores; track e.renglon) { <li><span><strong>Renglón {{ e.renglon }}:</strong> {{ e.mensaje }}</span></li> }
          </ul>
        }
        @if (!r.aplicado && r.nuevos > 0) {
          <div class="acciones"><button type="button" class="btn" [class.primario]="!r.errores.length" [disabled]="ocupado()" (click)="importar(true, r.errores.length > 0)">
            {{ r.errores.length ? (r.nuevos === 1 ? 'Guardar solo el correcto' : 'Guardar solo los ' + r.nuevos + ' correctos')
               : r.nuevos === 1 ? 'Guardar 1 alumno' : 'Guardar ' + r.nuevos + ' alumnos' }}</button></div>
        }
      }
      @if (errorImportar(); as e) { <p class="error" role="alert">{{ e }}</p> }
    </section>
    </div>
    }
  `,
  styles: [ESTILOS_ESCOLAR],
})
export class AlumnosPage {
  readonly slug = input.required<string>();
  /** Pantalla de caja (/admin/escuela/…/caja): solo buscar; sin alta, importación ni menú del negocio. */
  readonly personal = input(false);

  private readonly admin = inject(AdminApi);
  private readonly api = inject(EscolarApi);
  private readonly router = inject(Router);
  protected readonly mensaje = mensajeDeError;
  protected readonly resumen = resumenImportacion;
  protected readonly plantilla = 'data:text/csv;charset=utf-8,' + encodeURIComponent('﻿' + PLANTILLA_CSV);

  protected readonly negocio = rxResource({
    params: () => (this.personal() ? undefined : this.slug()),
    stream: ({ params }) => this.admin.negocio(params),
  });
  protected readonly grupos = rxResource({
    params: () => (this.personal() ? undefined : this.slug()),
    stream: ({ params }) => this.api.grupos(params),
  });

  protected readonly texto = signal('');
  protected readonly grupo = signal<number | null>(null);
  /** El filtro con el que se buscó (cambia al buscar, no al teclear). */
  private readonly filtro = signal<{ q: string; grupo: number | null }>({ q: '', grupo: null });
  protected readonly alumnos = rxResource({
    params: () => ({ slug: this.slug(), ...this.filtro() }),
    stream: ({ params }) => this.api.alumnos(params.slug, params),
  });

  protected readonly lista = computed(() => valorSiHay(this.alumnos) ?? []);
  protected readonly pesos = pesos;

  protected readonly nombre = signal('');
  protected readonly paterno = signal('');
  protected readonly materno = signal('');
  protected readonly curp = signal('');
  protected readonly errorAlta = signal<string | null>(null);

  private csv = '';
  protected readonly resultado = signal<ResultadoImportacion | null>(null);
  protected readonly errorImportar = signal<string | null>(null);
  protected readonly ocupado = signal(false);

  protected buscar(): void {
    this.filtro.set({ q: this.texto(), grupo: this.grupo() });
  }

  protected crear(): void {
    if (!this.nombre().trim() || !this.paterno().trim() || this.curp().trim().length !== 18) {
      this.errorAlta.set('Escribe nombre, apellido paterno y la CURP completa (18 caracteres).');
      return;
    }
    this.errorAlta.set(null);
    this.ocupado.set(true);
    this.api.crearAlumno(this.slug(), {
      nombre: this.nombre().trim(), apellidoPaterno: this.paterno().trim(), apellidoMaterno: this.materno().trim() || null,
      curp: this.curp().trim(), fechaNacimiento: null,
    }).subscribe({
      next: (a) => {
        this.ocupado.set(false);
        this.router.navigate(['/admin/negocios', this.slug(), 'escolar', 'alumnos', a.id]);
      },
      error: (e) => {
        this.errorAlta.set(mensajeDeError(e));
        this.ocupado.set(false);
      },
    });
  }

  protected async elegirArchivo(archivo: File | undefined): Promise<void> {
    this.resultado.set(null);
    this.errorImportar.set(null);
    if (!archivo) return;
    if (archivo.size > 2_000_000) {
      this.errorImportar.set('El archivo es muy grande: sube a lo más 2,000 alumnos por archivo.');
      return;
    }
    this.csv = await archivo.text();
    this.importar(false);
  }

  /** Sin confirmar = vista previa. */
  protected importar(confirmar: boolean, soloCorrectos = false): void {
    this.ocupado.set(true);
    this.api.importar(this.slug(), this.csv, confirmar, soloCorrectos).subscribe({
      next: (r) => {
        this.resultado.set(r);
        this.ocupado.set(false);
        if (r.aplicado) {
          this.grupos.reload();
          this.alumnos.reload();
        }
      },
      error: (e) => {
        this.errorImportar.set(mensajeDeError(e));
        this.ocupado.set(false);
      },
    });
  }
}
