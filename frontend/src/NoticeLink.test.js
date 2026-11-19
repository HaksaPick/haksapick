import test from 'node:test';
import assert from 'node:assert/strict';
import { createServer } from 'vite';

let NoticeLink;
let vite;

test.before(async () => {
  vite = await createServer({
    configFile: false, logLevel: 'silent',
    server: { middlewareMode: true, hmr: false },
  });
  ({ NoticeLink } = await vite.ssrLoadModule('/src/NoticeLink.jsx'));
});
test.after(async () => { await vite?.close(); });

test('원문 링크를 일반 클릭하면 읽음 작업을 실행한다', async () => {
  let reads = 0;
  const link = NoticeLink({ href: 'https://example.com/notice', onOpen: () => { reads += 1; }, children: '공지' });
  await link.props.onClick({ button: 0 });
  assert.equal(reads, 1);
});

test('원문 링크를 가운데 클릭해도 읽음 작업을 실행한다', async () => {
  let reads = 0;
  const link = NoticeLink({ href: 'https://example.com/notice', onOpen: () => { reads += 1; }, children: '공지' });
  await link.props.onAuxClick({ button: 1 });
  assert.equal(reads, 1);
});

test('오른쪽 버튼으로 메뉴를 여는 동작은 읽음 처리하지 않는다', async () => {
  let reads = 0;
  const link = NoticeLink({ href: 'https://example.com/notice', onOpen: () => { reads += 1; }, children: '공지' });
  await link.props.onAuxClick({ button: 2 });
  assert.equal(reads, 0);
});
