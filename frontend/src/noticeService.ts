import type { Notice, Notification, NoticeService, ReadResult, RequestApi, ResponseAdapter } from './types';
import { developmentResponseAdapter, readResponse } from './responseAdapter';
import { EXAMPLE_BUCKET_NOTICES } from './noticeBuckets.ts';

export const NOTICE_API_URL = '/api/tools/haksapick/me/notices';
export const NOTIFICATION_API_URL = '/api/tools/haksapick/me/notifications';

/**
 * 공지·알림 API 호출. requestApi에는 Bearer를 붙이는 session.request를 넘긴다.
 * scenario: 'empty'·'error'는 화면 상태 확인용(?scenario=...)으로 서버를 호출하지 않는다.
 * 'buckets'는 맞춤 공지만 추천 분류 예시 데이터로 바꾼다(알림은 서버 조회).
 */
export function createNoticeService({
  scenario = 'normal', noticeApiUrl = NOTICE_API_URL, notificationApiUrl = NOTIFICATION_API_URL,
  requestApi = fetch, responseAdapter = developmentResponseAdapter,
}: {
  scenario?: string; noticeApiUrl?: string; notificationApiUrl?: string;
  requestApi?: RequestApi; responseAdapter?: ResponseAdapter;
} = {}): NoticeService {
  const check = () => {
    if (scenario === 'error') throw Error('데이터 조회에 실패했어요. 잠시 후 다시 시도해 주세요.');
  };
  const empty = scenario === 'empty';

  async function request<T>(url: string, method: string, message: string): Promise<T> {
    const response = await requestApi(url, { method });
    return await readResponse(response, responseAdapter, message) as T;
  }

  return {
    async getNotices() {
      check();
      if (empty) return [];
      if (scenario === 'buckets') return EXAMPLE_BUCKET_NOTICES.map(n => ({ ...n }));
      const body = await request<{ items?: Notice[] }>(noticeApiUrl, 'GET',
        '공지 조회에 실패했어요. 잠시 후 다시 시도해 주세요.');
      if (!Array.isArray(body?.items)) throw Error('공지 응답 형식이 올바르지 않아요.');
      return body.items;
    },
    async getNotifications() {
      check();
      if (empty) return [];
      const body = await request<{ items?: Notification[] }>(notificationApiUrl, 'GET', '알림 조회에 실패했어요.');
      if (!Array.isArray(body?.items)) throw Error('알림 응답 형식이 올바르지 않아요.');
      return body.items;
    },
    async markRead(id: string): Promise<ReadResult> {
      check();
      if (empty) throw Error('알림을 찾을 수 없어요.');
      const result = await request<{ id?: string; readAt?: string }>(
        `${notificationApiUrl}/${encodeURIComponent(id)}/read`, 'PATCH', '알림 읽음 처리에 실패했어요.');
      if (result?.id !== id || typeof result.readAt !== 'string' || !Number.isFinite(Date.parse(result.readAt))) {
        throw Error('읽음 응답 형식이 올바르지 않아요.');
      }
      return { ...result, persisted: true };
    },
    async markReadByNotice(noticeId: string): Promise<ReadResult> {
      check();
      if (empty) return { updatedCount: 0, persisted: true };
      const result = await request<{ updatedCount: number }>(
        `${notificationApiUrl}/by-notice/read?noticeId=${encodeURIComponent(noticeId)}`, 'PATCH',
        '연결된 알림 읽음 처리에 실패했어요.');
      if (!Number.isInteger(result?.updatedCount) || result.updatedCount < 0) {
        throw Error('읽음 응답 형식이 올바르지 않아요.');
      }
      return { updatedCount: result.updatedCount, persisted: true };
    },
  };
}
