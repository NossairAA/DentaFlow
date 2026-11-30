import { expect, test } from '@playwright/test';

test.describe('API publique', () => {
  test('répond avec un ProblemDetail et un code stable pour une ressource inconnue', async ({
    request,
  }) => {
    const reponse = await request.get('/api/v1/inconnue');

    expect(reponse.status()).toBe(404);
    expect(reponse.headers()['content-type']).toContain('application/problem+json');
    expect(await reponse.json()).toMatchObject({
      status: 404,
      code: 'RESSOURCE_INTROUVABLE',
      detail: "La ressource demandée n'existe pas.",
    });
  });

  test("indique l'état de santé de l'application", async ({ request }) => {
    const reponse = await request.get('/actuator/health');

    expect(reponse.ok()).toBe(true);
    expect(await reponse.json()).toMatchObject({ status: 'UP' });
  });
});
