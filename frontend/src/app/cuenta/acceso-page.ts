import { Component, OnInit, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { mensajeDeError } from '../admin/autorizacion';
import { ClienteSesionService } from './cliente-sesion';

/**
 * /cuenta/acceso/:token — el enlace de un solo uso que manda la recepcionista por WhatsApp.
 * Inicia la sesión sin contraseña y lleva al historial de citas y pedidos.
 */
@Component({
  selector: 'app-acceso-page',
  imports: [RouterLink],
  styleUrl: './cuenta.scss',
  template: `
    <section class="tarjeta-cuenta">
      <h1>Entrar con tu enlace</h1>
      @if (error(); as e) {
        <p class="error" role="alert">{{ e }}</p>
        <p class="intro">También puedes <a routerLink="/cuenta/entrar">iniciar sesión</a> con tu teléfono y contraseña.</p>
      } @else {
        <p class="intro" role="status">Un momento, estamos abriendo tu cuenta…</p>
      }
    </section>
  `,
})
export class AccesoPage implements OnInit {
  /** Token del enlace (ruta /cuenta/acceso/:token). */
  readonly token = input<string>();

  private readonly sesion = inject(ClienteSesionService);
  private readonly router = inject(Router);
  protected readonly error = signal<string | null>(null);

  ngOnInit(): void {
    const token = this.token() ?? '';
    if (!token) {
      this.error.set('El enlace está incompleto. Pídele otro a la recepcionista por WhatsApp.');
      return;
    }
    this.sesion.entrarConEnlace(token).subscribe({
      next: () => void this.router.navigateByUrl('/cuenta/historial', { replaceUrl: true }),
      error: (e) => this.error.set(mensajeDeError(e)),
    });
  }
}
