import type { Notice } from './types';

/**
 * 맞춤 공지 추천 분류(설계: docs/c-notes/02_추천분류표시_설계.md, 상태: 제안).
 * B 추천 기능 연결 전이라 분류 값과 originalBucket 필드는 B와 합의되지 않았다.
 */
export type TabBucket = 'recommend' | 'review' | 'ineligible';

export const BUCKET_TABS: { id: TabBucket; label: string; empty: string; itemsLabel: string }[] = [
  { id: 'recommend', label: '추천', empty: '추천 공지가 없어요', itemsLabel: '참고 사항' },
  { id: 'review', label: '확인 필요', empty: '확인이 필요한 공지가 없어요', itemsLabel: '확인할 내용' },
  { id: 'ineligible', label: '자격 미충족', empty: '자격 미충족 공지가 없어요', itemsLabel: '충족하지 못한 조건' },
];

const isTab = (value: unknown): value is TabBucket => BUCKET_TABS.some(t => t.id === value);

export interface BucketRow { notice: Notice; closed: boolean; itemsLabel: string }
export interface BucketView {
  /** 분류 정보가 하나도 없으면 false. 이때 화면은 기존 목록을 그대로 쓴다. */
  hasBuckets: boolean;
  tabs: Record<TabBucket, BucketRow[]>;
  /** 원래 분류를 모르는 마감 공지. 어느 탭이든 목록 맨 아래에 표시한다(D-3a 대체안). */
  closedGroup: BucketRow[];
}

function labelFor(bucket: TabBucket | null) {
  return BUCKET_TABS.find(t => t.id === bucket)?.itemsLabel ?? '참고 사항';
}

/**
 * 공지를 탭별로 나눈다.
 * - bucket이 없는 공지는 확인 필요로 둔다(추천이라고 단정하지 않음).
 * - 모르는 값(숨김 분류 excluded·not_relevant·analysis_error 포함)은 표시하지 않는다(D-4 프론트 방어).
 * - past는 includePast일 때만 표시한다(D-3). originalBucket이 있으면 그 탭, 없으면 맨 아래 묶음(D-3a).
 */
export function splitByBucket(notices: Notice[], includePast: boolean): BucketView {
  const tabs: Record<TabBucket, BucketRow[]> = { recommend: [], review: [], ineligible: [] };
  const closedGroup: BucketRow[] = [];
  const hasBuckets = notices.some(n => n.bucket != null);
  if (!hasBuckets) return { hasBuckets, tabs, closedGroup };

  for (const notice of notices) {
    const bucket = notice.bucket ?? 'review';
    if (isTab(bucket)) {
      tabs[bucket].push({ notice, closed: false, itemsLabel: labelFor(bucket) });
    } else if (bucket === 'past') {
      if (!includePast) continue;
      const original = isTab(notice.originalBucket) ? notice.originalBucket : null;
      const row = { notice, closed: true, itemsLabel: labelFor(original) };
      if (original) tabs[original].push(row); else closedGroup.push(row);
    }
  }
  return { hasBuckets, tabs, closedGroup };
}

/** 검증된 YYYY-MM-DD만 YYYY.MM.DD로 표시한다. 그 밖의 값은 표시하지 않는다. */
export function formatDeadline(value?: string | null): string {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value ?? '');
  if (!match) return '';
  const [, y, m, d] = match;
  const date = new Date(Date.UTC(+y, +m - 1, +d));
  if (date.getUTCFullYear() !== +y || date.getUTCMonth() !== +m - 1 || date.getUTCDate() !== +d) return '';
  return `${y}.${m}.${d}`;
}

const SOURCE = 'https://plus.cnu.ac.kr/html/kr/sub05/sub05_0501.html';
const base = (id: string, title: string, category: string, department: string, publishedAt: string) => ({
  id, title, category, department, publishedAt, sourceUrl: SOURCE, tags: [] as string[],
});

/** ?scenario=buckets 화면 확인용 예시 데이터. 실제 공지가 아니다. */
export const EXAMPLE_BUCKET_NOTICES: Notice[] = [
  { ...base('example-recommend-1', '[예시] 2026학년도 동계방학 국가근로장학생 신청 안내', '장학', '학생과', '2026-11-20T09:00:00+09:00'),
    bucket: 'recommend', reason: '관심 조건 “장학금”과 관련된 공지예요.', tags: ['장학금'] },
  { ...base('example-recommend-2', '[예시] 동계 계절학기 수강신청 일정 및 유의사항', '학사', '학사지원과', '2026-11-19T14:00:00+09:00'),
    bucket: 'recommend', reason: '관심 조건 “수강신청”과 관련된 공지예요.', tags: ['수강신청'] },
  { ...base('example-review-1', '[예시] 해외 단기연수 프로그램 참가자 모집', '국제', '국제교류본부', '2026-11-18T10:00:00+09:00'),
    bucket: 'review', reason: '관심 조건 “해외 연수”와 관련된 공지예요.',
    checkItems: ['지원 학년 조건이 공지에 명확하지 않아요.', '어학 성적 기준을 원문에서 확인해 주세요.'] },
  { ...base('example-review-2', '[예시] 학생 설계 공모전 안내', '행사', '학생과', '2026-11-17T11:00:00+09:00'),
    reason: '분류 정보가 없는 공지예요. 추천이라고 단정하지 않고 확인 필요로 표시해요.' },
  { ...base('example-ineligible-1', '[예시] 대학원 진학 예정자 장학금 안내', '장학', '대학원', '2026-11-16T09:30:00+09:00'),
    bucket: 'ineligible', reason: '관심 조건 “장학금”과 관련된 공지예요.',
    checkItems: ['4학년 재학생만 신청할 수 있어요.'] },
  { ...base('example-past-1', '[예시] 교내 근로장학생 2차 모집', '장학', '학생과', '2026-11-02T09:00:00+09:00'),
    bucket: 'past', originalBucket: 'recommend', deadline: '2026-11-14', reason: '관심 조건 “장학금”과 관련된 공지예요.' },
  { ...base('example-past-2', '[예시] 진로 상담 주간 신청', '취업', '취업지원과', '2026-10-28T09:00:00+09:00'),
    bucket: 'past', deadline: '2026-11-07', reason: '원래 분류 정보가 없는 마감 공지예요.',
    checkItems: ['신청 대상 학과가 원문에 명확하지 않았어요.'] },
  { ...base('example-hidden-1', '[예시] 화면에 보이면 안 되는 공지', '기타', '기타', '2026-11-15T09:00:00+09:00'),
    bucket: 'not_relevant' },
];
