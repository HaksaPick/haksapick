import React from 'react';

export function NoticeLink({ href, onOpen, children, className }: {
  href: string; onOpen: () => unknown; children: React.ReactNode; className?: string;
}) {
  function handleAuxClick(event: React.MouseEvent<HTMLAnchorElement>) {
    if (event.button === 1) return onOpen();
  }

  return (
    <a href={href} target="_blank" rel="noreferrer" className={className}
      onClick={() => { onOpen(); }} onAuxClick={handleAuxClick}>
      {children}
      <span aria-hidden="true">{' ↗'}</span>
      <span className="hw-sr-only"> (새 탭에서 원문 열기)</span>
    </a>
  );
}
