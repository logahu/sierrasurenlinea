import { Routes } from '@angular/router';
import { aSuInicio, conAgenda, conSesion, sinEmpleado, sinRepartidor, soloDueno, conTianguis, conSitioTaxi, conChofer } from './autorizacion';

/** Panel de administración: /admin. Se carga aparte, solo cuando alguien entra. */
export const ADMIN_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () => import('./panel-layout').then((m) => m.PanelLayout),
    children: [
      {
        path: 'entrar',
        title: 'Entrar · Panel',
        loadComponent: () => import('./entrar-page').then((m) => m.EntrarPage),
      },
      {
        path: '',
        canActivate: [conSesion],
        children: [
          { path: 'inicio', canActivate: [aSuInicio], children: [] },
          {
            path: 'agenda',
            title: 'Agenda · Panel',
            canActivate: [conAgenda],
            loadComponent: () => import('./agenda-page').then((m) => m.AgendaPage),
          },
          {
            path: 'pedidos',
            title: 'Pedidos · Panel',
            canActivate: [sinEmpleado],
            loadComponent: () => import('./pedidos-page').then((m) => m.PedidosPage),
          },
          {
            path: 'negocios/:slug/taxis',
            title: 'Sitio de taxis · Panel',
            canActivate: [conSitioTaxi],
            loadComponent: () => import('./taxis-page').then((m) => m.TaxisPage),
          },
          {
            path: 'mi-turno',
            title: 'Mi turno · Panel',
            canActivate: [conChofer],
            loadComponent: () => import('./mi-turno-page').then((m) => m.MiTurnoPage),
          },
          {
            path: 'cuenta',
            title: 'Mi perfil · Panel',
            loadComponent: () => import('./cuenta-page').then((m) => m.CuentaPage),
          },
          {
            path: '',
            canActivateChild: [sinRepartidor],
            canActivate: [sinRepartidor],
            children: [
              {
                path: '',
                title: 'Panel · Sierra Sur en Línea',
                loadComponent: () => import('./inicio-panel').then((m) => m.InicioPanel),
              },
              {
                path: 'negocios',
                title: 'Mis negocios · Panel',
                canActivate: [soloDueno],
                loadComponent: () => import('./negocios-page').then((m) => m.NegociosPage),
              },
              {
                path: 'negocios/nuevo',
                title: 'Nuevo negocio · Panel',
                canActivate: [soloDueno],
                loadComponent: () => import('./nuevo-negocio').then((m) => m.NuevoNegocio),
              },
              {
                path: 'negocios/:slug',
                title: 'Resumen del negocio · Panel',
                loadComponent: () => import('./resumen-negocio').then((m) => m.ResumenNegocio),
              },
              {
                path: 'negocios/:slug/catalogo',
                title: 'Catálogo · Panel',
                loadComponent: () => import('./productos-page').then((m) => m.ProductosPage),
              },
              {
                path: 'negocios/:slug/productos/:id',
                title: 'Producto · Panel',
                loadComponent: () => import('./producto-form').then((m) => m.ProductoForm),
              },
              {
                path: 'negocios/:slug/lista-del-mandado',
                title: 'Lista del mandado · Panel',
                loadComponent: () => import('./tipos-encargo-page').then((m) => m.TiposEncargoPage),
              },
              {
                path: 'negocios/:slug/comida',
                title: 'Comida a domicilio · Panel',
                loadComponent: () => import('./comida-page').then((m) => m.ComidaPage),
              },
              {
                path: 'negocios/:slug/categorias',
                title: 'Categorías · Panel',
                loadComponent: () => import('./categorias-page').then((m) => m.CategoriasPage),
              },
              {
                path: 'negocios/:slug/equipo',
                title: 'Equipo y agenda · Panel',
                loadComponent: () => import('./equipo-page').then((m) => m.EquipoPage),
              },
              {
                path: 'negocios/:slug/cobros',
                title: 'Cobros · Panel',
                loadComponent: () => import('./cobros-page').then((m) => m.CobrosPage),
              },
              {
                path: 'negocios/:slug/cobros/configuracion',
                title: 'Cobros en línea · Panel',
                loadComponent: () => import('./cobros-config-page').then((m) => m.CobrosConfigPage),
              },
              {
                path: 'negocios/:slug/lealtad',
                title: 'Programa de lealtad · Panel',
                loadComponent: () => import('./lealtad-page').then((m) => m.LealtadPage),
              },
              { path: 'negocios/:slug/datos', pathMatch: 'full', redirectTo: 'negocios/:slug/datos/identidad' },
              {
                path: 'negocios/:slug/datos/:seccion',
                title: 'Datos del negocio · Panel',
                loadComponent: () => import('./editar-negocio').then((m) => m.EditarNegocio),
              },
              {
                path: 'negocios/:slug/fotos',
                title: 'Fotos · Panel',
                loadComponent: () => import('./fotos-page').then((m) => m.FotosPage),
              },
              {
                path: 'tablero',
                title: 'Tablero · Panel',
                loadComponent: () => import('./tablero-page').then((m) => m.TableroPage),
              },
              {
                path: 'historial',
                title: 'Historial · Panel',
                loadComponent: () => import('./historial-page').then((m) => m.HistorialPage),
              },
              // «En el sitio» ahora vive en Mis negocios y en el encabezado de cada negocio.
              { path: 'visibilidad', redirectTo: 'negocios' },
              {
                path: 'tianguis',
                title: 'Tianguis · Panel',
                canActivate: [conTianguis],
                loadComponent: () => import('./tianguis/tianguis-admin-page').then((m) => m.TianguisAdminPage),
              },
              {
                path: 'tianguis/:id',
                title: 'Anuncio del tianguis · Panel',
                canActivate: [conTianguis],
                loadComponent: () => import('./tianguis/anuncio-form-page').then((m) => m.AnuncioFormPage),
              },
              {
                path: 'colonias',
                title: 'Colonias · Panel',
                canActivate: [soloDueno],
                loadComponent: () => import('./colonias-page').then((m) => m.ColoniasPage),
              },
              {
                path: 'publicidad',
                title: 'Publicidad · Panel',
                canActivate: [soloDueno],
                loadComponent: () => import('./publicidad-page').then((m) => m.PublicidadPage),
              },
              {
                path: 'usuarios',
                title: 'Usuarios · Panel',
                canActivate: [soloDueno],
                loadComponent: () => import('./usuarios-page').then((m) => m.UsuariosPage),
              },
              { path: '**', redirectTo: '' },
            ],
          },
        ],
      },
    ],
  },
];
