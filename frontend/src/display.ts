// 화면설계 v0.1의 표시 규칙(8·10절)과 해시 이동 규칙(3절)을 모은 순수 함수.

export type Page = 'notifications' | 'notices' | 'preferences';
export type Filter = 'all' | 'unread';
export interface Route { page: Page; filter: Filter }

const PAGE_HASH: Record<Page, string> = {
  notifications: '#hpw-notifications',
  notices: '#hpw-notices',
  preferences: '#hpw-preferences',
};

/** 빈 해시와 알 수 없는 해시는 P-01 알림 전체로 해석한다. */
export function parseRoute(hash: string): Route {
  const [path, query = ''] = hash.split('?');
  const page = (Object.keys(PAGE_HASH) as Page[]).find(key => PAGE_HASH[key] === path) ?? 'notifications';
  const filter = page === 'notifications' && new URLSearchParams(query).get('filter') === 'unread'
    ? 'unread' : 'all';
  return { page, filter };
}

export function routeHash({ page, filter }: Route): string {
  return page === 'notifications' && filter === 'unread'
    ? `${PAGE_HASH[page]}?filter=unread` : PAGE_HASH[page];
}

/** 원문은 http/https 주소만 링크로 연다. */
export function safeSourceUrl(value: unknown): string | null {
  if (typeof value !== 'string' || !value.trim()) return null;
  try {
    const url = new URL(value);
    return url.protocol === 'http:' || url.protocol === 'https:' ? url.href : null;
  } catch {
    return null;
  }
}

/** 시각 표시는 배지 99+, 접근성 이름은 실제 건수. 0이면 숨김. */
export function badgeText(count: number): string {
  return count <= 0 ? '' : count > 99 ? '99+' : String(count);
}

const ZONE = 'Asia/Seoul';
const parts = (date: Date) => Object.fromEntries(new Intl.DateTimeFormat('en-CA', {
  timeZone: ZONE, year: 'numeric', month: '2-digit', day: '2-digit',
  hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
}).formatToParts(date).map(p => [p.type, p.value]));

function valid(value: unknown): Date | null {
  if (typeof value !== 'string') return null;
  const date = new Date(value);
  return Number.isFinite(date.getTime()) ? date : null;
}

const dayKey = (p: Record<string, string>) => `${p.year}-${p.month}-${p.day}`;

/** 알림 도착: 오늘 HH:mm · 어제 HH:mm · 올해 MM.DD HH:mm · 다른 해 YYYY.MM.DD HH:mm */
export function formatArrival(value: unknown, now: Date = new Date()): string | null {
  const date = valid(value);
  if (!date) return null;
  const p = parts(date);
  const today = parts(now);
  const yesterday = parts(new Date(now.getTime() - 24 * 60 * 60 * 1000));
  const time = `${p.hour}:${p.minute}`;
  if (dayKey(p) === dayKey(today)) return `오늘 ${time}`;
  if (dayKey(p) === dayKey(yesterday)) return `어제 ${time}`;
  if (p.year === today.year) return `${p.month}.${p.day} ${time}`;
  return `${p.year}.${p.month}.${p.day} ${time}`;
}

/** 게시일: YYYY.MM.DD */
export function formatPublished(value: unknown): string | null {
  const date = valid(value);
  if (!date) return null;
  const p = parts(date);
  return `${p.year}.${p.month}.${p.day}`;
}

/** 접근성·툴팁용 전체 날짜·시간 */
export function formatFull(value: unknown): string | null {
  const date = valid(value);
  if (!date) return null;
  const p = parts(date);
  return `${p.year}년 ${p.month}월 ${p.day}일 ${p.hour}:${p.minute}`;
}
