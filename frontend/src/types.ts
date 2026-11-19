export interface Notice {
  id: string; title: string; category: string; department: string; publishedAt: string;
  sourceUrl: string; reason?: string | null; tags: string[];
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
