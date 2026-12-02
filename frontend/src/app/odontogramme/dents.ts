/**
 * Dessin anatomique des dents de l'odontogramme, en SVG.
 *
 * <p>Chaque dent a deux vues, comme dans les logiciels de cabinet : un profil vestibulaire (couronne,
 * racines et gencive) et une vue occlusale. Les formes sont calculées une fois pour une dent du
 * quadrant 1, mésiale à droite et racines en haut, puis retournées par une transformation SVG pour
 * les autres quadrants. Les largeurs suivent les proportions réelles : une molaire est plus large
 * qu'une incisive, une dent temporaire plus petite qu'une dent permanente.
 *
 * <p>Les symboles d'état (carie, obturation, fracture, canaux, implant) sont toujours présents dans
 * le dessin. La feuille de style n'affiche que celui de l'état de la dent, lu dans {@code data-etat}.
 */

export type FormeDent = 'incisive' | 'canine' | 'premolaire' | 'molaire';

export interface ImplantDessine {
  readonly corps: string;
  readonly filets: string;
  readonly pilier: string;
}

export interface VueOcclusale {
  readonly hauteur: number;
  readonly transformation: string | null;
  readonly contour: string;
  readonly sillons: string;
  readonly carie: string;
  readonly obturation: string;
  readonly fracture: string;
  /** Puits d'accès à la vis d'un implant. */
  readonly puits: string;
}

export interface DessinDent {
  readonly numero: number;
  readonly forme: FormeDent;
  /** Repère de largeur, lu par la feuille de style : p1 à p8 ou t1 à t5. */
  readonly gabarit: string;
  readonly largeur: number;
  readonly hauteur: number;
  readonly transformation: string | null;
  readonly gencive: string;
  readonly racines: readonly string[];
  /** Racine palatine des molaires supérieures, dessinée derrière les racines vestibulaires. */
  readonly racineArriere: string | null;
  readonly canaux: string;
  readonly couronne: string;
  readonly carie: string;
  readonly obturation: string;
  readonly fracture: string;
  readonly implant: ImplantDessine;
  readonly occlusale: VueOcclusale;
}

/** Largeur en unités SVG, par position dans le quadrant. Mêmes valeurs dans les gabarits du style. */
export const LARGEURS_PERMANENTES: readonly number[] = [30, 25, 28, 27, 27, 40, 37, 34];
export const LARGEURS_TEMPORAIRES: readonly number[] = [24, 20, 23, 28, 33];
const HAUTEUR_OCCLUSALE = 30;

const FORMES_PERMANENTES: readonly FormeDent[] = [
  'incisive',
  'incisive',
  'canine',
  'premolaire',
  'premolaire',
  'molaire',
  'molaire',
  'molaire',
];
const FORMES_TEMPORAIRES: readonly FormeDent[] = [
  'incisive',
  'incisive',
  'canine',
  'molaire',
  'molaire',
];

/** Commande de chemin SVG suivie de ses coordonnées, par exemple ['L', 10, 20]. */
type Segment = readonly (string | number)[];

/** Chemin SVG à partir de segments, coordonnées arrondies au dixième. */
function chemin(...segments: Segment[]): string {
  return segments
    .flat()
    .map((element) =>
      typeof element === 'number' ? String(Math.round(element * 10) / 10) : element,
    )
    .join(' ');
}

/** Paramètres verticaux du profil : apex des racines, collet et bord libre. */
interface Hauteurs {
  readonly hauteur: number;
  readonly collet: number;
  readonly bord: number;
  readonly apex: number;
}

function hauteurs(forme: FormeDent, position: number, temporaire: boolean): Hauteurs {
  if (temporaire) {
    return { hauteur: 80, collet: 46, bord: 76, apex: forme === 'canine' ? 6 : 12 };
  }
  let apex = 9;
  if (forme === 'canine') {
    apex = 3;
  } else if (forme === 'molaire') {
    apex = 12 + (position - 6) * 3;
  } else if (position === 2) {
    apex = 12;
  }
  return { hauteur: 96, collet: 56, bord: 90, apex };
}

function couronne(forme: FormeDent, l: number, h: Hauteurs, temporaire: boolean): string {
  const m = l / 2;
  const { collet: co, bord: b } = h;
  if (forme === 'incisive') {
    const col = l * 0.31;
    const bo = l * 0.44;
    return chemin(
      ['M', m - col, co],
      ['C', m - col - l * 0.08, co + 12, m - bo, b - 16, m - bo, b - 5],
      ['Q', m - bo, b, m - bo + 4, b],
      ['L', m + bo - 4, b],
      ['Q', m + bo, b, m + bo, b - 5],
      ['C', m + bo, b - 16, m + col + l * 0.08, co + 12, m + col, co],
      ['Q', m, co - 6, m - col, co, 'Z'],
    );
  }
  if (forme === 'canine') {
    const col = l * 0.32;
    const bo = l * 0.45;
    return chemin(
      ['M', m - col, co],
      ['C', m - col - l * 0.1, co + 10, m - bo, b - 22, m - bo, b - 13],
      ['L', m - 3, b - 1],
      ['Q', m, b + 1, m + 3, b - 1],
      ['L', m + bo, b - 13],
      ['C', m + bo, b - 22, m + col + l * 0.1, co + 10, m + col, co],
      ['Q', m, co - 6, m - col, co, 'Z'],
    );
  }
  if (forme === 'premolaire') {
    const col = l * 0.3;
    const bo = l * 0.46;
    return chemin(
      ['M', m - col, co],
      ['C', m - col - l * 0.16, co + 8, m - bo, b - 18, m - bo, b - 9],
      ['Q', m - bo + 2, b - 4, m - l * 0.16, b - 3],
      ['Q', m - 2, b + 1, m, b],
      ['Q', m + 2, b + 1, m + l * 0.16, b - 3],
      ['Q', m + bo - 2, b - 4, m + bo, b - 9],
      ['C', m + bo, b - 18, m + col + l * 0.16, co + 8, m + col, co],
      ['Q', m, co - 5, m - col, co, 'Z'],
    );
  }
  const col = l * (temporaire ? 0.38 : 0.36);
  const bo = l * 0.47;
  return chemin(
    ['M', m - col, co],
    ['C', m - col - l * 0.12, co + 6, m - bo, b - 18, m - bo, b - 8],
    ['Q', m - bo + 1, b - 3, m - l * 0.3, b - 2],
    ['Q', m - l * 0.2, b + 2, m - l * 0.06, b - 2],
    ['Q', m, b - 4, m + l * 0.06, b - 2],
    ['Q', m + l * 0.2, b + 2, m + l * 0.3, b - 2],
    ['Q', m + bo - 1, b - 3, m + bo, b - 8],
    ['C', m + bo, b - 18, m + col + l * 0.12, co + 6, m + col, co],
    ['Q', m, co - 5, m - col, co, 'Z'],
  );
}

/** Racine unique, légèrement inclinée vers la face distale (à gauche dans le quadrant 1). */
function racineUnique(m: number, demi: number, co: number, apexX: number, apexY: number): string {
  return chemin(
    ['M', m - demi, co + 2],
    ['C', m - demi, co - 18, apexX - 3, apexY + 10, apexX, apexY],
    ['C', apexX + 3, apexY + 10, m + demi, co - 18, m + demi, co + 2, 'Z'],
  );
}

/** Deux racines réunies au collet, séparées par la furcation. */
function racinesDoubles(l: number, h: Hauteurs, ecart: number, demi: number): string {
  const m = l / 2;
  const { collet: co, apex: a } = h;
  const furcation = co - (co - a) * 0.4;
  const gauche = m - l * ecart;
  const droite = m + l * ecart;
  return chemin(
    ['M', m - demi, co + 2],
    ['C', m - demi - 1, co - 20, gauche - 3, a + 8, gauche, a],
    ['C', gauche + 4, a + 2, m - l * 0.08, furcation - 6, m, furcation],
    ['C', m + l * 0.08, furcation - 6, droite - 4, a + 2, droite, a],
    ['C', droite + 3, a + 8, m + demi + 1, co - 20, m + demi, co + 2, 'Z'],
  );
}

interface RacinesDessinees {
  readonly racines: string[];
  readonly arriere: string | null;
  readonly canaux: string;
}

function racines(
  forme: FormeDent,
  l: number,
  h: Hauteurs,
  superieure: boolean,
  position: number,
  temporaire: boolean,
): RacinesDessinees {
  const m = l / 2;
  const { collet: co, apex: a } = h;
  if (forme === 'molaire') {
    const ecart = temporaire ? 0.36 : 0.28;
    const demi = l * (temporaire ? 0.4 : 0.36) - 1;
    const canaux = chemin(
      ['M', m - l * ecart, a + 4, 'Q', m - l * 0.16, co - 14, m - l * 0.06, co + 5],
      ['M', m + l * ecart, a + 4, 'Q', m + l * 0.16, co - 14, m + l * 0.06, co + 5],
      ['M', m - l * 0.1, co + 6, 'Q', m, co + 2, m + l * 0.1, co + 6],
    );
    return {
      racines: [racinesDoubles(l, h, ecart, demi)],
      arriere: superieure ? racineUnique(m, l * 0.16, co - 6, m, a - 6) : null,
      canaux,
    };
  }
  if (forme === 'premolaire' && superieure && position === 4) {
    const canaux = chemin(
      ['M', m - l * 0.2, a + 4, 'Q', m - l * 0.1, co - 14, m - 1, co + 5],
      ['M', m + l * 0.2, a + 4, 'Q', m + l * 0.1, co - 14, m + 1, co + 5],
    );
    return { racines: [racinesDoubles(l, h, 0.2, l * 0.3 - 1)], arriere: null, canaux };
  }
  const demi = l * (forme === 'incisive' ? 0.28 : 0.29) - 1;
  const apexX = m - l * 0.05;
  return {
    racines: [racineUnique(m, demi, co, apexX, a)],
    arriere: null,
    canaux: chemin(['M', apexX, a + 4, 'Q', m - l * 0.02, co - 16, m, co + 6]),
  };
}

/** Gencive festonnée : plus haute au milieu de la dent, plus basse entre deux dents. */
function gencive(l: number, h: Hauteurs): string {
  const m = l / 2;
  const { collet: co } = h;
  return chemin(
    ['M', 0, co - 13],
    ['L', l, co - 13],
    ['L', l, co + 8],
    ['C', l - l * 0.16, co + 8, m + l * 0.24, co - 3, m, co - 3],
    ['C', m - l * 0.24, co - 3, l * 0.16, co + 8, 0, co + 8, 'Z'],
  );
}

/** Lésion de forme irrégulière, centrée en (x, y). */
function tache(x: number, y: number, r: number): string {
  return chemin(
    ['M', x - r, y],
    ['Q', x - r, y - r * 1.1, x, y - r],
    ['Q', x + r * 1.2, y - r * 0.7, x + r, y + 1],
    ['Q', x + r * 0.5, y + r, x - 1, y + r * 0.9],
    ['Q', x - r * 1.1, y + r * 0.7, x - r, y, 'Z'],
  );
}

function symbolesProfil(forme: FormeDent, l: number, h: Hauteurs) {
  const m = l / 2;
  const { collet: co, bord: b } = h;
  const demi = l * (forme === 'molaire' ? 0.32 : forme === 'premolaire' ? 0.26 : 0.22);
  const rayon = l * (forme === 'molaire' ? 0.11 : 0.14);
  return {
    carie: tache(m + l * 0.1, b - (forme === 'incisive' ? 12 : 10), rayon),
    obturation: chemin(
      ['M', m - demi, b - 2],
      ['L', m - demi, b - 10],
      ['Q', m - demi, b - 16, m - demi + l * 0.08, b - 16],
      ['L', m + demi - l * 0.08, b - 16],
      ['Q', m + demi, b - 16, m + demi, b - 10],
      ['L', m + demi, b - 2, 'Z'],
    ),
    fracture: chemin(
      ['M', m - l * 0.4, co + 12],
      ['L', m - l * 0.16, co + 19],
      ['L', m - l * 0.02, co + 11],
      ['L', m + l * 0.16, co + 22],
      ['L', m + l * 0.4, co + 15],
    ),
  };
}

function implant(l: number, h: Hauteurs): ImplantDessine {
  const m = l / 2;
  const { collet: co, apex: a } = h;
  const demi = Math.min(l * 0.17, 5.5);
  const bas = a + 6;
  const filets: Segment[] = [];
  for (let y = bas + 5; y < co - 4; y += 5) {
    filets.push(['M', m - demi - 1.5, y, 'L', m + demi + 1.5, y - 2]);
  }
  return {
    corps: chemin(
      ['M', m - demi, co - 2],
      ['L', m - demi, bas + 6],
      ['Q', m - demi + 1, bas, m, bas - 1],
      ['Q', m + demi - 1, bas, m + demi, bas + 6],
      ['L', m + demi, co - 2, 'Z'],
    ),
    filets: chemin(...filets),
    pilier: chemin(
      ['M', m - demi + 1, co - 3],
      ['L', m + demi - 1, co - 3],
      ['L', m + demi - 2, co + 5],
      ['L', m - demi + 2, co + 5, 'Z'],
    ),
  };
}

/** Lentille centrée, pour l'obturation des dents antérieures en vue occlusale. */
function lentille(m: number, demi: number, haut: number, bas: number): string {
  return chemin(
    ['M', m - demi, haut],
    ['Q', m, haut - 3, m + demi, haut],
    ['Q', m, bas, m - demi, haut, 'Z'],
  );
}

function occlusale(forme: FormeDent, l: number): Omit<VueOcclusale, 'transformation'> {
  const m = l / 2;
  const hauteur = HAUTEUR_OCCLUSALE;
  const milieu = hauteur / 2;
  let contour: string;
  let sillons: string;
  let obturation: string;
  if (forme === 'incisive') {
    contour = chemin(
      ['M', m - l * 0.42, 9],
      ['Q', m, 3, m + l * 0.42, 9],
      ['Q', m + l * 0.36, 21, m, 27],
      ['Q', m - l * 0.36, 21, m - l * 0.42, 9, 'Z'],
    );
    sillons = chemin(['M', m - l * 0.32, 10, 'Q', m, 6.5, m + l * 0.32, 10]);
    obturation = lentille(m, l * 0.16, 14, 22);
  } else if (forme === 'canine') {
    contour = chemin(
      ['M', m - l * 0.42, 13],
      ['Q', m - l * 0.3, 3, m, 3],
      ['Q', m + l * 0.3, 3, m + l * 0.42, 13],
      ['Q', m + l * 0.28, 25, m, 27],
      ['Q', m - l * 0.28, 25, m - l * 0.42, 13, 'Z'],
    );
    sillons = chemin(['M', m - l * 0.32, 12, 'L', m, 8, 'L', m + l * 0.32, 12]);
    obturation = lentille(m, l * 0.14, 15, 22);
  } else if (forme === 'premolaire') {
    const rx = l * 0.42;
    const ox = l * 0.24;
    contour = chemin(
      ['M', m - rx, milieu],
      ['C', m - rx, 4, m + rx, 4, m + rx, milieu],
      ['C', m + rx, hauteur - 3, m - rx, hauteur - 3, m - rx, milieu, 'Z'],
    );
    sillons = chemin(['M', m - ox, milieu, 'Q', m, milieu + 2, m + ox, milieu]);
    obturation = chemin(
      ['M', m - ox, milieu],
      ['Q', m - ox, milieu - 5, m, milieu - 5],
      ['Q', m + ox, milieu - 5, m + ox, milieu],
      ['Q', m + ox, milieu + 5, m, milieu + 5],
      ['Q', m - ox, milieu + 5, m - ox, milieu, 'Z'],
    );
  } else {
    const g = l * 0.07;
    const d = l * 0.93;
    contour = chemin(
      ['M', g + 7, 3],
      ['L', d - 6, 3],
      ['Q', d, 3, d, 9],
      ['L', d, hauteur - 8],
      ['Q', d, hauteur - 2, d - 7, hauteur - 3],
      ['L', g + 6, hauteur - 3],
      ['Q', g, hauteur - 3, g, hauteur - 9],
      ['L', g, 9],
      ['Q', g, 3, g + 7, 3, 'Z'],
    );
    sillons = chemin(
      ['M', m - l * 0.3, milieu, 'L', m + l * 0.3, milieu],
      ['M', m - l * 0.04, 6, 'L', m + l * 0.02, hauteur - 6],
    );
    obturation = chemin(
      ['M', m - l * 0.3, milieu - 4],
      ['L', m + l * 0.3, milieu - 4],
      ['Q', m + l * 0.34, milieu, m + l * 0.3, milieu + 4],
      ['L', m - l * 0.3, milieu + 4],
      ['Q', m - l * 0.34, milieu, m - l * 0.3, milieu - 4, 'Z'],
    );
  }
  return {
    hauteur,
    contour,
    sillons,
    obturation,
    carie: tache(m + l * 0.12, milieu - 2, Math.min(l * 0.12, 4.5)),
    fracture: chemin(
      ['M', m - l * 0.34, 8],
      ['L', m - l * 0.1, 15],
      ['L', m + l * 0.06, 10],
      ['L', m + l * 0.3, 22],
    ),
    puits: chemin(
      ['M', m - 2.5, milieu],
      ['A', 2.5, 2.5, 0, 1, 0, m + 2.5, milieu],
      ['A', 2.5, 2.5, 0, 1, 0, m - 2.5, milieu, 'Z'],
    ),
  };
}

/**
 * Retournement d'un dessin du quadrant 1 : miroir horizontal pour le côté gauche du patient, miroir
 * vertical pour la mandibule, dont les racines pointent vers le bas.
 */
function transformation(quadrant: number, largeur: number, hauteur: number): string | null {
  const gauche = [2, 3, 6, 7].includes(quadrant);
  const inferieure = [3, 4, 7, 8].includes(quadrant);
  if (!gauche && !inferieure) {
    return null;
  }
  const echelleX = gauche ? -1 : 1;
  const echelleY = inferieure ? -1 : 1;
  return `matrix(${echelleX} 0 0 ${echelleY} ${gauche ? largeur : 0} ${inferieure ? hauteur : 0})`;
}

function dessiner(numero: number): DessinDent {
  const quadrant = Math.floor(numero / 10);
  const position = numero % 10;
  const temporaire = quadrant >= 5;
  const superieure = [1, 2, 5, 6].includes(quadrant);
  const forme = (temporaire ? FORMES_TEMPORAIRES : FORMES_PERMANENTES)[position - 1];
  const largeur = (temporaire ? LARGEURS_TEMPORAIRES : LARGEURS_PERMANENTES)[position - 1];
  const h = hauteurs(forme, position, temporaire);
  const lesRacines = racines(forme, largeur, h, superieure, position, temporaire);
  const vue = occlusale(forme, largeur);
  return {
    numero,
    forme,
    gabarit: `${temporaire ? 't' : 'p'}${position}`,
    largeur,
    hauteur: h.hauteur,
    transformation: transformation(quadrant, largeur, h.hauteur),
    gencive: gencive(largeur, h),
    racines: lesRacines.racines,
    racineArriere: lesRacines.arriere,
    canaux: lesRacines.canaux,
    couronne: couronne(forme, largeur, h, temporaire),
    ...symbolesProfil(forme, largeur, h),
    implant: implant(largeur, h),
    occlusale: { ...vue, transformation: transformation(quadrant, largeur, vue.hauteur) },
  };
}

const DESSINS = new Map<number, DessinDent>();

/** Dessin d'une dent en notation FDI, calculé une seule fois. */
export function dessinDent(numero: number): DessinDent {
  let dessin = DESSINS.get(numero);
  if (!dessin) {
    dessin = dessiner(numero);
    DESSINS.set(numero, dessin);
  }
  return dessin;
}
