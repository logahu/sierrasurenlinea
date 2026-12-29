import { inject } from '@angular/core';
import { CanActivateFn, Router, Routes } from '@angular/router';
import { ClienteSesionService } from './cliente-sesion';

/** Mi cuenta: sin sesión, a "Iniciar sesión". */
const conCuenta: CanActivateFn = () =>
  inject(ClienteSesionService).activa() ? true : inject(Router).createUrlTree(['/cuenta/entrar']);

/**
 * Mi escuela: sin sesión, a crear cuenta y de regreso aquí (con el código del enlace). La mayoría de
 * los padres llega por la invitación de la escuela y todavía no tiene cuenta.
 */
const conCuentaParaEscuela: CanActivateFn = (_ruta, estado) =>
  inject(ClienteSesionService).activa()
    ? true
    : inject(Router).createUrlTree(['/cuenta/registro'], { queryParams: { volver: estado.url } });

export const CUENTA_ROUTES: Routes = [
  {
    path: '',
    title: 'Mi cuenta · Sierra Sur en Línea',
    canActivate: [conCuenta],
    loadComponent: () => import('./mi-cuenta-page').then((m) => m.MiCuentaPage),
  },
  {
    path: 'historial',
    title: 'Mi historial · Sierra Sur en Línea',
    canActivate: [conCuenta],
    loadComponent: () => import('./historial-page').then((m) => m.HistorialPage),
  },
  {
    path: 'lealtad',
    title: 'Mis tarjetas de lealtad · Sierra Sur en Línea',
    canActivate: [conCuenta],
    loadComponent: () => import('./lealtad-page').then((m) => m.LealtadClientePage),
  },
  {
    path: 'lealtad/:negocio',
    title: 'Tarjeta de lealtad · Sierra Sur en Línea',
    canActivate: [conCuenta],
    loadComponent: () => import('./lealtad-page').then((m) => m.LealtadClientePage),
  },
  {
    path: 'escuela',
    title: 'Mi escuela · Sierra Sur en Línea',
    canActivate: [conCuentaParaEscuela],
    loadComponent: () => import('./escuela-page').then((m) => m.EscuelaClientePage),
  },
  {
    path: 'escuela/:alumno',
    title: 'Mi escuela · Sierra Sur en Línea',
    canActivate: [conCuenta],
    loadComponent: () => import('./hijo-page').then((m) => m.HijoPage),
  },
  {
    path: 'entrar',
    title: 'Iniciar sesión · Sierra Sur en Línea',
    loadComponent: () => import('./entrar-cliente-page').then((m) => m.EntrarClientePage),
  },
  {
    path: 'acceso/:token',
    title: 'Entrar · Sierra Sur en Línea',
    loadComponent: () => import('./acceso-page').then((m) => m.AccesoPage),
  },
  {
    path: 'registro',
    title: 'Crear cuenta · Sierra Sur en Línea',
    loadComponent: () => import('./registro-page').then((m) => m.RegistroPage),
  },
];
