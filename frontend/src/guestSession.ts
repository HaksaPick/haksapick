import { developmentResponseAdapter, readResponse, resolveResponseAdapter } from './responseAdapter';
import type { RequestApi, ResponseAdapter, TokenProvider } from './types';
export const API_BASE = '/api/tools/haksapick';
interface Options {
  development?: boolean; tokenProvider?: TokenProvider; responseAdapter?: ResponseAdapter;
  sessionApiUrl?: string; identityApiUrl?: string; fetchApi?: RequestApi;
  onIdentityChange?: (userId: string | null) => void;
}
interface Session { accessToken: string; userId: string }

export function createGuestSession({ development = false, tokenProvider, responseAdapter,
  sessionApiUrl = `${API_BASE}/dev/guest-sessions`, identityApiUrl = `${API_BASE}/me`,
  fetchApi = fetch, onIdentityChange = () => {},
}: Options = {}) {
  let pending: Promise<Session> | undefined;
  let cached: Session | undefined;
  let refreshing = false;
  let userId: string | undefined;
  let generation = 0;
  let invalidation = 0;
  const adapter = () => resolveResponseAdapter(development, responseAdapter);
  function invalidate() {
    invalidation++; generation++; cached = undefined; pending = undefined; refreshing = false;
    if (userId !== undefined) { userId = undefined; onIdentityChange(null); }
  }
  function notify(session: Session) {
    if (userId !== session.userId) { userId = session.userId; generation++; onIdentityChange(userId); }
    return session;
  }
  function load(forceRefresh = false): Promise<Session> {
    if (pending) {
      if (!forceRefresh || refreshing) return pending;
      return pending.then(() => load(true));
    }
    if (!tokenProvider && cached && !forceRefresh) return Promise.resolve(cached);
    refreshing = forceRefresh;
    const startedInvalidation = invalidation;
    function accept(session: Session) {
      if (startedInvalidation !== invalidation) throw Error('사용자가 변경되어 요청을 다시 확인해야 해요.');
      cached = session;
      return notify(session);
    }
    const task = (async () => {
      if (!tokenProvider && !development) throw Error('Production host token provider is required.');
      if (tokenProvider) {
        let accessToken = await tokenProvider({ forceRefresh });
        if (!accessToken?.trim()) throw Error('Host token provider returned an empty access token.');
        if (!forceRefresh && cached?.accessToken === accessToken) return accept(cached);
        const getIdentity = () => fetchApi(identityApiUrl, {
          headers: { Authorization: `Bearer ${accessToken}` }, credentials: 'omit', cache: 'no-store',
        });
        let response = await getIdentity();
        if (response.status === 401 && !forceRefresh) {
          await response.body?.cancel();
          accessToken = await tokenProvider({ forceRefresh: true });
          if (!accessToken?.trim()) throw Error('Host token provider returned an empty access token.');
          response = await getIdentity();
        }
        const identity = await readResponse(response, adapter(), '사용자 확인에 실패했어요.') as { userId?: unknown };
        if (typeof identity?.userId !== 'string' || !identity.userId) throw Error('사용자 응답 형식이 올바르지 않아요.');
        return accept({ accessToken, userId: identity.userId });
      }
      const response = await fetchApi(sessionApiUrl, { method: 'POST', credentials: 'same-origin', cache: 'no-store' });
      const session = await readResponse(response, responseAdapter ?? developmentResponseAdapter,
        '사용자 연결을 확인하지 못했어요.') as { accessToken?: unknown; userId?: unknown; expiresAt?: unknown; guest?: unknown };
      if (typeof session?.accessToken !== 'string' || !session.accessToken
        || typeof session.userId !== 'string' || !session.userId || session.guest !== true
        || typeof session.expiresAt !== 'string' || !Number.isFinite(Date.parse(session.expiresAt))
        || Date.parse(session.expiresAt) <= Date.now()) throw Error('사용자 응답 형식이 올바르지 않아요.');
      return accept({ accessToken: session.accessToken, userId: session.userId });
    })().catch(error => {
      if (startedInvalidation === invalidation) invalidate();
      throw error;
    });
    pending = task;
    const clear = () => { if (pending === task) { pending = undefined; refreshing = false; } };
    void task.then(clear, clear);
    return task;
  }
  async function send(url: string, options: RequestInit, session: Session) {
    const headers = new Headers(options.headers);
    headers.set('Authorization', `Bearer ${session.accessToken}`);
    headers.delete('X-CSRF-Token');
    return fetchApi(url, { ...options, headers, credentials: 'omit' });
  }
  return {
    invalidate,
    async request(url: string, options: RequestInit = {}) {
      if (options.signal?.aborted) throw new DOMException('Aborted', 'AbortError');
      const knownUser = userId;
      const startedIn = generation;
      const startedInvalidation = invalidation;
      const mutation = !['GET', 'HEAD', 'OPTIONS'].includes((options.method ?? 'GET').toUpperCase());
      const initial = await load();
      if (startedInvalidation !== invalidation || (mutation && knownUser !== undefined && startedIn !== generation)) {
        throw Error('사용자가 변경되어 읽음 요청을 다시 확인해야 해요.');
      }
      const response = await send(url, options, initial);
      if (startedInvalidation !== invalidation || initial.userId !== userId) {
        await response.body?.cancel();
        throw Error('사용자가 변경되어 요청을 다시 확인해야 해요.');
      }
      if (response.status !== 401) return response;
      await response.body?.cancel();
      const latest = await load();
      const renewed = latest !== initial ? latest : await load(true);
      if (options.signal?.aborted) throw new DOMException('Aborted', 'AbortError');
      // Never replay a mutation under a replacement subject. The UI clears and reloads.
      if (mutation && initial.userId !== renewed.userId) {
        throw Error('사용자가 변경되어 읽음 요청을 다시 확인해야 해요.');
      }
      const retried = await send(url, options, renewed);
      if (startedInvalidation !== invalidation || renewed.userId !== userId) {
        await retried.body?.cancel();
        throw Error('사용자가 변경되어 요청을 다시 확인해야 해요.');
      }
      return retried;
    },
  };
}
