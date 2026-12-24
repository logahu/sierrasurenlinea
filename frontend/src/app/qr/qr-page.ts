import { Component, OnInit, inject, input } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { CatalogoService } from '../catalogo/catalogo.service';
import { VisitasService } from '../visitas';

/**
 * A donde llega quien escanea un código QR impreso: /qr/{negocio}/agendar o /qr/{negocio}/resena. Cuenta
 * el escaneo y lo lleva a la página del negocio o a escribir su reseña en Google. Como el código apunta
 * aquí, se puede cambiar el enlace de reseñas sin volver a imprimirlo.
 */
@Component({
  selector: 'app-qr-page',
  template: `<p class="abriendo" role="status">Abriendo… Si es la primera visita del día puede tardar hasta un minuto.</p>`,
  styles: `.abriendo { padding: 4rem 1rem; text-align: center; color: var(--tinta-suave); }`,
})
export class QrPage implements OnInit {
  readonly negocio = input.required<string>();
  readonly destino = input.required<string>();

  private readonly router = inject(Router);
  private readonly visitas = inject(VisitasService);
  private readonly catalogo = inject(CatalogoService);

  async ngOnInit(): Promise<void> {
    const slug = this.negocio();
    const resena = this.destino() === 'resena';
    const contado = firstValueFrom(this.visitas.registrar(`/qr/${slug}/${resena ? 'resena' : 'agendar'}`));
    if (resena) {
      try {
        const [n] = await Promise.all([firstValueFrom(this.catalogo.negocio(slug)), contado]);
        if (n.googleResenasUrl?.startsWith('https://')) {
          this.salir(n.googleResenasUrl);
          return;
        }
      } catch {
        /* no se encontró el negocio: su página lo explica */
      }
    }
    void this.router.navigate(['/', slug], { replaceUrl: true });
  }

  /** Aparte para poder probarlo. */
  protected salir(url: string): void {
    location.replace(url);
  }
}
