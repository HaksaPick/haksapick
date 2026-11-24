import test from 'node:test';
import assert from 'node:assert/strict';
import { EXAMPLE_BUCKET_NOTICES, formatDeadline, splitByBucket } from './noticeBuckets.ts';
import { createNoticeService } from './noticeService.ts';
import type { Notice } from './types';

const notice = (id: string, extra: Partial<Notice> = {}): Notice => ({
  id, title: id, category: '학사', department: '학사지원과', publishedAt: '2026-11-20T09:00:00+09:00',
  sourceUrl: 'https://plus.cnu.ac.kr/', tags: [], ...extra,
});
const ids = (rows: { notice: Notice }[]) => rows.map(r => r.notice.id);

test('분류 정보가 하나도 없으면 탭 없이 기존 목록으로 표시한다', () => {
  const view = splitByBucket([notice('a'), notice('b')], true);
  assert.equal(view.hasBuckets, false);
  assert.deepEqual(ids(view.tabs.recommend), []);
});

test('분류별 탭으로 나누고 분류가 없는 공지는 확인 필요로 둔다', () => {
  const view = splitByBucket([
    notice('r', { bucket: 'recommend' }), notice('v', { bucket: 'review' }),
    notice('i', { bucket: 'ineligible' }), notice('none'),
  ], false);
  assert.equal(view.hasBuckets, true);
  assert.deepEqual(ids(view.tabs.recommend), ['r']);
  assert.deepEqual(ids(view.tabs.review), ['v', 'none']);
  assert.deepEqual(ids(view.tabs.ineligible), ['i']);
});

test('숨김 분류와 모르는 분류는 어느 탭에도 표시하지 않는다', () => {
  const view = splitByBucket(['excluded', 'not_relevant', 'analysis_error', 'something_new']
    .map(bucket => notice(bucket, { bucket })).concat(notice('r', { bucket: 'recommend' })), true);
  const all = [...view.tabs.recommend, ...view.tabs.review, ...view.tabs.ineligible, ...view.closedGroup];
  assert.deepEqual(ids(all), ['r']);
});

test('지난 공지는 포함을 선택했을 때만 원래 분류 탭에 마감으로 표시한다', () => {
  const list = [notice('p', { bucket: 'past', originalBucket: 'ineligible' }), notice('r', { bucket: 'recommend' })];
  assert.deepEqual(ids(splitByBucket(list, false).tabs.ineligible), []);
  const view = splitByBucket(list, true);
  assert.deepEqual(ids(view.tabs.ineligible), ['p']);
  assert.equal(view.tabs.ineligible[0].closed, true);
  assert.equal(view.tabs.ineligible[0].itemsLabel, '충족하지 못한 조건');
  assert.deepEqual(ids(view.closedGroup), []);
});

test('원래 분류를 모르는 지난 공지는 맨 아래 마감 묶음에 둔다', () => {
  const view = splitByBucket([
    notice('p1', { bucket: 'past' }), notice('p2', { bucket: 'past', originalBucket: 'excluded' }),
  ], true);
  assert.deepEqual(ids(view.closedGroup), ['p1', 'p2']);
  assert.deepEqual(ids(view.tabs.recommend), []);
});

test('마감일은 올바른 YYYY-MM-DD만 표시한다', () => {
  assert.equal(formatDeadline('2026-11-14'), '2026.11.14');
  assert.equal(formatDeadline('2026-02-30'), '');
  assert.equal(formatDeadline('2026-11-14T09:00:00+09:00'), '');
  assert.equal(formatDeadline(null), '');
});

test('예시 데이터 시나리오는 서버를 호출하지 않고 분류 예시를 준다', async () => {
  const service = createNoticeService({ scenario: 'buckets', requestApi: () => { throw Error('호출 금지'); } });
  const list = await service.getNotices();
  assert.equal(list.length, EXAMPLE_BUCKET_NOTICES.length);
  assert.ok(list.every(n => n.title.startsWith('[예시]')));
  const view = splitByBucket(list, true);
  assert.equal(view.tabs.recommend.length, 3);
  assert.equal(view.tabs.review.length, 2);
  assert.equal(view.tabs.ineligible.length, 1);
  assert.equal(view.closedGroup.length, 1);
});
