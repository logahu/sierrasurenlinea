import { RESUMENES_DE_MODULOS, ResumenesDeModulos } from './negocios/resumen-modulos';
import { Routes } from '@angular/router';
import { aSuInicio, conAgenda, conSesion, sinEmpleado, sinRepartidor, soloDueno, conTianguis, conSitioTaxi, conChofer, conPersonalEscolar } from './autorizacion';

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
            loadComponent: () => import('./agenda/agenda-page').then((m) => m.AgendaPage),
          },
          {
            path: 'pedidos',
            title: 'Pedidos · Panel',
            canActivate: [sinEmpleado],
            loadComponent: () => import('./pedidos/pedidos-page').then((m) => m.PedidosPage),
          },
          {
            path: 'negocios/:slug/taxis',
            title: 'Sitio de taxis · Panel',
            canActivate: [conSitioTaxi],
            loadComponent: () => import('./taxis/taxis-page').then((m) => m.TaxisPage),
          },
          {
            path: 'mi-turno',
            title: 'Mi turno · Panel',
            canActivate: [conChofer],
            loadComponent: () => import('./taxis/mi-turno-page').then((m) => m.MiTurnoPage),
          },
          // Personal de una escuela: el maestro (su salón) y caja (cobro), sin el resto del panel.
          {
            path: 'escuela/:slug/asistencia',
            title: 'Asistencia · Panel',
            canActivate: [conPersonalEscolar('MAESTRO')],
            data: { personal: true },
            loadComponent: () => import('./escolar/asistencia-page').then((m) => m.AsistenciaPage),
          },
          {
            path: 'escuela/:slug/calificaciones',
            title: 'Calificaciones · Panel',
            canActivate: [conPersonalEscolar('MAESTRO')],
            data: { personal: true },
            loadComponent: () => import('./escolar/calificaciones-page').then((m) => m.CalificacionesPage),
          },
          {
            path: 'escuela/:slug/circulares',
            title: 'Circulares · Panel',
            canActivate: [conPersonalEscolar('MAESTRO')],
            data: { personal: true },
            loadComponent: () => import('./escolar/circulares-page').then((m) => m.CircularesPage),
          },
          {
            path: 'escuela/:slug/caja',
            title: 'Caja · Panel',
            canActivate: [conPersonalEscolar('CAJA')],
            data: { personal: true },
            loadComponent: () => import('./escolar/alumnos-page').then((m) => m.AlumnosPage),
          },
          {
            path: 'escuela/:slug/caja/:alumno',
            title: 'Cuenta del alumno · Panel',
            canActivate: [conPersonalEscolar('CAJA')],
            data: { personal: true },
            loadComponent: () => import('./escolar/alumno-page').then((m) => m.AlumnoPage),
          },
          {
            path: 'escuela/:slug/adeudos',
            title: 'Adeudos · Panel',
            canActivate: [conPersonalEscolar('CAJA')],
            data: { personal: true },
            loadComponent: () => import('./escolar/cobranza-page').then((m) => m.CobranzaPage),
          },
          {
            path: 'escuela/:slug/pagos-en-linea',
            title: 'Pagos en línea · Panel',
            canActivate: [conPersonalEscolar('CAJA')],
            data: { personal: true },
            loadComponent: () => import('./escolar/pagos-en-linea-page').then((m) => m.PagosEnLineaPage),
          },
          {
            path: 'escuela/:slug/caja/:alumno/recibos/:pago',
            title: 'Recibo de pago · Panel',
            canActivate: [conPersonalEscolar('CAJA')],
            data: { personal: true },
            loadComponent: () => import('./escolar/recibo-page').then((m) => m.ReciboPage),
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
                loadComponent: () => import('./negocios/negocios-page').then((m) => m.NegociosPage),
              },
              {
                path: 'negocios/nuevo',
                title: 'Nuevo negocio · Panel',
                canActivate: [soloDueno],
                loadComponent: () => import('./negocios/nuevo-negocio').then((m) => m.NuevoNegocio),
              },
              {
                path: 'negocios/:slug',
                title: 'Resumen del negocio · Panel',
                providers: [{
                  provide: RESUMENES_DE_MODULOS,
                  useValue: { escolar: () => import('./escolar/resumen-escolar').then((m) => m.ResumenEscolar) } satisfies ResumenesDeModulos,
                }],
                loadComponent: () => import('./negocios/resumen-negocio').then((m) => m.ResumenNegocio),
              },
              {
                path: 'negocios/:slug/catalogo',
                title: 'Catálogo · Panel',
                loadComponent: () => import('./catalogo/productos-page').then((m) => m.ProductosPage),
              },
              {
                path: 'negocios/:slug/productos/:id',
                title: 'Producto · Panel',
                loadComponent: () => import('./catalogo/producto-form').then((m) => m.ProductoForm),
              },
              {
                path: 'negocios/:slug/lista-del-mandado',
                title: 'Lista del mandado · Panel',
                loadComponent: () => import('./catalogo/tipos-encargo-page').then((m) => m.TiposEncargoPage),
              },
              {
                path: 'negocios/:slug/comida',
                title: 'Comida a domicilio · Panel',
                loadComponent: () => import('./catalogo/comida-page').then((m) => m.ComidaPage),
              },
              {
                path: 'negocios/:slug/categorias',
                title: 'Categorías · Panel',
                loadComponent: () => import('./catalogo/categorias-page').then((m) => m.CategoriasPage),
              },
              {
                path: 'negocios/:slug/equipo',
                title: 'Equipo y agenda · Panel',
                loadComponent: () => import('./agenda/equipo-page').then((m) => m.EquipoPage),
              },
              {
                path: 'negocios/:slug/recepcionista',
                title: 'Recepcionista de WhatsApp · Panel',
                loadComponent: () => import('./recepcionista/recepcionista-page').then((m) => m.RecepcionistaPage),
              },
              {
                path: 'negocios/:slug/cobros',
                title: 'Cobros · Panel',
                loadComponent: () => import('./cobros/cobros-page').then((m) => m.CobrosPage),
              },
              {
                path: 'negocios/:slug/cobros/configuracion',
                title: 'Cobros en línea · Panel',
                loadComponent: () => import('./cobros/cobros-config-page').then((m) => m.CobrosConfigPage),
              },
              {
                path: 'negocios/:slug/escolar',
                title: 'Escuela · Panel',
                loadComponent: () => import('./escolar/escuela-page').then((m) => m.EscuelaPage),
              },
              {
                path: 'negocios/:slug/escolar/alumnos',
                title: 'Alumnos · Panel',
                loadComponent: () => import('./escolar/alumnos-page').then((m) => m.AlumnosPage),
              },
              {
                path: 'negocios/:slug/escolar/alumnos/:alumno',
                title: 'Alumno · Panel',
                loadComponent: () => import('./escolar/alumno-page').then((m) => m.AlumnoPage),
              },
              {
                path: 'negocios/:slug/escolar/alumnos/:alumno/boleta',
                title: 'Boleta · Panel',
                loadComponent: () => import('./escolar/boleta-page').then((m) => m.BoletaPage),
              },
              {
                path: 'negocios/:slug/escolar/materias',
                title: 'Materias y periodos · Panel',
                loadComponent: () => import('./escolar/materias-page').then((m) => m.MateriasPage),
              },
              {
                path: 'negocios/:slug/escolar/calificaciones',
                title: 'Calificaciones · Panel',
                loadComponent: () => import('./escolar/calificaciones-page').then((m) => m.CalificacionesPage),
              },
              {
                path: 'negocios/:slug/escolar/asistencia',
                title: 'Asistencia · Panel',
                loadComponent: () => import('./escolar/asistencia-page').then((m) => m.AsistenciaPage),
              },
              {
                path: 'negocios/:slug/escolar/circulares',
                title: 'Circulares · Panel',
                loadComponent: () => import('./escolar/circulares-page').then((m) => m.CircularesPage),
              },
              {
                path: 'negocios/:slug/escolar/personal',
                title: 'Personal de la escuela · Panel',
                loadComponent: () => import('./escolar/personal-page').then((m) => m.PersonalPage),
              },
              {
                path: 'negocios/:slug/escolar/cobranza',
                title: 'Cobranza escolar · Panel',
                loadComponent: () => import('./escolar/cobranza-page').then((m) => m.CobranzaPage),
              },
              {
                path: 'negocios/:slug/escolar/pagos-en-linea',
                title: 'Pagos en línea · Panel',
                loadComponent: () => import('./escolar/pagos-en-linea-page').then((m) => m.PagosEnLineaPage),
              },
              {
                path: 'negocios/:slug/escolar/alumnos/:alumno/recibos/:pago',
                title: 'Recibo de pago · Panel',
                loadComponent: () => import('./escolar/recibo-page').then((m) => m.ReciboPage),
              },
              {
                path: 'negocios/:slug/lealtad',
                title: 'Programa de lealtad · Panel',
                loadComponent: () => import('./lealtad/lealtad-page').then((m) => m.LealtadPage),
              },
              {
                path: 'negocios/:slug/qr',
                title: 'Códigos QR · Panel',
                loadComponent: () => import('./negocios/codigos-qr-page').then((m) => m.CodigosQrPage),
              },
              { path: 'negocios/:slug/datos', pathMatch: 'full', redirectTo: 'negocios/:slug/datos/identidad' },
              {
                path: 'negocios/:slug/datos/:seccion',
                title: 'Datos del negocio · Panel',
                loadComponent: () => import('./negocios/editar-negocio').then((m) => m.EditarNegocio),
              },
              {
                path: 'negocios/:slug/fotos',
                title: 'Fotos · Panel',
                loadComponent: () => import('./catalogo/fotos-page').then((m) => m.FotosPage),
              },
              {
                path: 'tablero',
                title: 'Tablero · Panel',
                loadComponent: () => import('./tablero/tablero-page').then((m) => m.TableroPage),
              },
              {
                path: 'historial',
                title: 'Historial · Panel',
                loadComponent: () => import('./sitio/historial-page').then((m) => m.HistorialPage),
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
                path: 'giros',
                title: 'Giros · Panel',
                canActivate: [soloDueno],
                loadComponent: () => import('./sitio/giros-page').then((m) => m.GirosPage),
              },
              {
                path: 'tema',
                title: 'Tema del sitio · Panel',
                canActivate: [soloDueno],
                loadComponent: () => import('./sitio/tema-page').then((m) => m.TemaPage),
              },
              {
                path: 'colonias',
                title: 'Colonias · Panel',
                canActivate: [soloDueno],
                loadComponent: () => import('./sitio/colonias-page').then((m) => m.ColoniasPage),
              },
              {
                path: 'publicidad',
                title: 'Publicidad · Panel',
                canActivate: [soloDueno],
                loadComponent: () => import('./publicidad/publicidad-page').then((m) => m.PublicidadPage),
              },
              {
                path: 'usuarios',
                title: 'Usuarios · Panel',
                canActivate: [soloDueno],
                loadComponent: () => import('./usuarios/usuarios-page').then((m) => m.UsuariosPage),
              },
              { path: '**', redirectTo: '' },
            ],
          },
        ],
      },
    ],
  },
];
