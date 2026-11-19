import React from 'react';
import { createRoot } from 'react-dom/client';
import App from './App.tsx';
import './styles.css';

createRoot(document.getElementById('root')!).render(
  !import.meta.env.DEV && (!window.haksapickHost?.tokenProvider || !window.haksapickHost?.responseAdapter || !window.haksapickHost?.subscribeAuthChange)
    ? <main><p role="alert">Production host token provider, auth-change subscription and platform response adapter are required. CommonResponse integration is pending.</p></main>
    : <React.StrictMode><App /></React.StrictMode>,
);
