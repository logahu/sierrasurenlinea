import { cambiarNoContar, hoyEnMexico, origenDeEntrada, visitantesDeHoy } from './visitantes';

const SSL = 'sierrasurenlinea.com.mx';

describe('visitantes', () => {
  beforeEach(() => localStorage.clear());

  it('reconoce de dónde llegó', () => {
    const casos: [string, string, string][] = [
      ['?de=whatsapp', 'https://l.facebook.com/', 'whatsapp'],
      ['?de=QR', '', 'qr'],
      ['?de=inventado', '', 'directo'],
      ['?origen=app', '', 'app'],
      ['', 'android-app://mx.com.sierrasurenlinea.app/', 'app'],
      ['', 'https://l.facebook.com/l.php', 'facebook'],
      ['?fbclid=abc', '', 'facebook'],
      ['?fbclid=abc', 'https://l.instagram.com/', 'instagram'],
      ['', 'https://www.google.com.mx/', 'google'],
      ['', 'android-app://com.google.android.googlequicksearchbox/', 'google'],
      ['', 'https://www.mercadopago.com.mx/', 'otro'],
      ['', 'https://nofacebook.com/', 'otro'],
      ['', `https://${SSL}/belleza`, 'directo'],
      ['', '', 'directo'],
    ];
    for (const [busqueda, anterior, esperado] of casos) {
      expect(`${busqueda} ${anterior} ${origenDeEntrada(busqueda, anterior, SSL)}`).toBe(`${busqueda} ${anterior} ${esperado}`);
    }
  });

  it('cuenta una vez al día y dice hace cuántos días vino', () => {
    const contar = (hoy: string) => visitantesDeHoy('/belleza/producto/3', 'google', true, hoy).visitantes;
    expect(contar('2026-12-23')).toEqual([
      { ambito: '/', diasDesde: 90, origen: 'google' },
      { ambito: 'belleza', diasDesde: 90, origen: 'google' },
    ]);
    expect(contar('2026-12-23')).toEqual([]);
    expect(contar('2027-01-02').map((v) => v.diasDesde)).toEqual([10, 10]);
    expect(contar('2027-09-01').map((v) => v.diasDesde)).toEqual([90, 90]);
  });

  it('si el envío falla, deja la fecha como estaba', () => {
    visitantesDeHoy('/', 'directo', true, '2026-12-20');
    visitantesDeHoy('/', 'directo', true, '2026-12-23').deshacer();
    expect(visitantesDeHoy('/', 'directo', true, '2026-12-23').visitantes[0].diasDesde).toBe(3);
  });

  it('«no contar» borra las fechas y deja de contar', () => {
    visitantesDeHoy('/', 'directo', true, '2026-12-20');
    expect(cambiarNoContar(true)).toBe(true);
    expect(localStorage.getItem('ssl:visitante')).toBeNull();
    expect(visitantesDeHoy('/', 'directo', true, '2026-12-23').visitantes).toEqual([]);
    expect(cambiarNoContar(false)).toBe(false);
  });

  it('aguanta datos dañados y usa la hora de México', () => {
    localStorage.setItem('ssl:visitante', '{malo');
    expect(visitantesDeHoy('/', 'directo', true, '2026-12-23').visitantes.length).toBe(1);
    expect(hoyEnMexico(new Date('2026-12-24T03:00:00Z'))).toBe('2026-12-23');
  });
});
