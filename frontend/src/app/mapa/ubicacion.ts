/** Un punto en el mapa. */
export interface Punto {
  lat: number;
  lng: number;
}

/** Centro de Miahuatlán de Porfirio Díaz (zócalo), donde abre el mapa si no hay punto. */
export const MIAHUATLAN: Punto = { lat: 16.3283, lng: -96.5961 };

/** Enlace para ver el punto en Google Maps (no necesita clave). */
export function enlaceVer(p: Punto): string {
  return `https://maps.google.com/?q=${p.lat.toFixed(6)},${p.lng.toFixed(6)}`;
}

/** Enlace "Cómo llegar": abre la navegación de Google Maps hacia el punto. */
export function enlaceComoLlegar(p: Punto): string {
  return `https://www.google.com/maps/dir/?api=1&destination=${p.lat.toFixed(6)},${p.lng.toFixed(6)}`;
}

/** Solo puntos razonables (dentro de México), igual que el backend. */
/**
 * La ubicación del celular si la da pronto (para no detener algo urgente, como un SOS); null si no hay
 * permiso, no hay GPS o tarda más de {@code ms}.
 */
export function ubicacionRapida(ms = 5_000): Promise<Punto | null> {
  return new Promise((listo) => {
    if (typeof navigator === 'undefined' || !navigator.geolocation) return listo(null);
    const reloj = setTimeout(() => listo(null), ms);
    navigator.geolocation.getCurrentPosition(
      (p) => { clearTimeout(reloj); listo({ lat: p.coords.latitude, lng: p.coords.longitude }); },
      () => { clearTimeout(reloj); listo(null); },
      { enableHighAccuracy: true, timeout: ms, maximumAge: 30_000 },
    );
  });
}

export function puntoValido(p: Punto | null | undefined): p is Punto {
  return !!p && Number.isFinite(p.lat) && Number.isFinite(p.lng) && p.lat >= 14 && p.lat <= 33 && p.lng >= -119 && p.lng <= -86;
}

/** Del API (números o null) a un punto, si viene completo. */
export function puntoDe(lat: number | null | undefined, lng: number | null | undefined): Punto | null {
  const p = lat != null && lng != null ? { lat: Number(lat), lng: Number(lng) } : null;
  return puntoValido(p) ? p : null;
}

/** Kilómetros en línea recta entre dos puntos (haversine). */
export function km(a: Punto, b: Punto): number {
  const r = 6371;
  const rad = (g: number) => (g * Math.PI) / 180;
  const dLat = rad(b.lat - a.lat);
  const dLng = rad(b.lng - a.lng);
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(rad(a.lat)) * Math.cos(rad(b.lat)) * Math.sin(dLng / 2) ** 2;
  return 2 * r * Math.asin(Math.sqrt(h));
}

/** Minutos aprox. en el pueblo: línea recta × 1.35 a 22 km/h (igual que el backend), al menos 1. */
export function minutosEnTaxi(kmLineaRecta: number): number {
  return Math.max(1, Math.ceil(((kmLineaRecta * 1.35) / 22) * 60));
}
