import test from 'node:test';
import assert from 'node:assert/strict';
import { createNoticeService } from './noticeService.ts';

const noServer = () => { throw Error('서버를 호출하면 안 돼요.'); };

test('빈 데이터 시나리오는 서버를 호출하지 않고 빈 목록을 준다', async () => {
  const empty = createNoticeService({ scenario: 'empty', requestApi: noServer });
  assert.deepEqual(await empty.getNotices(), []);
  assert.deepEqual(await empty.getNotifications(), []);
  assert.deepEqual(await empty.markReadByNotice('notice-1'), { updatedCount: 0, persisted: true });
});

test('조회 실패 시나리오는 모든 요청을 실패로 처리한다', async () => {
  const fail = createNoticeService({ scenario: 'error', requestApi: noServer });
  await assert.rejects(fail.getNotices(), /조회/);
  await assert.rejects(fail.getNotifications(), /조회/);
  await assert.rejects(fail.markRead('alert-1'), /조회/);
  await assert.rejects(fail.markReadByNotice('notice-1'), /조회/);
});
