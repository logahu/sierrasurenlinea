import { embedInstagram, esCodigoInstagram, esFacebook, esUsuarioInstagram, perfilInstagram } from './redes';

describe('redes del negocio', () => {
  it('arma las direcciones de Instagram solo con usuarios y códigos válidos', () => {
    expect(esUsuarioInstagram('florgonzalezlash')).toBe(true);
    expect(esUsuarioInstagram('flor gonzalez')).toBe(false);
    expect(perfilInstagram('florgonzalezlash')).toBe('https://www.instagram.com/florgonzalezlash/');
    expect(esCodigoInstagram('DaQ3rZRPi76')).toBe(true);
    expect(esCodigoInstagram('../x')).toBe(false);
    expect(embedInstagram('DaQ3rZRPi76')).toBe('https://www.instagram.com/p/DaQ3rZRPi76/embed/');
  });

  it('solo acepta enlaces https de facebook.com', () => {
    expect(esFacebook('https://www.facebook.com/florgonzalezlash')).toBe(true);
    expect(esFacebook('javascript:alert(1)')).toBe(false);
    expect(esFacebook('https://www.facebook.com.evil.com/x')).toBe(false);
  });
});
