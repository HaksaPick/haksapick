import test from 'node:test';
import assert from 'node:assert/strict';
import { startNotificationEvents } from './notificationEvents.ts';

const settle = () => new Promise(resolve => setTimeout(resolve, 10));
function harness(chunks = []) {
  let streamController; let requestSignal; let retry; let cleared;
  const calls = []; const states = []; let refreshes = 0;
  const stream = new ReadableStream({ start(controller) { streamController = controller; } });
  const request = async (url, options) => {
    calls.push(url); requestSignal = options.signal;
    return new Response(stream, { headers: { 'Content-Type': 'text/event-stream' } });
  };
  const timers = { setTimeout: callback => { retry = callback; return 7; }, clearTimeout: id => { cleared = id; } };
  const stop = startNotificationEvents(() => { refreshes++; }, state => states.push(state), { request, timers });
  for (const chunk of chunks) streamController.enqueue(chunk);
  return { stop, calls, states, get refreshes() { return refreshes; }, streamController,
    get signal() { return requestSignal; }, get retry() { return retry; }, get cleared() { return cleared; } };
}

test('authenticated fetch stream refreshes on connect and complete notifications-changed event', async () => {
  const h = harness(); await settle();
  assert.deepEqual(h.calls, ['/api/tools/haksapick/me/notifications/events']);
  h.streamController.enqueue(new TextEncoder().encode('event: notifications-changed\ndata: {}\n\n'));
  await settle();
  assert.equal(h.refreshes, 2);
  assert.deepEqual(h.states, ['connected']); h.stop();
});

test('UTF8 bytes, split CRLF, comments and event boundaries are parsed without premature refresh', async () => {
  const h = harness(); await settle();
  const bytes = new TextEncoder().encode(':안녕\r\nevent: notifications-changed\r\ndata: 한글\r\n\r\n');
  for (const byte of bytes.slice(0, -2)) h.streamController.enqueue(Uint8Array.of(byte));
  await settle(); assert.equal(h.refreshes, 1);
  for (const byte of bytes.slice(-2)) h.streamController.enqueue(Uint8Array.of(byte));
  await settle(); assert.equal(h.refreshes, 2); h.stop();
});

test('EOF shows reconnecting, refetches missed changes and reconnects using a new request', async () => {
  const h = harness(); await settle(); h.streamController.close(); await settle();
  assert.deepEqual(h.states, ['connected', 'reconnecting']);
  assert.equal(h.refreshes, 2);
  assert.equal(typeof h.retry, 'function');
  h.retry(); await settle(); assert.equal(h.calls.length, 2); h.stop();
});

test('stop aborts in-flight fetch and ignores late stream events', async () => {
  const h = harness(); await settle(); h.stop();
  assert.equal(h.signal.aborted, true);
  try { h.streamController.enqueue(new TextEncoder().encode('event: notifications-changed\ndata: {}\n\n')); } catch { /* cancelled */ }
  await settle(); assert.equal(h.refreshes, 1);
});

test('stop clears scheduled reconnect and stale callback cannot reconnect', async () => {
  const h = harness(); await settle(); h.streamController.close(); await settle();
  const retry = h.retry; h.stop(); retry(); await settle();
  assert.equal(h.cleared, 7); assert.equal(h.calls.length, 1);
});

test('HTTP authentication failure is retried through authenticated request, never EventSource', async () => {
  const states = []; let retry; let attempts = 0;
  const stop = startNotificationEvents(() => {}, state => states.push(state), {
    request: async () => { attempts++; return new Response('', { status: 401 }); },
    timers: { setTimeout: callback => { retry = callback; return 1; }, clearTimeout() {} },
  });
  await settle(); assert.deepEqual(states, ['reconnecting']); retry(); await settle();
  assert.equal(attempts, 2); stop();
});
