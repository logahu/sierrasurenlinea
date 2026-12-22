import { ChangeDetectionStrategy, Component, ElementRef, effect, inject, signal, viewChild } from '@angular/core';
import { Dialogo, PeticionDialogo } from './dialogo';
import { VerContrasena } from './ver-contrasena';

const TITULOS: Record<PeticionDialogo['tipo'], string> = {
  confirmar: 'Confirma, por favor',
  avisar: 'Aviso',
  texto: 'Escribe',
};

/** Dibuja los diálogos que pide el servicio Dialogo. Va una sola vez, en app.html. */
@Component({
  selector: 'app-dialogo',
  imports: [VerContrasena],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dialog #caja class="dialogo" [class.peligro]="p()?.opciones?.peligro"
            aria-labelledby="dialogo-titulo" aria-describedby="dialogo-mensaje"
            (cancel)="alCancelar($event)" (click)="alClic($event)">
      @if (p(); as p) {
        <form (submit)="aceptar($event)">
          <div class="cabeza">
            <span class="icono" aria-hidden="true">{{ p.opciones.peligro ? '!' : p.tipo === 'avisar' ? 'i' : p.tipo === 'texto' ? '✎' : '?' }}</span>
            <h2 id="dialogo-titulo">{{ p.opciones.titulo || titulos[p.tipo] }}</h2>
          </div>
          <p id="dialogo-mensaje" class="mensaje">{{ p.mensaje }}</p>

          @if (p.tipo === 'texto') {
            <label class="campo">
              @if (p.opciones.etiqueta) { <span>{{ p.opciones.etiqueta }}</span> }
              @if (p.opciones.multilinea) {
                <textarea #entrada rows="3" [value]="texto()" [attr.maxlength]="p.opciones.maximo ?? 300"
                          [placeholder]="p.opciones.placeholder ?? ''"
                          (input)="texto.set($any($event.target).value)"></textarea>
              } @else if (p.opciones.contrasena) {
                <input #entrada type="password" verContrasena autocomplete="new-password" [value]="texto()"
                       [attr.maxlength]="p.opciones.maximo ?? 100" [placeholder]="p.opciones.placeholder ?? ''"
                       (input)="texto.set($any($event.target).value)" />
              } @else {
                <input #entrada type="text" [value]="texto()" [attr.maxlength]="p.opciones.maximo ?? 300"
                       [placeholder]="p.opciones.placeholder ?? ''" (input)="texto.set($any($event.target).value)" />
              }
            </label>
          }

          <div class="botones">
            @if (p.tipo !== 'avisar') {
              <button type="button" class="btn secundario" (click)="cancelar()">{{ p.opciones.cancelar || 'Cancelar' }}</button>
            }
            <button #principal type="submit" class="btn principal"
                    [disabled]="p.tipo === 'texto' && p.opciones.obligatorio && !texto().trim()">
              {{ p.opciones.aceptar || (p.tipo === 'avisar' ? 'Entendido' : 'Aceptar') }}
            </button>
          </div>
        </form>
      }
    </dialog>
  `,
  styles: `
    .dialogo {
      width: min(28rem, calc(100% - 2rem));
      padding: 0;
      border: 1px solid var(--linea);
      border-radius: 1.25rem;
      background: var(--superficie);
      color: var(--tinta);
      font-family: var(--font-body);
      box-shadow: 0 1.5rem 3rem rgba(42, 31, 26, .28);
    }
    .dialogo[open] { animation: entrar .16s ease-out; }
    .dialogo::backdrop { background: rgba(42, 31, 26, .45); backdrop-filter: blur(2px); }
    form { padding: 1.4rem 1.4rem 1.2rem; display: grid; gap: .9rem; }
    .cabeza { display: flex; align-items: center; gap: .7rem; }
    .icono {
      flex: none; width: 2.2rem; height: 2.2rem; border-radius: 50%;
      display: grid; place-items: center; font-weight: 800; font-size: 1.05rem;
      background: color-mix(in srgb, var(--follaje) 14%, transparent); color: var(--follaje);
    }
    .peligro .icono { background: color-mix(in srgb, #c92a3a 14%, transparent); color: #c92a3a; }
    h2 { margin: 0; font-family: var(--font-display); font-size: 1.2rem; line-height: 1.25; }
    .mensaje { margin: 0; line-height: 1.5; color: var(--tinta-suave); white-space: pre-line; }
    .campo { display: grid; gap: .35rem; font-size: .9rem; }
    .campo input, .campo textarea {
      width: 100%; box-sizing: border-box; padding: .65rem .8rem; font: inherit; color: var(--tinta);
      background: var(--fondo); border: 1px solid var(--linea); border-radius: .7rem;
    }
    .campo textarea { resize: vertical; min-height: 4.5rem; }
    .campo input:focus, .campo textarea:focus { outline: 2px solid var(--follaje); outline-offset: 1px; }
    .botones { display: flex; justify-content: flex-end; gap: .6rem; flex-wrap: wrap; margin-top: .2rem; }
    .btn.principal { background: var(--follaje); color: #fff; min-width: 7rem; }
    .peligro .btn.principal { background: #c92a3a; }
    .btn:disabled { opacity: .5; cursor: default; filter: none; }
    .btn:focus-visible { outline: 3px solid color-mix(in srgb, var(--follaje) 40%, transparent); outline-offset: 2px; }
    .peligro .btn.principal:focus-visible { outline-color: color-mix(in srgb, #c92a3a 40%, transparent); }
    @keyframes entrar { from { opacity: 0; transform: translateY(.5rem) scale(.98); } }
    /* En celular: hoja pegada abajo, botones a lo ancho y fáciles de tocar. */
    @media (max-width: 30rem) {
      .dialogo { width: 100%; max-width: 100%; margin: auto 0 0; border-radius: 1.25rem 1.25rem 0 0; border-bottom: 0; }
      .botones { flex-direction: column-reverse; }
      .botones .btn { width: 100%; padding: .85rem 1rem; }
    }
    @media (prefers-reduced-motion: reduce) { .dialogo[open] { animation: none; } }
  `,
})
export class DialogoSitio {
  private readonly dialogo = inject(Dialogo);
  private readonly caja = viewChild.required<ElementRef<HTMLDialogElement>>('caja');
  private readonly entrada = viewChild<ElementRef<HTMLInputElement | HTMLTextAreaElement>>('entrada');
  private readonly principal = viewChild<ElementRef<HTMLButtonElement>>('principal');

  protected readonly p = this.dialogo.actual;
  protected readonly texto = signal('');
  protected readonly titulos = TITULOS;

  constructor() {
    effect(() => {
      const p = this.p();
      const caja = this.caja().nativeElement;
      if (!p) {
        if (caja.open) caja.close();
        return;
      }
      this.texto.set(p.opciones.valor ?? '');
      if (!caja.open) {
        if (typeof caja.showModal === 'function') caja.showModal();
        else caja.setAttribute('open', '');
      }
      // Después de pintar: foco en el campo (texto) o en el botón principal.
      setTimeout(() => {
        const campo = this.entrada()?.nativeElement;
        if (campo) {
          campo.focus();
          if ('select' in campo) campo.select();
        } else {
          this.principal()?.nativeElement.focus();
        }
      });
    });
  }

  protected aceptar(e: Event): void {
    e.preventDefault();
    const p = this.p();
    if (!p) return;
    if (p.tipo === 'texto') {
      if (p.opciones.obligatorio && !this.texto().trim()) return;
      this.dialogo.responder(this.texto());
    } else {
      this.dialogo.responder(true);
    }
  }

  protected cancelar(): void {
    const p = this.p();
    if (!p) return;
    this.dialogo.responder(p.tipo === 'confirmar' ? false : null);
  }

  /** Esc: lo cerramos nosotros para responder la promesa. */
  protected alCancelar(e: Event): void {
    e.preventDefault();
    this.cancelar();
  }

  /** Clic en el fondo oscuro (fuera de la caja): igual que Cancelar. */
  protected alClic(e: MouseEvent): void {
    if (e.target === this.caja().nativeElement) this.cancelar();
  }
}
