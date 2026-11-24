export interface Notice {
  id: string; title: string; category: string; department: string; publishedAt: string;
  sourceUrl: string; reason?: string | null; tags: string[];
  /** 추천 분류(제안, B 미합의). recommend·review·ineligible·past. 없으면 분류 없이 표시 */
  bucket?: string | null;
  /** 확인할 내용 또는 충족하지 못한 조건(사람이 읽는 문장) */
  checkItems?: string[] | null;
  /** 마감일 YYYY-MM-DD */
  deadline?: string | null;
  /** past일 때 마감 전 분류(제안, 필드 이름 B 미합의) */
  originalBucket?: string | null;
}
export interface Notification {
  id: string; noticeId: string; noticeVersion?: string; createdAt: string; readAt: string | null;
  notice?: Notice | null; reason?: string | null;
}
export interface ReadResult { id?: string; readAt?: string; updatedCount?: number; persisted: boolean }
export interface NoticeService {
  getNotices(): Promise<Notice[]>; getNotifications(): Promise<Notification[]>;
  markRead(id: string): Promise<ReadResult>; markReadByNotice(id: string): Promise<ReadResult>;
}
export type RequestApi = (url: string, options?: RequestInit) => Promise<Response>;
export interface ResponseAdapter {
  unwrap(body: unknown): unknown;
  error(body: unknown, fallback: string): Error;
}
export type TokenProvider = (options: { forceRefresh: boolean }) => Promise<string>;
export interface HostIntegration {
  tokenProvider: TokenProvider;
  responseAdapter: ResponseAdapter;
  subscribeAuthChange(listener: () => void): () => void;
}
declare global { interface Window { haksapickHost?: HostIntegration } }
