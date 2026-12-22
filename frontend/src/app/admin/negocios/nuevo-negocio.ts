import { Component, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { CatalogoService } from '../../catalogo/catalogo.service';
import { AdminApi } from '../admin.api';
import { AltaNegocio, FormaAtencion, Modulo } from '../admin.model';
import { FORMAS_DE_ATENCION, formaDelGiro } from './formas-de-atencion';
import { mensajeDeError } from '../autorizacion';
import { whatsappValido } from './editar-negocio';
import { VerContrasena } from '../../compartido/ver-contrasena';

/** Dirección sugerida a partir del nombre (la misma regla que usa el servidor). */
export function direccionDe(nombre: string): string {
  let s = nombre
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '');
  if (s.length > 60) s = s.slice(0, 60).replace(/-+$/, '');
  return s.length < 3 ? '' : s;
}

/** Si la dirección escrita a mano tiene el formato que acepta el servidor. */
export function direccionValida(slug: string): boolean {
  return /^[a-z0-9]+(-[a-z0-9]+)*$/.test(slug) && slug.length >= 3 && slug.length <= 60;
}

export const MODULOS: { clave: Modulo; nombre: string; ayuda: string }[] = [
  { clave: 'agenda', nombre: 'Agenda de citas', ayuda: 'Sus clientes apartan cita en horarios libres (estéticas, consultorios…).' },
  { clave: 'whatsapp', nombre: 'Recepcionista de WhatsApp', ayuda: 'Una IA contesta su WhatsApp Business y aparta citas.' },
  { clave: 'taxis', nombre: 'Sitio de taxis', ayuda: 'Viajes, choferes y unidades del sitio.' },
  { clave: 'escolar', nombre: 'Control escolar', ayuda: 'Alumnos, grupos, colegiaturas y pagos de una escuela particular.' },
];

/** El módulo que trae el giro: al elegirlo se marca solo (se puede quitar). */
export function moduloDelGiro(giro: string): Modulo | null {
  return giro === 'educacion' ? 'escolar' : null;
}

/** Alta de un negocio (solo el administrador). Nace «en pruebas»; el encargado es opcional. */
@Component({
  selector: 'app-nuevo-negocio',
  imports: [ReactiveFormsModule, RouterLink, VerContrasena],
  template: `
    <header class="panel-titulo">
      <p class="ayuda"><a routerLink="/admin/negocios">← Mis negocios</a></p>
      <h1>Nuevo negocio</h1>
      <p class="ayuda">
        Nace <strong>en pruebas</strong>: solo lo ven los clientes probadores mientras le cargas catálogo y fotos.
        Cuando esté listo, lo pasas a Público desde su resumen.
      </p>
    </header>

    <form class="ficha" [formGroup]="form" (ngSubmit)="crear()" novalidate>
      <fieldset>
        <legend>El negocio</legend>
        <label>
          Nombre
          <input formControlName="nombre" maxlength="80" autocomplete="off" placeholder="Consultorio Dental Sonrisa" />
        </label>
        <label>
          Dirección en el sitio
          <span class="direccion">
            <span class="prefijo" aria-hidden="true">sierrasurenlinea.com.mx/</span>
            <input formControlName="slug" maxlength="60" autocomplete="off" spellcheck="false" (input)="slugTocado.set(true)" />
          </span>
          <small>Se arma sola con el nombre; cámbiala si quieres otra (minúsculas, números y guiones).</small>
        </label>
        <label>
          Giro
          <select formControlName="giro">
            <option value="" disabled>Elige su calle en la portada…</option>
            @for (g of giros.value() ?? []; track g.slug) { <option [value]="g.slug">{{ g.nombre }}</option> }
          </select>
          <small>¿No está el que buscas? Agrégalo en <a routerLink="/admin/giros">Giros</a>.</small>
        </label>
        <fieldset class="formas">
          <legend>¿Cómo lo contactan sus clientes?</legend>
          <small>Decide cómo se ve y funciona su página. Puedes cambiarlo después en su configuración.</small>
          @for (f of formas; track f.clave) {
            <label class="forma">
              <input type="radio" name="forma" [value]="f.clave" [checked]="form.controls.forma.value === f.clave"
                     (change)="form.controls.forma.setValue(f.clave)" />
              <span><strong>{{ f.nombre }}</strong><small>{{ f.ayuda }} <em>Ej.: {{ f.ejemplos }}.</em></small></span>
            </label>
          }
        </fieldset>
        <label>
          WhatsApp
          <input formControlName="whatsapp" inputmode="tel" autocomplete="off" placeholder="951 123 4567" />
          <small>10 dígitos. Ahí llegan sus pedidos.</small>
        </label>
        <label class="campo-color">
          Color
          <input type="color" formControlName="colorPrimario" />
        </label>
      </fieldset>

      <fieldset>
        <legend>Módulos</legend>
        <p class="ayuda">Lo que contrató. Puedes prenderlos o apagarlos después desde su resumen.</p>
        @for (m of modulos; track m.clave) {
          <label class="modulo">
            <input type="checkbox" [checked]="elegido(m.clave)"
                   (change)="alternar(m.clave, $any($event.target).checked)" />
            <span><strong>{{ m.nombre }}</strong><small>{{ m.ayuda }}</small></span>
          </label>
        }
      </fieldset>

      <fieldset formGroupName="encargado">
        <legend>Encargado <span class="opcional">(opcional)</span></legend>
        <p class="ayuda">Quien administra el negocio. Si lo dejas vacío, lo das de alta después en Usuarios.</p>
        <label>
          Nombre
          <input formControlName="nombre" maxlength="80" autocomplete="off" />
        </label>
        <label>
          Teléfono
          <input formControlName="telefono" inputmode="tel" autocomplete="off" />
          <small>10 dígitos. Con él entra al panel.</small>
        </label>
        <label>
          <span>Correo <span class="opcional">(opcional)</span></span>
          <input formControlName="correo" type="email" autocomplete="off" />
        </label>
        <label>
          Contraseña
          <input formControlName="contrasena" type="password" verContrasena autocomplete="new-password" />
          <small>Al menos 10 caracteres. Compártesela por un medio privado.</small>
        </label>
      </fieldset>

      @if (error()) {
        <p class="error" role="alert">{{ error() }}</p>
      }
      <div class="acciones barra-guardar">
        <button class="btn primario grande" type="submit" [disabled]="guardando()">
          {{ guardando() ? 'Dando de alta…' : 'Dar de alta' }}
        </button>
        <a class="btn secundario" routerLink="/admin/negocios">Cancelar</a>
      </div>
    </form>
  `,
  styles: `
    .direccion { display: flex; align-items: stretch; }
    .prefijo {
      display: flex; align-items: center; padding: 0 .5rem; border: 1px solid var(--linea); border-right: 0;
      border-radius: .5rem 0 0 .5rem; background: var(--fondo-suave, #f4f1ea); color: var(--tinta-suave); font-size: .9rem;
      white-space: nowrap;
    }
    .direccion input { flex: 1; min-width: 0; border-radius: 0 .5rem .5rem 0; }
    .campo-color input { width: 4rem; height: 2.5rem; padding: .15rem; }
    .modulo { display: flex; flex-direction: row; align-items: flex-start; gap: .6rem; cursor: pointer; }
    .modulo input { margin-top: .2rem; width: 1.1rem; height: 1.1rem; }
    .modulo span { display: grid; gap: .1rem; }
    .formas { border: 0; padding: 0; margin: 0; display: grid; gap: .45rem; grid-column: 1 / -1; }
    .formas legend { font-weight: 600; margin-bottom: .2rem; }
    .forma { display: flex; flex-direction: row; align-items: flex-start; gap: .6rem; cursor: pointer; padding: .5rem .7rem;
             border: 1px solid var(--linea); border-radius: .7rem; }
    .forma:has(input:checked) { border-color: var(--follaje); background: color-mix(in srgb, var(--follaje) 8%, var(--superficie)); }
    .forma input { margin-top: .2rem; width: 1.1rem; height: 1.1rem; }
    .forma span { display: grid; gap: .1rem; }
    .forma small { color: var(--tinta-suave); }
  `,
})
export class NuevoNegocio {
  private readonly api = inject(AdminApi);
  private readonly router = inject(Router);
  private readonly catalogo = inject(CatalogoService);
  protected readonly giros = rxResource({ stream: () => this.catalogo.giros() });
  protected readonly formas = FORMAS_DE_ATENCION;
  protected readonly modulos = MODULOS;

  protected readonly form = inject(FormBuilder).nonNullable.group({
    nombre: ['', [Validators.required, Validators.maxLength(80)]],
    slug: [''],
    giro: ['', Validators.required],
    forma: ['COMPRA' as FormaAtencion],
    whatsapp: ['', Validators.required],
    colorPrimario: ['#2f6b4f'],
    encargado: inject(FormBuilder).nonNullable.group({ nombre: [''], telefono: [''], correo: [''], contrasena: [''] }),
  });

  /** Si ya escribió la dirección a mano (entonces el nombre deja de cambiarla). */
  protected readonly slugTocado = signal(false);
  private readonly elegidos = signal<Set<Modulo>>(new Set());
  protected readonly guardando = signal(false);
  protected readonly error = signal<string | null>(null);

  constructor() {
    this.form.controls.nombre.valueChanges.subscribe((n) => {
      if (!this.slugTocado()) this.form.controls.slug.setValue(direccionDe(n), { emitEvent: false });
    });
    this.form.controls.giro.valueChanges.subscribe((g) => {
      const modulo = moduloDelGiro(g);
      if (modulo) this.alternar(modulo, true);
      const forma = formaDelGiro(g);
      if (forma) this.form.controls.forma.setValue(forma);
    });
  }

  protected elegido(m: Modulo): boolean {
    return this.elegidos().has(m);
  }

  protected alternar(m: Modulo, activo: boolean): void {
    const s = new Set(this.elegidos());
    if (activo) s.add(m);
    else s.delete(m);
    this.elegidos.set(s);
  }

  protected crear(): void {
    this.error.set(null);
    const v = this.form.getRawValue();
    const slug = v.slug.trim();
    if (!v.nombre.trim()) return this.error.set('Escribe el nombre del negocio.');
    if (slug && !direccionValida(slug)) {
      return this.error.set('La dirección va en minúsculas, con letras, números y guiones (de 3 a 60 caracteres).');
    }
    if (!v.giro) return this.error.set('Elige el giro del negocio.');
    if (!whatsappValido(v.whatsapp)) return this.error.set('El WhatsApp debe tener 10 dígitos.');
    const e = v.encargado;
    const conEncargado = !!(e.nombre.trim() || e.telefono.trim() || e.contrasena);
    if (conEncargado && (!e.nombre.trim() || !e.telefono.trim() || e.contrasena.length < 10)) {
      return this.error.set('Para dar de alta al encargado faltan su nombre, su teléfono o una contraseña de al menos 10 caracteres.');
    }
    const modulos = MODULOS.map((m) => m.clave).filter((m) => this.elegido(m));
    const datos: AltaNegocio = {
      nombre: v.nombre.trim(),
      slug: slug || null,
      giro: v.giro,
      forma: v.forma,
      whatsapp: v.whatsapp,
      colorPrimario: v.colorPrimario,
      modulos,
      encargado: conEncargado
        ? { nombre: e.nombre.trim(), telefono: e.telefono.trim(), correo: e.correo.trim() || null, contrasena: e.contrasena }
        : null,
    };
    this.guardando.set(true);
    this.api.crearNegocio(datos).subscribe({
      next: (n) => void this.router.navigate(['/admin/negocios', n.slug]),
      error: (err) => {
        this.guardando.set(false);
        this.error.set(mensajeDeError(err));
      },
    });
  }
}
