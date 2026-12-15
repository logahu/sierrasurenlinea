import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';
import { environment } from '../../environments/environment';
import { subirFotoPerfil } from '../compartido/foto-perfil';
import { Sesion, Usuario } from './admin.model';

const CLAVE = 'ssl:sesion';

/**
 * Sesión del panel. El token se guarda en este navegador (localStorage) hasta que
 * vence o hasta "Salir". El backend revisa cada petición: guardar el token aquí
 * solo sirve para no pedir la contraseña en cada visita.
 */
@Injectable({ providedIn: 'root' })
export class SesionService {
  private readonly http = inject(HttpClient);
  private readonly actual = signal<Sesion | null>(leer());

  readonly usuario = computed(() => this.actual()?.usuario ?? null);
  readonly esDueno = computed(() => this.usuario()?.rol === 'DUENO');
  readonly esRepartidor = computed(() => this.usuario()?.rol === 'REPARTIDOR');
  /** Solo ve su agenda. */
  readonly esEmpleado = computed(() => this.usuario()?.rol === 'EMPLEADO');
  /** Sitios de taxis: la base (pasa lista, asigna unidades) y el chofer (solo su turno). */
  readonly esBase = computed(() => this.usuario()?.rol === 'BASE');
  readonly esChofer = computed(() => this.usuario()?.rol === 'CHOFER');
  /** Personal de una escuela: el maestro (sus grupos) y caja (cobra). Solo usan sus pantallas de la escuela. */
  readonly esPersonalEscolar = computed(() => {
    const r = this.usuario()?.rol;
    return r === 'MAESTRO' || r === 'CAJA';
  });
  /** Ve el panel de su sitio de taxis: la base y el presidente (encargado) del sitio. */
  readonly veSitioTaxi = computed(() => {
    const u = this.usuario();
    return u?.rol === 'BASE' || (u?.rol === 'ENCARGADO' && !!u.negocioTaxi);
  });
  /** Agenda: el administrador, los empleados y el encargado de un negocio de citas. */
  readonly veAgenda = computed(() => {
    const u = this.usuario();
    if (!u || ['REPARTIDOR', 'BASE', 'CHOFER', 'MAESTRO', 'CAJA'].includes(u.rol)) return false;
    // Sesiones guardadas antes de que existiera el dato: se sigue mostrando.
    return u.rol !== 'ENCARGADO' || u.negocioConAgenda !== false;
  });
  /** Tianguis: el administrador y el encargado del tianguis. */
  readonly veTianguis = computed(() => {
    const u = this.usuario();
    return u?.rol === 'DUENO' || (u?.rol === 'ENCARGADO' && u.negocioSlug === 'tianguis');
  });
  /** A dónde llega cada quien al entrar (y al abrir la app del panel). */
  readonly inicio = computed(() => {
    const u = this.usuario();
    if (u?.rol === 'REPARTIDOR') return '/admin/pedidos';
    if (u?.rol === 'CHOFER') return '/admin/mi-turno';
    if (u?.rol === 'MAESTRO' && u.negocioSlug) return `/admin/escuela/${u.negocioSlug}/asistencia`;
    if (u?.rol === 'CAJA' && u.negocioSlug) return `/admin/escuela/${u.negocioSlug}/caja`;
    if (u?.rol === 'BASE' && u.negocioSlug) return `/admin/negocios/${u.negocioSlug}/taxis`;
    if (u?.rol === 'EMPLEADO' || (u?.rol === 'ENCARGADO' && u.negocioConAgenda)) return '/admin/agenda';
    if (u?.rol === 'ENCARGADO' && u.negocioSlug === 'tianguis') return '/admin/tianguis';
    return '/admin';
  });

  /** Token vigente, o null si no hay sesión o ya venció. */
  token(): string | null {
    const s = this.actual();
    if (!s) return null;
    if (Date.parse(s.expira) <= Date.now()) {
      this.salir();
      return null;
    }
    return s.token;
  }

  activa(): boolean {
    return this.token() !== null;
  }

  entrar(correo: string, contrasena: string): Observable<Sesion> {
    return this.http
      .post<Sesion>(`${environment.apiUrl}/auth/entrar`, { correo, contrasena })
      .pipe(tap((s) => this.guardar(s)));
  }

  /** Vuelve a pedir mis datos (p. ej. si el dueño me cambió el nombre). */
  refrescar(): Observable<Usuario> {
    return this.http.get<Usuario>(`${environment.apiUrl}/auth/yo`).pipe(
      tap((usuario) => {
        const s = this.actual();
        if (s) this.guardar({ ...s, usuario });
      }),
    );
  }

  /** Mi perfil: nombre, correo y avatar. */
  editarPerfil(datos: { nombre: string; correo: string | null; avatar: string | null }): Observable<Usuario> {
    return this.http.put<Usuario>(`${environment.apiUrl}/auth/yo`, datos).pipe(
      tap((usuario) => {
        const s = this.actual();
        if (s) this.guardar({ ...s, usuario });
      }),
    );
  }

  /** Sube mi foto de perfil y devuelve su URL (falta guardarla con editarPerfil). */
  subirFoto(archivo: File): Promise<string> {
    return subirFotoPerfil(this.http, `${environment.apiUrl}/auth/yo/foto`, archivo);
  }

  cambiarContrasena(actual: string, nueva: string): Observable<void> {
    return this.http.put<void>(`${environment.apiUrl}/auth/contrasena`, { actual, nueva });
  }

  salir(): void {
    this.actual.set(null);
    try {
      localStorage.removeItem(CLAVE);
    } catch {
      /* sin almacenamiento */
    }
  }

  private guardar(s: Sesion): void {
    this.actual.set(s);
    try {
      localStorage.setItem(CLAVE, JSON.stringify(s));
    } catch {
      /* sin almacenamiento: la sesión dura mientras la pestaña esté abierta */
    }
  }
}

function leer(): Sesion | null {
  try {
    const crudo = localStorage.getItem(CLAVE);
    const s = crudo ? (JSON.parse(crudo) as Sesion) : null;
    return s?.token && s.expira && Date.parse(s.expira) > Date.now() ? s : null;
  } catch {
    return null;
  }
}
