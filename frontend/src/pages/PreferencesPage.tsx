import React from 'react';
import { PageHeading, PageLink, type PageProps } from '../components/common.tsx';

/**
 * P-03 관심 조건. 대화·조건 적용은 개인화 담당 API가 확정되면 이 파일에 구현한다.
 * 화면설계서 7절·9절(V-14~V-18) 참고. 시안의 키워드 예시 처리·즉시 저장 성공을 복사하지 않는다.
 */
export function PreferencesPage({ headingRef, navLink }: PageProps) {
  return (
    <>
      <PageHeading headingRef={headingRef} title="관심 조건" lead="대화로 관심 있는 학교 소식을 정리하고 확인한 뒤 적용해요." />
      <section className="hw-list-panel hw-chat-start" aria-label="관심 조건 안내">
        <div className="hw-empty">
          <h2>관심 조건 기능을 준비하고 있어요</h2>
          <p className="hw-muted">대화로 조건을 설정하는 기능은 개인화 기능과 연결한 뒤 제공돼요. 지금은 도착한 알림과 맞춤 공지를 확인할 수 있어요.</p>
          <div className="hw-actions">
            <PageLink className="hw-button hw-primary" page="notifications" navLink={navLink}>알림 보기</PageLink>
            <PageLink className="hw-button" page="notices" navLink={navLink}>맞춤 공지 보기</PageLink>
          </div>
        </div>
      </section>
    </>
  );
}
