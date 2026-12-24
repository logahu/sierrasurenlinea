import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { NEVER, of, throwError } from 'rxjs';
import { CatalogoService } from '../catalogo/catalogo.service';
import { VisitasService } from '../visitas';
import { QrPage } from './qr-page';

describe('Código QR escaneado', () => {
  async function abrir(destino: string, negocio: () => unknown, registrar = vi.fn(() => of(1) as never)) {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), { provide: VisitasService, useValue: { registrar } }, { provide: CatalogoService, useValue: { negocio } }],
    });
    const ir = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const f = TestBed.createComponent(QrPage);
    const salir = vi.spyOn(f.componentInstance as unknown as { salir(u: string): void }, 'salir').mockImplementation(() => undefined);
    f.componentRef.setInput('negocio', 'salon');
    f.componentRef.setInput('destino', destino);
    f.detectChanges();
    await new Promise((r) => setTimeout(r));
    return { ir, salir, registrar };
  }

  it('para agendar no espera al contador', async () => {
    const { ir, registrar } = await abrir('agendar', () => NEVER, vi.fn(() => NEVER as never));
    expect(registrar).toHaveBeenCalledWith('/qr/salon/agendar');
    expect(ir).toHaveBeenCalledWith(['/', 'salon'], { replaceUrl: true });
  });

  it('para reseña cuenta y sale a Google', async () => {
    const { ir, salir, registrar } = await abrir('resena', () => of({ googleResenasUrl: 'https://g.page/r/x/review' }));
    expect(registrar).toHaveBeenCalledWith('/qr/salon/resena');
    expect(salir).toHaveBeenCalledWith('https://g.page/r/x/review');
    expect(ir).not.toHaveBeenCalled();
  });

  it('sin enlace de reseñas, o sin negocio, abre la página del negocio', async () => {
    expect((await abrir('resena', () => of({}))).ir).toHaveBeenCalled();
    TestBed.resetTestingModule();
    expect((await abrir('resena', () => throwError(() => new Error()))).ir).toHaveBeenCalled();
  });
});
