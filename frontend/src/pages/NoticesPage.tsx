import React from 'react';
import type { Notice } from '../types';
import { NoticeLink } from '../NoticeLink.tsx';
import { formatPublished, safeSourceUrl } from '../display.ts';
import {
  EmptyState, LoadState, PageHeading, PageLink, PreferenceSummary, Reason, type PageProps,
} from '../components/common.tsx';

/** P-02 맞춤 공지: 원문을 열면 그 공지에 연결된 모든 버전의 알림을 읽음 처리한다. */
export function NoticesPage(props: PageProps & { notices: Notice[]; readByNotice: (noticeId: string) => Promise<void> }) {
  const { ready, navLink, readOnce, notices, readByNotice } = props;

  function row(n: Notice) {
    const url = safeSourceUrl(n.sourceUrl);
    const published = formatPublished(n.publishedAt);
    const title = n.title?.trim() || '제목 정보 없음';
    return (
      <li key={n.id} className="hw-row">
        <p className="hw-meta">
          {n.category?.trim() && <span className="hw-topic">{n.category}</span>}
          <span>{n.department?.trim() || '출처 미확인'}</span>
          <span>{published ? <>게시 <time dateTime={n.publishedAt}>{published}</time></> : '게시일 확인 불가'}</span>
        </p>
        <h3 className="hw-title-wrap">
          {url ? (
            <NoticeLink className="hw-title" href={url}
              onOpen={() => readOnce(`notice:${n.id}`, () => readByNotice(n.id))}>{title}</NoticeLink>
          ) : <span className="hw-title">{title}</span>}
        </h3>
        {!url && <p className="hw-warn">원문 주소를 확인할 수 없어요.</p>}
        <Reason text={n.reason} />
        {n.tags?.length > 0 && <p className="hw-tags">{n.tags.map(t => `#${t}`).join(' ')}</p>}
      </li>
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
            <span className="hw-total">게시일 최신순</span>
            <span className="hw-total">공지 {ready ? notices.length : '—'}건</span>
          </div>
          {LoadState(props) ?? (notices.length > 0 ? <ul className="hw-rows">{notices.map(row)}</ul> : (
            <EmptyState title="아직 맞는 공지가 없어요" description="관심 조건을 살펴보거나 조금 뒤에 다시 확인해 주세요."
              action={<PageLink className="hw-button" page="preferences" navLink={navLink}>관심 조건 살펴보기</PageLink>} />
          ))}
        </section>
        <PreferenceSummary navLink={navLink}
          info="같은 공지의 알림이 여러 번 도착할 수 있어요. 여기서 원문을 열면 연결된 알림을 함께 읽음으로 처리해요." />
      </div>
    </>
  );
}
