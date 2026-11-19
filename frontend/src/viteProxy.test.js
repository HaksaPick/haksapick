import test from 'node:test';
import assert from 'node:assert/strict';
import { createServer as createHttpServer } from 'node:http';
import { once } from 'node:events';
import { createServer as createViteServer } from 'vite';
import config from '../vite.config.ts';

test('배포 자산 경로는 도구의 희망 하위 경로와 일치한다', () => {
  assert.equal(config.base, '/tools/haksapick/');
});

test('백엔드 SSE가 끊기면 개발 프록시도 브라우저 연결을 종료한다', async t => {
  let upstreamResponse;
  const upstream = createHttpServer((request, response) => {
    upstreamResponse = response;
    response.writeHead(200, { 'Content-Type': 'text/event-stream' });
    response.write('event:connected\ndata:ready\n\n');
  });
  upstream.listen(0, '127.0.0.1');
  await once(upstream, 'listening');
  const vite = await createViteServer({
    configFile: false,
    logLevel: 'silent',
    server: {
      host: '127.0.0.1', port: 15173, strictPort: false,
      proxy: { '/api': {
        ...config.server.proxy['/api'],
        target: `http://127.0.0.1:${upstream.address().port}`,
      } },
    },
  });
  const controller = new AbortController();
  let deadline;
  t.after(async () => {
    clearTimeout(deadline);
    controller.abort();
    upstream.closeAllConnections();
    await vite.close();
    await new Promise(resolve => upstream.close(resolve));
  });
  await vite.listen();
  const response = await fetch(
    `http://127.0.0.1:${vite.httpServer.address().port}/api/tools/haksapick/me/notifications/events`,
    { signal: controller.signal },
  );
  const reader = response.body.getReader();
  const first = await reader.read();
  assert.match(new TextDecoder().decode(first.value), /event:connected/);
  deadline = setTimeout(() => controller.abort(), 3000);
  upstreamResponse.destroy();
  const outcome = await reader.read().then(
    result => result.done ? 'closed' : 'still-open',
    error => error.name === 'AbortError' ? 'timed-out' : 'closed',
  );
  assert.equal(outcome, 'closed');
});
