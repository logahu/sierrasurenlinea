import { Component, computed, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Observable } from 'rxjs';
import { AdminApi } from '../admin.api';
import { mensajeDeError } from '../autorizacion';
import { NegocioTabs } from '../negocios/negocio-tabs';
import { EscolarApi } from './escolar.api';
import { ESTILOS_ESCOLAR } from './escolar.estilos';
import { telefonoLegible } from './escolar.model';
import { PersonaEscolar, ROLES_ESCOLARES, RolEscolar, textoAsignacion } from './personal.model';
import { Dialogo } from '../../compartido/dialogo';

/**
 * Personal de la escuela: maestros (pasan lista y califican sus grupos) y caja (cobra). Entran al
 * panel con su teléfono y la contraseña que se les da aquí.
 */
@Component({
  selector: 'app-personal-page',
  imports: [NegocioTabs],
  template: `
    <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="escolar-personal" />
    <header class="escolar-cabeza">
      <h2 class="subtitulo">Maestros y caja</h2>
      <p class="guia">Entran a sierrasurenlinea.com.mx/admin con su teléfono y su contraseña. El maestro solo ve sus grupos; caja solo cobra.</p>
    </header>
    @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
    @if (aviso(); as a) { <p class="exito" role="status">{{ a }}</p> }

    <section class="ficha" aria-labelledby="t-personal">
      <h3 id="t-personal">Quién entra y qué ve</h3>
      <ul class="lista personas">
        @for (p of personas.value() ?? []; track p.id) {
          <li [class.apagado]="!p.activo">
            <div class="quien">
              <div class="nombre"><strong>{{ p.nombre }}</strong> <span class="chip-escolar" [class.bien]="p.rol === 'MAESTRO'" [class.oro]="p.rol !== 'MAESTRO'">{{ p.rol === 'MAESTRO' ? 'Maestro' : 'Caja' }}</span>
                @if (!p.activo) { <span class="chip-escolar">Sin acceso</span> }</div>
              <small>{{ telefono(p.telefono) }}</small>
              @if (p.rol === 'MAESTRO') {
                <div class="asignaciones">
                  @for (a of p.asignaciones; track a.id) {
                    <span class="chip-escolar">{{ texto(a) }}
                      <button type="button" class="quitar" [attr.aria-label]="'Quitar ' + texto(a)" [disabled]="ocupado()" (click)="quitar(p, a.id)">×</button></span>
                  } @empty {
                    <small class="alerta-texto">Sin grupos: no podrá pasar lista ni calificar.</small>
                  }
                </div>
                @if (asignando() === p.id) {
                  <form class="formulario" (submit)="$event.preventDefault(); asignar(p)">
                    <label>Grupo
                      <select [value]="grupoNuevo() ?? ''" (change)="grupoNuevo.set(+$any($event.target).value || null); materiaNueva.set(null)">
                        <option value="">Elige…</option>
                        @for (g of grupos.value() ?? []; track g.grupoId) { <option [value]="g.grupoId">{{ g.grupo }}</option> }
                      </select>
                    </label>
                    <label>Materia
                      <select [value]="materiaNueva() ?? ''" (change)="materiaNueva.set(+$any($event.target).value || null)" [disabled]="!grupoNuevo()">
                        <option value="">Todas (titular del grupo)</option>
                        @for (m of materiasDelGrupo(); track m.id) { <option [value]="m.id">{{ m.nombre }}</option> }
                      </select>
                    </label>
                    <div class="acciones">
                      <button type="button" class="btn" (click)="asignando.set(null)">Cancelar</button>
                      <button type="submit" class="btn primario" [disabled]="ocupado() || !grupoNuevo()">Asignar</button>
                    </div>
                  </form>
                }
              }
            </div>
            <span class="acciones-fila">
              @if (p.rol === 'MAESTRO' && asignando() !== p.id) {
                <button type="button" class="btn" [disabled]="ocupado()" (click)="asignando.set(p.id); grupoNuevo.set(null); materiaNueva.set(null)">Asignar grupo</button>
              }
              <button type="button" class="btn" [disabled]="ocupado()" (click)="contrasena(p)">Contraseña</button>
              <button type="button" class="btn" [disabled]="ocupado()" (click)="acceso(p)">{{ p.activo ? 'Quitar acceso' : 'Dar acceso' }}</button>
            </span>
          </li>
        } @empty {
          <li class="ayuda">Aún no hay personal. Da de alta a los maestros y a quien cobra.</li>
        }
      </ul>
    </section>

    <section class="ficha" aria-labelledby="t-nueva">
      <h3 id="t-nueva">Dar de alta</h3>
      <form class="formulario" (submit)="$event.preventDefault(); crear()" novalidate>
        <label>Nombre <input maxlength="100" [value]="nombre()" (input)="nombre.set($any($event.target).value)" /></label>
        <label>Teléfono (con él entra) <input type="tel" inputmode="tel" maxlength="15" [value]="tel()" (input)="tel.set($any($event.target).value)" placeholder="951 123 4567" /></label>
        <label>Puesto
          <select [value]="rol()" (change)="rol.set($any($event.target).value)">
            @for (r of roles; track r.clave) { <option [value]="r.clave">{{ r.nombre }}</option> }
          </select>
        </label>
        <label>Contraseña <small>(10 caracteres o más)</small> <input type="text" autocomplete="new-password" [value]="clave()" (input)="clave.set($any($event.target).value)" /></label>
        <p class="ayuda ancho">{{ ayudaRol() }} Dale la contraseña en persona; podrá cambiarla en «Mi perfil».</p>
        <div class="acciones"><button type="submit" class="btn primario" [disabled]="ocupado()">Dar de alta</button></div>
      </form>
    </section>
  `,
  styles: [ESTILOS_ESCOLAR, `
    .personas li { align-items: flex-start; }
    .quien { flex: 1 1 22rem; display: grid; gap: .35rem; }
    .nombre { display: flex; flex-wrap: wrap; align-items: center; gap: .4rem; }
    .asignaciones { display: flex; flex-wrap: wrap; gap: .35rem; }
    .quitar { border: 0; background: none; cursor: pointer; font-size: 1rem; line-height: 1; padding: 0 0 0 .3rem; color: var(--tinta-suave); }
    .alerta-texto { color: light-dark(#b02a37, #ff8a7c); }
    .acciones-fila { display: flex; flex-wrap: wrap; gap: .35rem; }
  `],
})
export class PersonalPage {
  readonly slug = input.required<string>();

  private readonly dialogo = inject(Dialogo);
  private readonly admin = inject(AdminApi);
  private readonly api = inject(EscolarApi);
  protected readonly roles = ROLES_ESCOLARES;
  protected readonly telefono = telefonoLegible;
  protected readonly texto = textoAsignacion;

  protected readonly negocio = rxResource({ params: () => this.slug(), stream: ({ params }) => this.admin.negocio(params) });
  protected readonly personas = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.personal(params) });
  protected readonly grupos = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.misGrupos(params) });

  protected readonly nombre = signal('');
  protected readonly tel = signal('');
  protected readonly rol = signal<RolEscolar>('MAESTRO');
  protected readonly clave = signal('');
  protected readonly ayudaRol = computed(() => ROLES_ESCOLARES.find((r) => r.clave === this.rol())?.ayuda ?? '');

  protected readonly asignando = signal<number | null>(null);
  protected readonly grupoNuevo = signal<number | null>(null);
  protected readonly materiaNueva = signal<number | null>(null);
  protected readonly materiasDelGrupo = computed(() =>
    (this.grupos.value() ?? []).find((g) => g.grupoId === this.grupoNuevo())?.materias.filter((m) => m.activa) ?? []);

  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly aviso = signal<string | null>(null);

  protected crear(): void {
    if (!this.nombre().trim() || !this.tel().trim() || !this.clave()) {
      this.error.set('Escribe el nombre, el teléfono y una contraseña.');
      return;
    }
    this.hacer(this.api.crearPersona(this.slug(), {
      nombre: this.nombre().trim(), telefono: this.tel().trim(), rol: this.rol(), contrasena: this.clave(),
    }), (p) => {
      this.aviso.set(`${p.nombre} ya puede entrar con su teléfono y la contraseña que le diste.`);
      this.nombre.set('');
      this.tel.set('');
      this.clave.set('');
      this.personas.reload();
      if (p.rol === 'MAESTRO') this.asignando.set(p.id);
    });
  }

  protected asignar(p: PersonaEscolar): void {
    const g = this.grupoNuevo();
    if (!g) return;
    this.hacer(this.api.asignar(this.slug(), p.id, g, this.materiaNueva()), () => {
      this.asignando.set(null);
      this.personas.reload();
    });
  }

  protected async quitar(p: PersonaEscolar, asignacion: number): Promise<void> {
    if (!(await this.dialogo.confirmar(`${p.nombre} dejará de tener ese grupo.`,
      { titulo: 'Quitar grupo', aceptar: 'Quitar', peligro: true }))) return;
    this.hacer(this.api.quitarAsignacion(this.slug(), p.id, asignacion), () => this.personas.reload());
  }

  protected async acceso(p: PersonaEscolar): Promise<void> {
    if (p.activo && !(await this.dialogo.confirmar(`${p.nombre} ya no podrá entrar al panel.`,
      { titulo: 'Quitar acceso', aceptar: 'Quitar acceso', peligro: true }))) return;
    this.hacer(this.api.editarPersona(this.slug(), p.id, { nombre: p.nombre, telefono: null, activo: !p.activo }),
      () => this.personas.reload());
  }

  protected async contrasena(p: PersonaEscolar): Promise<void> {
    const nueva = await this.dialogo.pedirTexto('Compártesela por un medio privado.', {
      titulo: `Contraseña nueva para ${p.nombre}`, etiqueta: 'Contraseña nueva', contrasena: true, obligatorio: true, aceptar: 'Cambiar contraseña' });
    if (!nueva) return;
    this.hacer(this.api.cambiarContrasena(this.slug(), p.id, nueva), () => this.aviso.set(`Contraseña de ${p.nombre} cambiada.`));
  }

  private hacer<T>(op: Observable<T>, despues: (r: T) => void): void {
    this.error.set(null);
    this.aviso.set(null);
    this.ocupado.set(true);
    op.subscribe({
      next: (r) => { this.ocupado.set(false); despues(r); },
      error: (e) => { this.error.set(mensajeDeError(e)); this.ocupado.set(false); },
    });
  }
}
