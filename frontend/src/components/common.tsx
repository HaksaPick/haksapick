import React from 'react';
import { routeHash, type Page, type Route } from '../display.ts';

/** 각 페이지가 App에서 받는 공통 값. 데이터 조회·읽음 로직은 App이 소유한다. */
export interface PageProps {
  route: Route;
  status: string;
  ready: boolean;
  headingRef: React.RefObject<HTMLHeadingElement>;
  go: (route: Route) => void;
  navLink: (page: Page) => (event: React.MouseEvent) => void;
  /** 같은 key의 읽음 요청이 진행 중이면 무시한다. */
  readOnce: (key: string, run: () => Promise<unknown>) => void;
  pending: ReadonlySet<string>;
  load: () => void;
  banners: React.ReactNode;
}

export function PageLink({ page, navLink, className, children }: {
  page: Page; navLink: PageProps['navLink']; className?: string; children: React.ReactNode;
}) {
  return <a className={className} href={routeHash({ page, filter: 'all' })} onClick={navLink(page)}>{children}</a>;
}

export function PageHeading({ headingRef, title, lead }: {
  headingRef: PageProps['headingRef']; title: string; lead: string;
}) {
  return (
    <>
      <h1 className="hw-page-title" ref={headingRef} tabIndex={-1}>{title}</h1>
      <p className="hw-lead">{lead}</p>
    </>
  );
}

/** 처음 조회 중·실패 상태. 정상이면 null을 돌려 목록을 그리게 한다. */
export function LoadState({ status, load }: Pick<PageProps, 'status' | 'load'>) {
  if (status === 'loading') return <div className="hw-empty" role="status"><p>불러오는 중…</p></div>;
  if (status === 'error') {
    return (
      <div className="hw-empty" role="alert">
        <h2>데이터를 불러오지 못했어요.</h2>
        <p className="hw-muted">잠시 후 다시 시도해 주세요.</p>
        <button className="hw-button" onClick={load}>다시 시도</button>
      </div>
    );
  }
  return null;
}

export function EmptyState({ title, description, action }: {
  title: string; description: string; action: React.ReactNode;
}) {
  return (
    <div className="hw-empty">
      <h2>{title}</h2>
      <p className="hw-muted">{description}</p>
      {action}
    </div>
  );
}

/** 관심 조건 요약(C-05). 개인화 기능 연결 전에는 준비 중 안내만 표시한다. */
export function PreferenceSummary({ navLink, info }: { navLink: PageProps['navLink']; info: string }) {
  return (
    <aside className="hw-side" aria-label="관심 조건 요약">
      <section className="hw-summary">
        <h2>내 관심 조건</h2>
        <p className="hw-muted">관심 조건 기능을 준비하고 있어요. 연결되면 현재 적용 중인 조건이 여기에 표시돼요.</p>
        <PageLink className="hw-link" page="preferences" navLink={navLink}>관심 조건 살펴보기 →</PageLink>
      </section>
      <p className="hw-info">{info}</p>
    </aside>
  );
}

export function Reason({ text }: { text?: string | null }) {
  return text?.trim() ? <p className="hw-reason"><span aria-hidden="true">✦</span>{text}</p> : null;
}
