import React from 'react';
import type { Notification } from '../types';
import { NoticeLink } from '../NoticeLink.tsx';
import { formatArrival, formatFull, safeSourceUrl, type Filter } from '../display.ts';
import {
  EmptyState, LoadState, PageHeading, PageLink, PreferenceSummary, Reason, type PageProps,
} from '../components/common.tsx';

/** P-01 알림: 전체·미확인 필터, 개별 알림 읽음. */
export function NotificationsPage(props: PageProps & { alerts: Notification[]; read: (id: string) => Promise<void> }) {
  const { route, ready, go, navLink, readOnce, pending, alerts, read } = props;
  const visible = route.filter === 'unread' ? alerts.filter(a => !a.readAt) : alerts;

  const filterButton = (filter: Filter, label: string) => (
    <button className="hw-filter" aria-pressed={route.filter === filter}
      onClick={() => go({ page: 'notifications', filter })}>{label}</button>
  );

  function row(a: Notification) {
    const url = safeSourceUrl(a.notice?.sourceUrl);
    const key = `alert:${a.id}`;
    const busy = pending.has(key);
    const title = a.notice?.title?.trim() || '제목 정보 없음';
    const arrival = formatArrival(a.createdAt);
    const markRead = () => readOnce(key, () => read(a.id));
    return (
      <li key={a.id} className="hw-row">
        <p className="hw-meta">
          {a.readAt ? <span>읽음</span> : <span className="hw-new"><span aria-hidden="true">● </span>미확인</span>}
          <span>알림 도착 {arrival
            ? <time dateTime={a.createdAt} title={formatFull(a.createdAt) ?? undefined}>{arrival}</time>
            : '시각 확인 불가'}</span>
          {a.notice && <span>{a.notice.department?.trim() || '출처 미확인'}</span>}
          {a.noticeVersion && <span aria-label={`공지 버전 ${a.noticeVersion}`}>{a.noticeVersion}</span>}
        </p>
        <div className="hw-title-row">
          <h3 className="hw-title-wrap">
            {!a.notice ? <span className="hw-title">공지 정보를 확인할 수 없어요.</span>
              : url ? <NoticeLink className="hw-title" href={url} onOpen={markRead}>{title}</NoticeLink>
                : <span className="hw-title">{title}</span>}
          </h3>
          {!a.readAt && (
            <button className="hw-read" disabled={busy} onClick={markRead}
              aria-label={busy ? undefined : `${a.notice?.title ?? '공지 정보가 없는 알림'} 읽음 처리`}>
              {busy ? '확인 중…' : '읽음 처리'}
            </button>
          )}
        </div>
        {a.notice && !url && <p className="hw-warn">원문 주소를 확인할 수 없어요.</p>}
        <Reason text={a.reason} />
      </li>
    );
  }

  const list = visible.length > 0 ? <ul className="hw-rows">{visible.map(row)}</ul>
    : route.filter === 'unread' ? (
      <EmptyState title="미확인 알림이 없어요" description="도착한 알림을 모두 확인했어요."
        action={<button className="hw-button" onClick={() => go({ page: 'notifications', filter: 'all' })}>전체 알림 보기</button>} />
    ) : (
      <EmptyState title="아직 도착한 알림이 없어요" description="관심 조건에 맞는 새 공지가 오면 여기에 알려드릴게요."
        action={<PageLink className="hw-button" page="notices" navLink={navLink}>맞춤 공지 보기</PageLink>} />
    );

  return (
    <>
      <PageHeading headingRef={props.headingRef} title="알림" lead="도착한 소식과 확인한 기록을 한곳에서 살펴보세요." />
      {props.banners}
      <div className="hw-layout">
        <section className="hw-list-panel" aria-label="알림 목록">
          <div className="hw-list-toolbar">
            <div className="hw-filters" role="group" aria-label="알림 필터">
              {filterButton('all', '전체')}
              {filterButton('unread', '미확인')}
            </div>
            <span className="hw-total">알림 {ready ? visible.length : '—'}건</span>
          </div>
          {LoadState(props) ?? list}
        </section>
        <PreferenceSummary navLink={navLink} info="읽은 알림도 기록에 남아요. 원문을 열면 해당 알림을 읽음으로 처리해요." />
      </div>
    </>
  );
}
