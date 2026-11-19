import test from 'node:test';
import assert from 'node:assert/strict';
import {
  badgeText, formatArrival, formatFull, formatPublished, parseRoute, routeHash, safeSourceUrl,
} from './display.ts';

test('빈 해시·알 수 없는 해시는 알림 전체로 해석한다', () => {
  assert.deepEqual(parseRoute(''), { page: 'notifications', filter: 'all' });
  assert.deepEqual(parseRoute('#unknown'), { page: 'notifications', filter: 'all' });
});

test('미확인 필터 해시를 해석하고 다시 만든다', () => {
  const route = parseRoute('#hpw-notifications?filter=unread');
  assert.deepEqual(route, { page: 'notifications', filter: 'unread' });
  assert.equal(routeHash(route), '#hpw-notifications?filter=unread');
  assert.equal(routeHash({ page: 'notices', filter: 'all' }), '#hpw-notices');
});

test('알림 화면이 아니면 필터를 무시한다', () => {
  assert.deepEqual(parseRoute('#hpw-notices?filter=unread'), { page: 'notices', filter: 'all' });
  assert.deepEqual(parseRoute('#hpw-preferences'), { page: 'preferences', filter: 'all' });
});

test('원문은 http/https 주소만 허용한다', () => {
  assert.equal(safeSourceUrl('https://plus.cnu.ac.kr/a'), 'https://plus.cnu.ac.kr/a');
  assert.equal(safeSourceUrl('http://example.com/'), 'http://example.com/');
  assert.equal(safeSourceUrl('ftp://example.com/a'), null);
  assert.equal(safeSourceUrl('javascript:alert(1)'), null);
  assert.equal(safeSourceUrl('/relative'), null);
  assert.equal(safeSourceUrl(''), null);
  assert.equal(safeSourceUrl(undefined), null);
});

test('배지는 0이면 숨기고 99를 넘으면 99+로 표시한다', () => {
  assert.equal(badgeText(0), '');
  assert.equal(badgeText(7), '7');
  assert.equal(badgeText(99), '99');
  assert.equal(badgeText(100), '99+');
});

test('알림 도착 시각은 오늘·어제·올해·다른 해를 구분한다', () => {
  const now = new Date('2026-11-19T12:00:00+09:00');
  assert.equal(formatArrival('2026-11-19T10:20:00+09:00', now), '오늘 10:20');
  assert.equal(formatArrival('2026-11-18T15:40:00+09:00', now), '어제 15:40');
  assert.equal(formatArrival('2026-11-16T11:00:00+09:00', now), '11.16 11:00');
  assert.equal(formatArrival('2025-12-31T23:05:00+09:00', now), '2025.12.31 23:05');
});

test('서울 기준 자정 근처의 UTC 시각도 서울 날짜로 판단한다', () => {
  const now = new Date('2026-11-19T00:30:00+09:00');
  assert.equal(formatArrival('2026-11-18T15:10:00Z', now), '오늘 00:10');
  assert.equal(formatArrival('2026-11-18T14:50:00Z', now), '어제 23:50');
});

test('게시일과 전체 시각을 형식화하고 잘못된 값은 null로 둔다', () => {
  assert.equal(formatPublished('2026-11-10T09:00:00+09:00'), '2026.11.10');
  assert.equal(formatFull('2026-11-10T09:05:00+09:00'), '2026년 11월 10일 09:05');
  assert.equal(formatPublished('not-a-date'), null);
  assert.equal(formatArrival(null), null);
  assert.equal(formatFull(undefined), null);
});
