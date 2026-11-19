import { API_BASE } from './guestSession';
import type { RequestApi } from './types';
interface TimerApi { setTimeout(callback: () => void, delay: number): ReturnType<typeof setTimeout>; clearTimeout(id?: ReturnType<typeof setTimeout>): void }
interface Options { request: RequestApi; timers?: TimerApi; retryMs?: number }

export function startNotificationEvents(
  refresh: () => unknown, setConnectionState: (state: string) => void,
  { request, timers = globalThis, retryMs = 3000 }: Options,
) {
  let stopped = false;
  let retry: ReturnType<typeof setTimeout> | undefined;
  let controller: AbortController | undefined;
  let reader: ReadableStreamDefaultReader<Uint8Array> | undefined;
  const refetch = () => { if (!stopped) void Promise.resolve(refresh()).catch(() => {}); };
  async function connect() {
    if (stopped) return;
    controller = new AbortController();
    try {
      const response = await request(`${API_BASE}/me/notifications/events`, {
        headers: { Accept: 'text/event-stream' }, cache: 'no-store', signal: controller.signal,
      });
      if (stopped) { await response.body?.cancel(); return; }
      if (!response.ok || !response.headers.get('content-type')?.startsWith('text/event-stream') || !response.body) {
        await response.body?.cancel(); throw Error('SSE connection unavailable');
      }
      setConnectionState('connected'); refetch();
      reader = response.body.getReader();
      const decoder = new TextDecoder();
      let buffer = ''; let event = ''; let hasData = false;
      const line = (text: string) => {
        if (!text) {
          if (event === 'notifications-changed' && hasData) refetch();
          event = ''; hasData = false; return;
        }
        if (text.startsWith(':')) return;
        const colon = text.indexOf(':');
        const field = colon < 0 ? text : text.slice(0, colon);
        const value = colon < 0 ? '' : text.slice(colon + 1).replace(/^ /, '');
        if (field === 'event') event = value;
        if (field === 'data') hasData = true;
      };
      const consume = (final = false) => {
        let start = 0;
        for (let i = 0; i < buffer.length; i++) {
          if (buffer[i] !== '\r' && buffer[i] !== '\n') continue;
          if (buffer[i] === '\r' && i + 1 === buffer.length && !final) break;
          line(buffer.slice(start, i));
          if (buffer[i] === '\r' && buffer[i + 1] === '\n') i++;
          start = i + 1;
        }
        buffer = buffer.slice(start);
      };
      while (!stopped) {
        const chunk = await reader.read();
        if (stopped) break;
        buffer += decoder.decode(chunk.value, { stream: !chunk.done });
        consume(chunk.done);
        if (chunk.done) break;
      }
    } catch { /* Connection and token expiry recover through the authenticated request. */ }
    finally {
      reader?.releaseLock(); reader = undefined;
      if (!stopped) {
        setConnectionState('reconnecting'); refetch();
        retry = timers.setTimeout(() => { void connect(); }, retryMs);
      }
    }
  }
  void connect();
  return () => {
    stopped = true; timers.clearTimeout(retry); controller?.abort();
    void reader?.cancel().catch(() => {});
  };
}
