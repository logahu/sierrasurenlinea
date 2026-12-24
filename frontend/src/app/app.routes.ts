import { inject } from '@angular/core';
import { Router, Routes } from '@angular/router';

export const routes: Routes = [
  {
    path: '',
    title: 'Sierra Sur en Línea',
    loadComponent: () => import('./catalogo/inicio-page').then((m) => m.InicioPage),
  },
  // Panel de administración (va antes de :negocio para que "admin" no se tome como negocio).
  { path: 'admin', loadChildren: () => import('./admin/admin.routes').then((m) => m.ADMIN_ROUTES) },
  // Tianguis Sierra Sur (compra-venta y servicios); antes que /:negocio.
  { path: 'tianguis', loadChildren: () => import('./tianguis/tianguis.routes').then((m) => m.TIANGUIS_ROUTES) },
  // Cuenta del cliente: iniciar sesión, crear cuenta y mis pedidos.
  { path: 'cuenta', loadChildren: () => import('./cuenta/cuenta.routes').then((m) => m.CUENTA_ROUTES) },
  {
    path: 'conocenos',
    title: 'Conócenos · Sierra Sur en Línea',
    loadComponent: () => import('./conocenos/conocenos-page').then((m) => m.ConocenosPage),
  },
  {
    path: 'consultoria',
    title: 'SSL Tech · Consultoría digital · Sierra Sur en Línea',
    loadComponent: () => import('./consultoria/consultoria-page').then((m) => m.ConsultoriaPage),
  },
  {
    path: 'apps',
    title: 'Apps para Android · Sierra Sur en Línea',
    loadComponent: () => import('./apps/apps-page').then((m) => m.AppsPage),
  },
  {
    path: 'ayuda',
    title: 'Ayuda y preguntas frecuentes · Sierra Sur en Línea',
    loadComponent: () => import('./ayuda/ayuda-page').then((m) => m.AyudaPage),
  },
  {
    path: 'terminos',
    title: 'Términos y condiciones · Sierra Sur en Línea',
    loadComponent: () => import('./cuenta/terminos-page').then((m) => m.TerminosPage),
  },
  {
    path: 'privacidad',
    title: 'Aviso de privacidad · Sierra Sur en Línea',
    loadComponent: () => import('./cuenta/privacidad-page').then((m) => m.PrivacidadPage),
  },
  // Enlace de pago de un cobro (anticipo de cita o tratamiento); va antes de /:negocio.
  {
    path: 'pago/:token',
    title: 'Pago · Sierra Sur en Línea',
    loadComponent: () => import('./pago/pago-page').then((m) => m.PagoPage),
  },
  // Enlace del recordatorio de una cita: confirmar, cambiar horario o cancelar; va antes de /:negocio.
  {
    path: 'cita/:token',
    title: 'Mi cita · Sierra Sur en Línea',
    loadComponent: () => import('./cita/cita-page').then((m) => m.CitaPage),
  },
  // Pantallas para TV (enlace de solo lectura que se crea en el panel) y códigos QR impresos; antes de /:negocio.
  {
    path: 'tv/agenda/:token',
    title: 'Agenda · Pantalla para TV',
    loadComponent: () => import('./tv/agenda-tv-page').then((m) => m.AgendaTvPage),
  },
  {
    path: 'tv/taxis/:token',
    title: 'Base de taxis · Pantalla para TV',
    loadComponent: () => import('./tv/base-tv-page').then((m) => m.BaseTvPage),
  },
  {
    path: 'qr/:negocio/:destino',
    title: 'Sierra Sur en Línea',
    loadComponent: () => import('./qr/qr-page').then((m) => m.QrPage),
  },
  // La página de cada giro ahora es el directorio filtrado: /giro/flores → /?giro=flores
  {
    path: 'giro/:slug',
    redirectTo: ({ params }) => inject(Router).createUrlTree(['/'], { queryParams: { giro: params['slug'] } }),
  },
  // "Cosméticos" ahora es "Belleza": los enlaces viejos siguen funcionando.
  { path: 'cosmeticos', redirectTo: 'belleza', pathMatch: 'full' },
  { path: 'cosmeticos/producto/:id', redirectTo: 'belleza/producto/:id' },
  // Enlaces de la primera versión (solo florería): /producto/5 → /turamohoy/producto/5
  { path: 'producto/:id', redirectTo: 'turamohoy/producto/:id' },
  {
    path: ':negocio',
    loadComponent: () => import('./catalogo/catalogo-page').then((m) => m.CatalogoPage),
  },
  {
    path: ':negocio/pedido',
    loadComponent: () => import('./catalogo/pedido-page').then((m) => m.PedidoPage),
  },
  {
    path: ':negocio/producto/:id',
    loadComponent: () => import('./catalogo/producto-page').then((m) => m.ProductoPage),
  },
  { path: '**', redirectTo: '' },
];
