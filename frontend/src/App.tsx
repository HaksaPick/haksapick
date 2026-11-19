import React, { useEffect, useRef, useState } from 'react';
import { createNoticeService } from './noticeService.ts';
import { createNoticeActions } from './noticeActions.ts';
import { startNotificationEvents } from './notificationEvents.ts';
import { resolveResponseAdapter } from './responseAdapter';
import type { Notice, Notification } from './types';
import { createGuestSession } from './guestSession.ts';
import { badgeText, parseRoute, routeHash, type Page, type Route } from './display.ts';
import { PageLink, type PageProps } from './components/common.tsx';
import { NotificationsPage } from './pages/NotificationsPage.tsx';
import { NoticesPage } from './pages/NoticesPage.tsx';
import { PreferencesPage } from './pages/PreferencesPage.tsx';

/** 상단 메뉴. 새 화면은 여기와 아래 render의 분기에 추가한다. */
const PAGES: { page: Page; label: string }[] = [
  { page: 'notifications', label: '알림' },
  { page: 'notices', label: '맞춤 공지' },
  { page: 'preferences', label: '관심 조건' },
];

/**
 * 앱 셸: 인증 세션·데이터 조회·SSE·라우팅을 소유하고 각 페이지에 props로 내려준다.
 * 사용자 전환 시 이전 사용자 데이터를 즉시 지우는 처리(clearUserState)를 유지해야 한다.
 */
export default function App() {
  const [guestUserId, setGuestUserId] = useState<string | null>(null);
  const identityRef = useRef<string | null>();
  const actionsRef = useRef<ReturnType<typeof createNoticeActions>>();
  const pendingRef = useRef(new Set<string>());
  const [pending, setPending] = useState<ReadonlySet<string>>(new Set());
  const [session] = useState(() => createGuestSession({
    development: import.meta.env.DEV,
    tokenProvider: window.haksapickHost?.tokenProvider,
    responseAdapter: window.haksapickHost?.responseAdapter,
    onIdentityChange(id) {
      const changed = identityRef.current !== undefined && identityRef.current !== id;
      identityRef.current = id;
      setGuestUserId(id);
      if (changed) {
        actionsRef.current?.cancel();
        clearUserState();
        setStatus(id ? 'loading' : 'error');
        if (id) queueMicrotask(() => { void actionsRef.current?.load(); });
      }
    },
  }));
  const [service] = useState(() => createNoticeService({
    requestApi: session.request,
    responseAdapter: resolveResponseAdapter(import.meta.env.DEV, window.haksapickHost?.responseAdapter),
    scenario: new URLSearchParams(location.search).get('scenario') ?? 'normal',
  }));
  const [route, setRoute] = useState<Route>(() => parseRoute(location.hash));
  const [notices, setNotices] = useState<Notice[]>([]);
  const [alerts, setAlerts] = useState<Notification[]>([]);
  const [status, setStatus] = useState('loading');
  const [message, setMessage] = useState('');
  const [syncError, setSyncError] = useState('');
  const [connectionState, setConnectionState] = useState('connecting');
  const [actions] = useState(() => createNoticeActions(service, {
    setNotices, setAlerts, setStatus, setMessage, setSyncError,
  }));
  actionsRef.current = actions;
  const headingRef = useRef<HTMLHeadingElement>(null);
  const focusOnPageChange = useRef(false);

  function clearUserState() {
    setNotices([]); setAlerts([]); setMessage(''); setSyncError('');
    pendingRef.current = new Set();
    setPending(new Set());
  }

  useEffect(() => {
    actions.load();
    return actions.cancel;
  }, []);
  useEffect(() => window.haksapickHost?.subscribeAuthChange(() => {
    session.invalidate();
    actions.cancel();
    clearUserState();
    setStatus('loading');
    queueMicrotask(() => { void actions.load(); });
  }), [session, actions]);
  useEffect(() => {
    if (status === 'ready' && guestUserId) {
      return startNotificationEvents(actions.refresh, setConnectionState, { request: session.request });
    }
  }, [actions, status, guestUserId, session]);
  useEffect(() => {
    const sync = () => setRoute(parseRoute(location.hash));
    window.addEventListener('hashchange', sync);
    return () => window.removeEventListener('hashchange', sync);
  }, []);
  useEffect(() => {
    // 메뉴 이동 시 새 페이지 제목으로 초점을 옮긴다. 첫 진입에는 옮기지 않는다.
    if (focusOnPageChange.current) headingRef.current?.focus();
    focusOnPageChange.current = false;
  }, [route.page]);

  function go(next: Route) {
    if (next.page !== route.page) focusOnPageChange.current = true;
    setMessage('');
    const hash = routeHash(next);
    if (location.hash !== hash) location.hash = hash; else setRoute(next);
  }
  const navLink = (page: Page) => (event: React.MouseEvent) => {
    event.preventDefault();
    go({ page, filter: 'all' });
  };
  async function readOnce(key: string, run: () => Promise<unknown>) {
    if (pendingRef.current.has(key)) return;
    pendingRef.current.add(key);
    setPending(new Set(pendingRef.current));
    try {
      await run();
    } finally {
      pendingRef.current.delete(key);
      setPending(new Set(pendingRef.current));
    }
  }

  const ready = status === 'ready';
  const unread = alerts.filter(a => !a.readAt).length;
  const banners = (
    <>
      {syncError && (
        <div className="hw-banner hw-banner-error" role="alert">
          <p><strong>{syncError}</strong></p>
          <button className="hw-button" onClick={() => actions.refresh()}>다시 갱신</button>
        </div>
      )}
      {ready && connectionState === 'reconnecting' && (
        <div className="hw-banner" role="status">
          <p>실시간 알림 연결을 다시 시도하고 있어요.</p>
          <button className="hw-button" onClick={() => actions.refresh()}>새로고침</button>
        </div>
      )}
      <p className="hw-message" role="status" aria-live="polite">{message}</p>
    </>
  );
  const pageProps: PageProps = {
    route, status, ready, headingRef, go, navLink, readOnce, pending, load: actions.load, banners,
  };
  const badge = ready ? badgeText(unread) : '';

  return (
    <div className="hw-product">
      <header className="hw-header">
        <PageLink className="hw-brand" page="notifications" navLink={navLink}>
          <span className="hw-mark" aria-hidden="true">H</span>
          <span>HaksaPick<small>나에게 맞는 학교 소식</small></span>
        </PageLink>
        <nav className="hw-nav" aria-label="주 메뉴">
          {PAGES.map(({ page, label }) => (
            <a key={page} href={routeHash({ page, filter: 'all' })} onClick={navLink(page)}
              aria-current={route.page === page ? 'page' : undefined}>
              {label}
              {page === 'notifications' && badge && (
                <span className="hw-nav-count" aria-label={`미확인 ${unread}건`}>{badge}</span>
              )}
            </a>
          ))}
        </nav>
      </header>
      <main id="hw-main">
        {route.page === 'notifications' ? (
          <NotificationsPage {...pageProps} alerts={alerts} read={id => actions.read(id)} />
        ) : route.page === 'notices' ? (
          <NoticesPage {...pageProps} notices={notices}
            readByNotice={id => actions.read(id, service.markReadByNotice)} />
        ) : <PreferencesPage {...pageProps} />}
      </main>
      <footer className="hw-footer">
        <p>학교 게시판의 공지를 관심 조건에 맞춰 모아봅니다.</p>
        {import.meta.env.DEV && (
          <p>개발용 게스트로 이용 중이에요. 공지는 예시 데이터이며 알림과 읽음 기록은 서버에 저장돼요. 연결 쿠키를 지우면 새 게스트로 시작해요.</p>
        )}
      </footer>
    </div>
  );
}
