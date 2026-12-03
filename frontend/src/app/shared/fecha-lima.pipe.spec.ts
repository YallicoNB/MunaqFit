import { FechaLimaPipe } from './fecha-lima.pipe';

describe('Fechas de negocio en Lima', () => {
  const pipe = new FechaLimaPipe();
  it('convierte UTC aunque el navegador esté en otra zona', () => {
    expect(pipe.transform('2026-12-04T02:30:00Z')).toBe('03/12/2026 21:30');
  });
  it('interpreta las fechas locales del servidor como hora peruana', () => {
    expect(pipe.transform('2026-12-03T21:30:00')).toBe('03/12/2026 21:30');
  });
});
