import test from 'node:test';
import assert from 'node:assert/strict';
import { developmentResponseAdapter } from './responseAdapter';
import { createGuestSession } from './guestSession.ts';

const value = (accessToken = 'first', userId = 'guest-one') => ({ accessToken, userId, guest: true, expiresAt: '2099-01-01T00:00:00Z' });
const json = (data, status = 200) => new Response(JSON.stringify({ data }), { status, headers: { 'Content-Type': 'application/json' } });

test('concurrent requests share dev POST bootstrap and send Bearer without CSRF or cookies', async () => {
  const calls = [];
  const session = createGuestSession({ development: true, fetchApi: async (url, options) => {
    calls.push({ url, options });
    return json(url.endsWith('/guest-sessions') ? value() : { items: [] });
  } });
  await Promise.all([session.request('/one'), session.request('/two')]);
  assert.equal(calls.filter(c => c.url.endsWith('/guest-sessions')).length, 1);
  assert.equal(calls[0].options.method, 'POST');
  assert.equal(calls[0].options.credentials, 'same-origin');
  for (const call of calls.slice(1)) {
    assert.equal(new Headers(call.options.headers).get('Authorization'), 'Bearer first');
    assert.equal(new Headers(call.options.headers).has('X-CSRF-Token'), false);
    assert.equal(call.options.credentials, 'omit');
  }
});

test('401 refreshes once; 403/500 never retry writes', async () => {
  for (const status of [401, 403, 500]) {
    let bootstraps = 0; let writes = 0;
    const session = createGuestSession({ development: true, fetchApi: async (url) => {
      if (url.endsWith('/guest-sessions')) return json(value(`token-${++bootstraps}`));
      writes++;
      return json({}, status);
    } });
    assert.equal((await session.request('/write', { method: 'PATCH' })).status, status);
    assert.equal(writes, status === 401 ? 2 : 1);
    assert.equal(bootstraps, status === 401 ? 2 : 1);
  }
});

test('failed or malformed bootstrap blocks data and can be retried', async () => {
  let attempts = 0; let data = 0;
  const session = createGuestSession({ development: true, fetchApi: async url => {
    if (!url.endsWith('/guest-sessions')) { data++; return json({}); }
    attempts++;
    return json(attempts === 1 ? { userId: 'invalid' } : value());
  } });
  await assert.rejects(session.request('/data'), /응답|response/);
  assert.equal(data, 0);
  await session.request('/data');
  assert.equal(attempts, 2);
});

test('production without host token provider fails clearly before a request', async () => {
  let calls = 0;
  const session = createGuestSession({ development: false, fetchApi: async () => { calls++; return json({}); } });
  await assert.rejects(session.request('/data'), /token provider/i);
  assert.equal(calls, 0);
});

test('host provider refresh validates GET me and reports subject changes before replay', async () => {
  let refreshed = false; const ids = []; const calls = [];
  const session = createGuestSession({ development: false, responseAdapter: developmentResponseAdapter, tokenProvider: async ({ forceRefresh }) => {
    if (forceRefresh) refreshed = true;
    return refreshed ? 'second' : 'first';
  }, onIdentityChange: id => ids.push(id), fetchApi: async (url, options) => {
    calls.push(url);
    const token = new Headers(options.headers).get('Authorization');
    if (url.endsWith('/me')) return json({ userId: token === 'Bearer first' ? 'user-1' : 'user-2' });
    return json({}, token === 'Bearer first' ? 401 : 200);
  } });
  assert.equal((await session.request('/data')).status, 200);
  assert.deepEqual(ids, ['user-1', 'user-2']);
  assert.equal(calls.filter(url => url.endsWith('/me')).length, 2);
});

test('simultaneous 401 responses share one renewal and keep both retries bounded', async () => {
  let bootstraps = 0; let writes = 0;
  const session = createGuestSession({ development: true, fetchApi: async (url, options) => {
    if (url.endsWith('/guest-sessions')) {
      await new Promise(resolve => setTimeout(resolve, 5));
      return json(value(`token-${++bootstraps}`));
    }
    writes++;
    return json({}, new Headers(options.headers).get('Authorization') === 'Bearer token-1' ? 401 : 200);
  } });
  const responses = await Promise.all([session.request('/one'), session.request('/two')]);
  assert.deepEqual(responses.map(response => response.status), [200, 200]);
  assert.equal(bootstraps, 2); assert.equal(writes, 4);
});

test('replacement subject cannot inherit a failed previous-subject read mutation', async () => {
  let bootstraps = 0; let writes = 0; const ids = [];
  const session = createGuestSession({ development: true, onIdentityChange: id => ids.push(id), fetchApi: async url => {
    if (url.endsWith('/guest-sessions')) return json(value(`token-${++bootstraps}`, `user-${bootstraps}`));
    writes++; return json({}, 401);
  } });
  await assert.rejects(session.request('/read', { method: 'PATCH' }), /사용자가 변경/);
  assert.deepEqual(ids, ['user-1', 'user-2']); assert.equal(writes, 1);
});

test('HTTP bootstrap failure blocks data and a later request can recover', async () => {
  let bootstraps = 0; let data = 0;
  const session = createGuestSession({ development: true, fetchApi: async url => {
    if (url.endsWith('/guest-sessions')) return ++bootstraps === 1 ? json({}, 503) : json(value());
    data++; return json({});
  } });
  await assert.rejects(session.request('/data'), /사용자 연결/);
  assert.equal(data, 0);
  await session.request('/data'); assert.equal(data, 1);
});

test('host token replacement is detected before sending the next request while old token remains valid', async () => {
  let token = 'first'; const ids = []; const sent = [];
  const session = createGuestSession({ development: false, responseAdapter: developmentResponseAdapter,
    tokenProvider: async () => token, onIdentityChange: id => ids.push(id),
    fetchApi: async (url, options) => {
      const authorization = new Headers(options.headers).get('Authorization');
      if (url.endsWith('/me')) return json({ userId: authorization === 'Bearer first' ? 'user-1' : 'user-2' });
      sent.push(authorization); return json({});
    } });
  await session.request('/data'); token = 'second'; await session.request('/data');
  assert.deepEqual(ids, ['user-1', 'user-2']);
  assert.deepEqual(sent, ['Bearer first', 'Bearer second']);
});

test('expired host token during initial me validation refreshes once before any user data request', async () => {
  const refreshes = []; let identityChecks = 0; let data = 0;
  const session = createGuestSession({ development: false, responseAdapter: developmentResponseAdapter,
    tokenProvider: async ({ forceRefresh }) => { refreshes.push(forceRefresh); return forceRefresh ? 'fresh' : 'expired'; },
    fetchApi: async (url, options) => {
      if (url.endsWith('/me')) {
        identityChecks++;
        return new Headers(options.headers).get('Authorization') === 'Bearer fresh' ? json({ userId: 'user' }) : json({}, 401);
      }
      data++; return json({});
    } });
  assert.equal((await session.request('/data')).status, 200);
  assert.deepEqual(refreshes, [false, true]); assert.equal(identityChecks, 2); assert.equal(data, 1);
});

test('an old-screen mutation is blocked on the first request after a valid host subject switch', async () => {
  let token = 'first'; let writes = 0;
  const session = createGuestSession({ development: false, responseAdapter: developmentResponseAdapter,
    tokenProvider: async () => token, fetchApi: async (url, options) => {
      if (url.endsWith('/me')) return json({ userId: new Headers(options.headers).get('Authorization') === 'Bearer first' ? 'A' : 'B' });
      if (options.method === 'PATCH') writes++;
      return json({});
    } });
  await session.request('/data'); token = 'second';
  await assert.rejects(session.request('/by-notice/read', { method: 'PATCH' }), /사용자가 변경/);
  assert.equal(writes, 0);
});

test('host sign-out clears the known identity before any new request can reuse it', async () => {
  let token = 'first'; const ids = [];
  const session = createGuestSession({ development: false, responseAdapter: developmentResponseAdapter,
    tokenProvider: async () => token, onIdentityChange: id => ids.push(id),
    fetchApi: async url => json(url.endsWith('/me') ? { userId: 'A' } : {}) });
  await session.request('/data'); token = '';
  await assert.rejects(session.request('/data'), /empty access token/);
  assert.deepEqual(ids, ['A', null]);
});

test('explicit host invalidation rejects a delayed old-user response and announces signed-out identity', async () => {
  let resolveData; const ids = [];
  const session = createGuestSession({ development: false, responseAdapter: developmentResponseAdapter,
    tokenProvider: async () => 'first', onIdentityChange: id => ids.push(id),
    fetchApi: async url => url.endsWith('/me') ? json({ userId: 'A' }) : await new Promise(resolve => { resolveData = resolve; }) });
  const request = session.request('/data');
  while (!resolveData) await new Promise(resolve => setImmediate(resolve));
  session.invalidate();
  resolveData(json({ private: 'old-user' }));
  await assert.rejects(request, /사용자가 변경/);
  assert.deepEqual(ids, ['A', null]);
});
