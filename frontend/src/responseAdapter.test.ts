import test from 'node:test';
import assert from 'node:assert/strict';
import { createNoticeService } from './noticeService.ts';

test('development data envelope is unwrapped centrally before DTO validation', async () => {
  const service = createNoticeService({ noticeApiUrl: '/notices', requestApi: async () => new Response(JSON.stringify({ data: { items: [] } })) });
  assert.deepEqual(await service.getNotices(), []);
});

test('development payload error includes code and message without accepting a success DTO', async () => {
  const service = createNoticeService({ noticeApiUrl: '/notices', requestApi: async () => new Response(JSON.stringify({ payload: { code: 'UPSTREAM_FAILURE', message: '조회 중단' } }), { status: 503 }) });
  await assert.rejects(service.getNotices(), /UPSTREAM_FAILURE.*조회 중단/);
});

test('production requires an explicit platform adapter even with a host token provider', async () => {
  const { createGuestSession } = await import('./guestSession');
  const session = createGuestSession({ development: false, tokenProvider: async () => 'host-token',
    fetchApi: async () => new Response(JSON.stringify({ data: { userId: 'host' } })) });
  await assert.rejects(session.request('/data'), /platform response adapter.*CommonResponse/);
});
