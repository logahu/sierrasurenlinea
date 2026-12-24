import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { PanelLayout } from './panel-layout';
import { TianguisAdminApi } from './tianguis/tianguis-admin.api';
import { AdminApi } from './admin.api';
import { PedidosService } from './pedidos';
import { SesionService } from './sesion';

@Component({ template: '' })
class Vacia {}

it('el menú del panel no sale en la entrada aunque ya haya sesión', async () => {
  const usuario = signal({ nombre: 'Ana', rol: 'DUENO', negocioSlug: null });
  const si = () => true;
  const no = () => false;
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(), provideHttpClientTesting(),
      provideRouter([{ path: 'admin', component: PanelLayout, children: [{ path: 'entrar', component: Vacia }, { path: 'cuenta', component: Vacia }] }]),
      { provide: PedidosService, useValue: { nuevos: () => 0 } }, { provide: AdminApi, useValue: {} },
      { provide: TianguisAdminApi, useValue: { porAtender: () => 0 } },
      { provide: SesionService, useValue: { usuario, veAgenda: no, veTianguis: no, veSitioTaxi: no, esDueno: si, activa: si, token: () => null } },
    ],
  });
  const h = await RouterTestingHarness.create('/admin/entrar');
  const menu = () => (h.fixture.nativeElement as HTMLElement).querySelector('.panel-lateral');
  expect(menu()).toBeNull();
  await h.navigateByUrl('/admin/cuenta');
  h.detectChanges();
  expect(menu()).not.toBeNull();
});
