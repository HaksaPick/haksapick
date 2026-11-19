import test from 'node:test';
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { once } from 'node:events';
import { createNoticeService } from './noticeService.ts';

async function startApi(t, status, body) {
  let requests = 0;
  const server = createServer((request, response) => {
    requests += 1;
    response.writeHead(status, { 'Content-Type': 'application/json' });
    response.end(JSON.stringify({ data: body }));
  });
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  t.after(() => new Promise(resolve => server.close(resolve)));
  return {
    url: `http://127.0.0.1:${server.address().port}/notices`,
    requestCount: () => requests,
  };
}

test('공지 API에서 받은 목록을 사용한다', async t => {
  const notice = {
    id: 'server-notice', title: '서버에서 받은 공지', category: '학사',
    department: '학사지원과', publishedAt: '2026-11-16T09:00:00+09:00',
    sourceUrl: 'https://example.com/notice', reason: 'API 연결 예시', tags: ['예시'],
  };
  const api = await startApi(t, 200, { items: [notice], totalCount: 1, nextCursor: null });
  const service = createNoticeService({ noticeApiUrl: api.url });
  assert.deepEqual(await service.getNotices(), [notice]);
  assert.equal(api.requestCount(), 1);
});

test('공지 API의 빈 목록을 그대로 반환한다', async t => {
  const api = await startApi(t, 200, { items: [], totalCount: 0, nextCursor: null });
  assert.deepEqual(await createNoticeService({ noticeApiUrl: api.url }).getNotices(), []);
});

test('공지 API의 실패 응답은 조회 오류로 전달한다', async t => {
  const api = await startApi(t, 500, { error: 'example failure' });
  await assert.rejects(
    createNoticeService({ noticeApiUrl: api.url }).getNotices(), /공지 조회/,
  );
});

test('공지 API의 목록 형식이 다르면 오류로 전달한다', async t => {
  const api = await startApi(t, 200, { items: null });
  await assert.rejects(
    createNoticeService({ noticeApiUrl: api.url }).getNotices(), /응답 형식/,
  );
});
