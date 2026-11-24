import React, { useState } from 'react';
import type { Notice } from '../types';
import { NoticeLink } from '../NoticeLink.tsx';
import { formatPublished, safeSourceUrl } from '../display.ts';
import { BUCKET_TABS, formatDeadline, splitByBucket, type BucketRow, type TabBucket } from '../noticeBuckets.ts';
import {
  EmptyState, LoadState, PageHeading, PageLink, PreferenceSummary, Reason, type PageProps,
} from '../components/common.tsx';

/**
 * P-02 맞춤 공지: 원문을 열면 그 공지에 연결된 모든 버전의 알림을 읽음 처리한다.
 * 공지에 추천 분류(bucket)가 있으면 분류 탭으로 나눠 보여 준다. 없으면 기존 목록 그대로다.
 */
export function NoticesPage(props: PageProps & { notices: Notice[]; readByNotice: (noticeId: string) => Promise<void> }) {
  const { ready, navLink, readOnce, notices, readByNotice } = props;
  // D-2·D-3b: 선택한 탭과 '지난 공지 포함'은 화면 안에서만 기억한다.
  const [tab, setTab] = useState<TabBucket>('recommend');
  const [includePast, setIncludePast] = useState(false);
  const view = splitByBucket(notices, includePast);

  function row({ notice: n, closed, itemsLabel }: BucketRow) {
    const url = safeSourceUrl(n.sourceUrl);
    const published = formatPublished(n.publishedAt);
    const title = n.title?.trim() || '제목 정보 없음';
    const deadline = closed ? formatDeadline(n.deadline) : '';
    const items = n.checkItems?.filter(item => item?.trim()) ?? [];
    return (
      <li key={n.id} className="hw-row">
        <p className="hw-meta">
          {closed && <span className="hw-closed">마감</span>}
          {n.category?.trim() && <span className="hw-topic">{n.category}</span>}
          <span>{n.department?.trim() || '출처 미확인'}</span>
          <span>{published ? <>게시 <time dateTime={n.publishedAt}>{published}</time></> : '게시일 확인 불가'}</span>
          {deadline && <span>마감 <time dateTime={n.deadline ?? undefined}>{deadline}</time></span>}
        </p>
        <h3 className="hw-title-wrap">
          {url ? (
            <NoticeLink className="hw-title" href={url}
              onOpen={() => readOnce(`notice:${n.id}`, () => readByNotice(n.id))}>{title}</NoticeLink>
          ) : <span className="hw-title">{title}</span>}
        </h3>
        {!url && <p className="hw-warn">원문 주소를 확인할 수 없어요.</p>}
        <Reason text={n.reason} />
        {items.length > 0 && (
          <div className="hw-check-items">
            <p>{itemsLabel}</p>
            <ul>{items.map((item, i) => <li key={i}>{item}</li>)}</ul>
          </div>
        )}
        {n.tags?.length > 0 && <p className="hw-tags">{n.tags.map(t => `#${t}`).join(' ')}</p>}
      </li>
    );
  }

  const plainRows = (list: Notice[]) => list.map(notice => row({ notice, closed: false, itemsLabel: '참고 사항' }));
  const emptyAll = (
    <EmptyState title="아직 맞는 공지가 없어요" description="관심 조건을 살펴보거나 조금 뒤에 다시 확인해 주세요."
      action={<PageLink className="hw-button" page="preferences" navLink={navLink}>관심 조건 살펴보기</PageLink>} />
  );

  const current = view.tabs[tab];
  const shownCount = view.hasBuckets ? current.length + view.closedGroup.length : notices.length;
  const currentTab = BUCKET_TABS.find(t => t.id === tab)!;

  function bucketList() {
    if (current.length === 0 && view.closedGroup.length === 0) {
      return (
        <EmptyState title={currentTab.empty} description="다른 분류를 살펴보거나 지난 공지를 포함해 보세요."
          action={<PageLink className="hw-button" page="preferences" navLink={navLink}>관심 조건 살펴보기</PageLink>} />
      );
    }
    return (
      <>
        {current.length > 0 && <ul className="hw-rows">{current.map(row)}</ul>}
        {view.closedGroup.length > 0 && (
          <section aria-label="마감된 공지">
            <h2 className="hw-group-title">마감된 공지</h2>
            <ul className="hw-rows">{view.closedGroup.map(row)}</ul>
          </section>
        )}
      </>
    );
  }

  return (
    <>
      <PageHeading headingRef={props.headingRef} title="맞춤 공지"
        lead="현재 관심 조건에 맞춰 모은 공지예요. 공지마다 게시일과 출처를 확인하세요." />
      {props.banners}
      <div className="hw-layout">
        <section className="hw-list-panel" aria-label="맞춤 공지 목록">
          <div className="hw-list-toolbar">
            {ready && view.hasBuckets ? (
              <div className="hw-filters" role="group" aria-label="추천 분류">
                {BUCKET_TABS.map(t => (
                  <button key={t.id} className="hw-filter" aria-pressed={tab === t.id} onClick={() => setTab(t.id)}>
                    {t.label} {view.tabs[t.id].length}
                  </button>
                ))}
              </div>
            ) : <span className="hw-total">게시일 최신순</span>}
            <span className="hw-toolbar-end">
              {ready && view.hasBuckets && (
                <label className="hw-check">
                  <input type="checkbox" checked={includePast} onChange={e => setIncludePast(e.target.checked)} />
                  지난 공지 포함
                </label>
              )}
              <span className="hw-total">공지 {ready ? shownCount : '—'}건</span>
            </span>
          </div>
          {LoadState(props) ?? (notices.length === 0 ? emptyAll
            : view.hasBuckets ? bucketList() : <ul className="hw-rows">{plainRows(notices)}</ul>)}
        </section>
        <PreferenceSummary navLink={navLink}
          info="같은 공지의 알림이 여러 번 도착할 수 있어요. 여기서 원문을 열면 연결된 알림을 함께 읽음으로 처리해요." />
      </div>
    </>
  );
}
