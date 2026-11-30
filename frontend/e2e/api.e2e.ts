import { expect, test } from '@playwright/test';

test.describe('API publique', () => {
  test('exige une session et répond avec un ProblemDetail et un code stable', async ({
    request,
  }) => {
    const reponse = await request.get('/api/v1/inconnue');

    expect(reponse.status()).toBe(401);
    expect(reponse.headers()['content-type']).toContain('application/problem+json');
    expect(await reponse.json()).toMatchObject({
      status: 401,
      code: 'IDENTITE_NON_AUTHENTIFIE',
    });
  });

  test('refuse une connexion sans jeton CSRF', async ({ request }) => {
    const reponse = await request.post('/api/v1/session', {
      data: { identifiant: 'inconnu.demo', motDePasse: 'phrase fictive quelconque' },
    });

    expect(reponse.status()).toBe(403);
    expect(await reponse.json()).toMatchObject({ code: 'IDENTITE_JETON_CSRF_INVALIDE' });
  });

  test('envoie les en-têtes de sécurité', async ({ request }) => {
    const reponse = await request.get('/');
    const entetes = reponse.headers();

    expect(entetes['content-security-policy']).toContain("script-src 'self'");
    expect(entetes['content-security-policy']).toContain("frame-ancestors 'none'");
    expect(entetes['x-content-type-options']).toBe('nosniff');
    expect(entetes['x-frame-options']).toBe('DENY');
    expect(entetes['referrer-policy']).toBe('same-origin');
  });

  test("indique l'état de santé de l'application", async ({ request }) => {
    const reponse = await request.get('/actuator/health');

    expect(reponse.ok()).toBe(true);
    expect(await reponse.json()).toMatchObject({ status: 'UP' });
  });
});
