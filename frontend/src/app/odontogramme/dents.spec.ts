import { LARGEURS_PERMANENTES, LARGEURS_TEMPORAIRES, dessinDent } from './dents';
import { DENTURE_PERMANENTE, DENTURE_TEMPORAIRE } from './schema-dentaire.service';

describe('Dessin des dents', () => {
  const toutes = [
    ...DENTURE_PERMANENTE.haut,
    ...DENTURE_PERMANENTE.bas,
    ...DENTURE_TEMPORAIRE.haut,
    ...DENTURE_TEMPORAIRE.bas,
  ];

  it('dessine les 52 dents avec des chemins SVG valides', () => {
    expect(toutes).toHaveLength(52);
    for (const numero of toutes) {
      const dessin = dessinDent(numero);
      for (const chemin of [
        dessin.couronne,
        dessin.gencive,
        dessin.canaux,
        ...dessin.racines,
        dessin.occlusale.contour,
      ]) {
        expect(chemin).toMatch(/^M [\d.-]+ [\d.-]+/);
        expect(chemin).not.toContain('NaN');
      }
    }
  });

  it('distingue les formes et les tailles réelles des dents', () => {
    expect(dessinDent(11).forme).toBe('incisive');
    expect(dessinDent(13).forme).toBe('canine');
    expect(dessinDent(15).forme).toBe('premolaire');
    expect(dessinDent(36).forme).toBe('molaire');
    expect(dessinDent(54).forme).toBe('molaire');
    expect(dessinDent(16).largeur).toBeGreaterThan(dessinDent(11).largeur);
    expect(dessinDent(55).largeur).toBeLessThan(dessinDent(16).largeur);
    expect(dessinDent(46).gabarit).toBe('p6');
    expect(dessinDent(75).gabarit).toBe('t5');
    expect(LARGEURS_PERMANENTES).toHaveLength(8);
    expect(LARGEURS_TEMPORAIRES).toHaveLength(5);
  });

  it('donne trois racines aux molaires supérieures et deux aux inférieures', () => {
    expect(dessinDent(16).racineArriere).not.toBeNull();
    expect(dessinDent(36).racineArriere).toBeNull();
    expect(dessinDent(14).canaux.match(/M/g)).toHaveLength(2);
    expect(dessinDent(15).canaux.match(/M/g)).toHaveLength(1);
  });

  it('retourne le dessin selon le quadrant, vu du praticien', () => {
    expect(dessinDent(11).transformation).toBeNull();
    expect(dessinDent(21).transformation).toBe('matrix(-1 0 0 1 30 0)');
    expect(dessinDent(41).transformation).toBe('matrix(1 0 0 -1 0 96)');
    expect(dessinDent(31).transformation).toBe('matrix(-1 0 0 -1 30 96)');
    expect(dessinDent(31).occlusale.transformation).toBe('matrix(-1 0 0 -1 30 30)');
  });

  it('calcule chaque dessin une seule fois', () => {
    expect(dessinDent(36)).toBe(dessinDent(36));
  });
});
