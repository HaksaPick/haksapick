import type { Notice, Notification, NoticeService, ReadResult } from './types';
export function createNoticeActions(service: NoticeService, {
  setNotices, setAlerts, setStatus, setMessage, setSyncError = () => {},
}: { setNotices: (value: Notice[]) => void; setAlerts: (value: Notification[]) => void; setStatus: (value: string) => void; setMessage: (value: string) => void; setSyncError?: (value: string) => void }) {
  let alertsRequest = 0;
  let readRequest = 0;
  let refreshing = false;
  let refreshPending = false;
  let lifecycle = 0;
  let loading = false;
  let loadRequest = 0;

  async function load() {
    const load = ++loadRequest;
    loading = true;
    const request = ++alertsRequest;
    setStatus('loading');
    setMessage('');
    setSyncError('');
    try {
      const [notices, alerts] = await Promise.all([service.getNotices(), service.getNotifications()]);
      if (request !== alertsRequest) return;
      setNotices(notices);
      setAlerts(alerts);
      setStatus('ready');
    } catch {
      if (request === alertsRequest) setStatus('error');
    } finally {
      if (load === loadRequest) {
        loading = false;
        if (refreshPending) refresh();
      }
    }
  }

  async function refreshAlerts(background = false) {
    const request = ++alertsRequest;
    try {
      const next = await service.getNotifications();
      if (request !== alertsRequest) return false;
      setAlerts(next);
      setSyncError('');
      if (!background) {
        setStatus('ready');
        setMessage('');
      }
      return true;
    } catch {
      if (request === alertsRequest) {
        if (background) {
          setSyncError('알림 갱신에 실패했어요. 현재 목록은 이전 조회 결과예요. 다시 갱신해 주세요.');
        } else {
          setStatus('error');
          setMessage('최신 알림 상태를 확인하지 못했어요. 다시 불러와 주세요.');
        }
      }
      return false;
    }
  }

  async function refresh() {
    refreshPending = true;
    if (refreshing || loading) return false;
    refreshing = true;
    const startedIn = lifecycle;
    try {
      let applied;
      do {
        refreshPending = false;
        applied = await refreshAlerts(true);
      } while (refreshPending && !loading && startedIn === lifecycle);
      return applied;
    } finally {
      refreshing = false;
      if (refreshPending && !loading) refresh();
    }
  }

  async function read(id: string, markRead = service.markRead) {
    const startedIn = lifecycle;
    const request = ++readRequest;
    setMessage('');
    let result: ReadResult | undefined;
    let writeFailed = false;
    try {
      result = await markRead(id);
    } catch {
      writeFailed = true;
    }
    if (startedIn !== lifecycle) return;
    // 응답이 끊겼어도 서버에 저장됐을 수 있으므로 최신 상태를 다시 확인한다.
    const applied = await refreshAlerts();
    if (!applied || request !== readRequest) return;
    if (writeFailed) {
      setMessage('읽음 요청의 성공 여부를 확인하지 못했어요. 갱신된 상태를 확인하고 다시 시도해 주세요.');
    } else if (result && result.updatedCount !== 0) {
      setMessage(result.persisted
        ? '알림을 읽음 처리했어요.'
        : '읽음 처리했지만 브라우저 저장이 차단되어 재접속 시 유지되지 않을 수 있어요.');
    }
  }

  return {
    load,
    read,
    refresh,
    cancel() {
      lifecycle += 1;
      alertsRequest += 1;
      readRequest += 1;
      loadRequest += 1;
      loading = false;
      refreshPending = false;
    },
  };
}
