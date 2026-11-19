import test from 'node:test';
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { once } from 'node:events';
import { createNoticeService } from './noticeService.ts';

const READ_AT = '2026-11-17T05:00:00Z';
const notification = {
  id: 'server-alert', noticeId: 'notice-1', noticeVersion: 'v2',
  createdAt: '2026-11-17T04:00:00Z', readAt: null, notice: null,
};

async function startApi(t, handler) {
  const server = createServer(handler);
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  t.after(() => new Promise(resolve => server.close(resolve)));
  return `http://127.0.0.1:${server.address().port}/notifications`;
}

function json(response, status, body) {
  response.writeHead(status, { 'Content-Type': 'application/json' });
  response.end(JSON.stringify({ data: body }));
}

test('서버 알림을 가져오며 공지가 없는 기록도 유지한다', async t => {
  const url = await startApi(t, (request, response) => {
    if (request.method === 'GET' && request.url === '/notifications') {
      json(response, 200, { items: [notification], totalCount: 1, nextCursor: null });
    } else json(response, 404, {});
  });
  const service = createNoticeService({ notificationApiUrl: url });
  assert.deepEqual(await service.getNotifications(), [notification]);
});

test('서버 알림의 빈 목록을 유지한다', async t => {
  const url = await startApi(t, (request, response) => {
    json(response, 200, { items: [], totalCount: 0, nextCursor: null });
  });
  assert.deepEqual(await createNoticeService({ notificationApiUrl: url }).getNotifications(), []);
});

test('읽음 요청 후 서비스를 다시 만들어도 서버의 읽음 상태를 가져온다', async t => {
  let readAt = null;
  const url = await startApi(t, (request, response) => {
    if (request.method === 'PATCH' && request.url === '/notifications/server-alert/read') {
      readAt ??= READ_AT;
      json(response, 200, { id: 'server-alert', readAt });
    } else if (request.method === 'GET' && request.url === '/notifications') {
      json(response, 200, { items: [{ ...notification, readAt }], totalCount: 1, nextCursor: null });
    } else json(response, 404, {});
  });
  const service = createNoticeService({ notificationApiUrl: url });
  assert.deepEqual(await service.markRead('server-alert'), {
    id: 'server-alert', readAt: READ_AT, persisted: true,
  });
  assert.equal((await service.markRead('server-alert')).readAt, READ_AT);
  const restored = await createNoticeService({ notificationApiUrl: url }).getNotifications();
  assert.equal(restored[0].readAt, READ_AT);
});

test('구분자가 포함된 공지 ID를 쿼리 값으로 일괄 읽음 API에 전달한다', async t => {
  const url = await startApi(t, (request, response) => {
    if (request.method === 'PATCH' && request.url === '/notifications/by-notice/read?noticeId=board%2Fnotice%20%231') {
      json(response, 200, { updatedCount: 2 });
    } else json(response, 404, {});
  });
  assert.deepEqual(await createNoticeService({ notificationApiUrl: url }).markReadByNotice('board/notice #1'), {
    updatedCount: 2, persisted: true,
  });
});

test('점으로 된 공지 ID도 URL 경로 정규화 없이 전달한다', async t => {
  const url = await startApi(t, (request, response) => {
    if (request.method === 'PATCH' && request.url === '/notifications/by-notice/read?noticeId=..') {
      json(response, 200, { updatedCount: 1 });
    } else json(response, 404, {});
  });
  assert.deepEqual(await createNoticeService({ notificationApiUrl: url }).markReadByNotice('..'), {
    updatedCount: 1, persisted: true,
  });
});

test('서버 읽음 실패 시 브라우저 읽음 기록을 만들지 않는다', async t => {
  const url = await startApi(t, (request, response) => json(response, 503, {}));
  let writes = 0;
  const service = createNoticeService({
    notificationApiUrl: url,
    storage: { getItem: () => null, setItem: () => { writes += 1; } },
  });
  await assert.rejects(service.getNotifications(), /알림 조회/);
  await assert.rejects(service.markRead('server-alert'), /읽음/);
  await assert.rejects(service.markReadByNotice('notice-1'), /읽음/);
  assert.equal(writes, 0);
});

test('잘못된 알림 API 응답을 성공으로 처리하지 않는다', async t => {
  const url = await startApi(t, (request, response) => json(response, 200, {}));
  const service = createNoticeService({ notificationApiUrl: url });
  await assert.rejects(service.getNotifications(), /응답 형식/);
  await assert.rejects(service.markRead('server-alert'), /응답 형식/);
  await assert.rejects(service.markReadByNotice('notice-1'), /응답 형식/);
});

test('서버 모드에서도 빈 데이터 시나리오는 서버 상태를 변경하지 않는다', async t => {
  let requests = 0;
  const url = await startApi(t, (request, response) => {
    requests += 1;
    json(response, 500, {});
  });
  const service = createNoticeService({ notificationApiUrl: url, scenario: 'empty' });
  assert.deepEqual(await service.getNotifications(), []);
  assert.deepEqual(await service.markReadByNotice('notice-1'), { updatedCount: 0, persisted: true });
  assert.equal(requests, 0);
});
