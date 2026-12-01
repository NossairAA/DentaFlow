import { Page, expect, test } from '@playwright/test';
import { createHmac } from 'node:crypto';
import { closeSync, mkdirSync, openSync } from 'node:fs';
import { resolve } from 'node:path';

/**
 * Mot de passe des comptes de démonstration, lu dans DENTAFLOW_DEMO_MOT_DE_PASSE. Jamais écrit dans
 * le dépôt. Les tests qui en ont besoin sont ignorés s'il est absent.
 */
export function motDePasseDemo(): string {
  const motDePasse = process.env['DENTAFLOW_DEMO_MOT_DE_PASSE'] ?? '';
  test.skip(motDePasse === '', 'DENTAFLOW_DEMO_MOT_DE_PASSE absent');
  return motDePasse;
}

/** Comptes de démonstration dont le rôle impose la double authentification. */
const COMPTES_DEMO_AVEC_MFA = new Set(['dentiste.demo', 'admin.demo']);

/**
 * Secret TOTP des comptes de démonstration, lu dans DENTAFLOW_DEMO_SECRET_TOTP. Jamais écrit dans
 * le dépôt. Les tests qui en ont besoin sont ignorés s'il est absent.
 */
export function secretTotpDemo(): string {
  const secret = process.env['DENTAFLOW_DEMO_SECRET_TOTP'] ?? '';
  test.skip(secret === '', 'DENTAFLOW_DEMO_SECRET_TOTP absent');
  return secret;
}

const ALPHABET_BASE32 = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';
const DUREE_PAS_MS = 30_000;

function decoderBase32(texte: string): Buffer {
  const nettoye = texte.replace(/[\s=]/g, '').toUpperCase();
  const octets: number[] = [];
  let tampon = 0;
  let bits = 0;
  for (const caractere of nettoye) {
    tampon = (tampon << 5) | ALPHABET_BASE32.indexOf(caractere);
    bits += 5;
    if (bits >= 8) {
      octets.push((tampon >> (bits - 8)) & 0xff);
      bits -= 8;
    }
  }
  return Buffer.from(octets);
}

/** Code TOTP de la RFC 6238 (HMAC-SHA1, six chiffres), comme une application d'authentification. */
export function codeTotp(secretBase32: string, pas: number): string {
  const compteur = Buffer.alloc(8);
  compteur.writeBigUInt64BE(BigInt(pas));
  const empreinte = createHmac('sha1', decoderBase32(secretBase32)).update(compteur).digest();
  const decalage = empreinte[empreinte.length - 1]! & 0x0f;
  const binaire = empreinte.readUInt32BE(decalage) & 0x7fffffff;
  return String(binaire % 1_000_000).padStart(6, '0');
}

/**
 * Réserve un pas TOTP encore jamais utilisé pour ce compte, entre tous les workers Playwright, et
 * renvoie son code. Le serveur refuse un pas déjà accepté : si le pas courant est déjà pris, le
 * test attend le suivant.
 *
 * Les réservations sont des fichiers vides créés en exclusif dans `test-results`, propre au projet
 * et ignoré par Git, plutôt que dans le dossier temporaire partagé du système.
 */
export async function codeTotpLibre(compte: string, secretBase32: string): Promise<string> {
  const dossier = resolve('test-results', 'reservations-totp');
  mkdirSync(dossier, { recursive: true, mode: 0o700 });
  for (;;) {
    const pas = Math.floor(Date.now() / DUREE_PAS_MS);
    try {
      closeSync(openSync(resolve(dossier, `${compte}-${pas}`), 'wx', 0o600));
      return codeTotp(secretBase32, pas);
    } catch (erreur) {
      if ((erreur as NodeJS.ErrnoException).code !== 'EEXIST') {
        throw erreur;
      }
      await new Promise((fin) => setTimeout(fin, (pas + 1) * DUREE_PAS_MS - Date.now() + 250));
    }
  }
}

/**
 * Saisit le code TOTP à l'étape de vérification. Une seule nouvelle tentative si un autre worker a
 * fait accepter un pas plus récent juste avant : le serveur refuse alors ce pas comme un rejeu.
 */
export async function saisirCodeTotp(page: Page, compte: string, secretBase32: string) {
  // Plusieurs workers se partagent un compte de démonstration : chacun peut attendre quelques pas.
  test.setTimeout(test.info().timeout + 150_000);
  for (let essai = 0; essai < 2; essai++) {
    await page.getByLabel('Code de vérification').fill(await codeTotpLibre(compte, secretBase32));
    const reponse = page.waitForResponse((r) =>
      r.url().endsWith('/api/v1/session/verification-mfa'),
    );
    await page.getByRole('button', { name: 'Vérifier' }).click();
    if ((await reponse).ok()) {
      return;
    }
  }
  throw new Error(`Second facteur refusé deux fois pour ${compte}`);
}

/**
 * Connexion complète. Pour un compte de démonstration à double authentification, le code est
 * calculé à partir de DENTAFLOW_DEMO_SECRET_TOTP. Pour un autre compte, le secret est fourni.
 */
export async function seConnecter(
  page: Page,
  identifiant: string,
  motDePasse: string,
  secretTotp?: string,
) {
  await page.goto('/connexion');
  await page.getByLabel('Identifiant').fill(identifiant);
  await page.getByLabel('Mot de passe').fill(motDePasse);
  const reponse = page.waitForResponse(
    (r) => r.url().endsWith('/api/v1/session') && r.request().method() === 'POST',
  );
  await page.getByRole('button', { name: 'Se connecter' }).click();
  const etat = (await (await reponse).json()) as { etape?: string };
  if (etat.etape !== 'MFA_A_VERIFIER') {
    return;
  }
  const secret = secretTotp ?? (COMPTES_DEMO_AVEC_MFA.has(identifiant) ? secretTotpDemo() : '');
  expect(secret, `secret TOTP de ${identifiant}`).not.toBe('');
  await expect(page.getByRole('heading', { name: 'Vérification en deux étapes' })).toBeVisible();
  await saisirCodeTotp(page, identifiant, secret);
}

export async function seDeconnecter(page: Page) {
  await page.getByRole('button', { name: 'Se déconnecter' }).click();
  await expect(page).toHaveURL('/connexion');
}

/** Suffixe aléatoire pour créer des comptes fictifs sans collision d'un test à l'autre. */
export function suffixe(): string {
  return Math.random().toString(36).slice(2, 10);
}
