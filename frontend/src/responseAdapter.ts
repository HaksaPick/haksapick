import type { ResponseAdapter } from './types';

function record(value: unknown): value is Record<string, unknown> {
  return !!value && typeof value === 'object' && !Array.isArray(value);
}

// Development transport only. Replace through the host adapter once the platform
// supplies its exact CommonResponse contract; this is not that contract.
export const developmentResponseAdapter: ResponseAdapter = {
  unwrap(body) {
    if (!record(body) || !Object.hasOwn(body, 'data')) throw Error('응답 형식이 올바르지 않아요.');
    return body.data;
  },
  error(body, fallback) {
    const payload = record(body) && record(body.payload) ? body.payload : undefined;
    return Error(payload && typeof payload.code === 'string' && typeof payload.message === 'string'
      ? `${payload.code}: ${payload.message}` : fallback);
  },
};

export function resolveResponseAdapter(development: boolean, adapter?: ResponseAdapter): ResponseAdapter {
  if (adapter) return adapter;
  if (development) return developmentResponseAdapter;
  throw Error('Production platform response adapter is required; CommonResponse integration is pending.');
}

export async function readResponse(response: Response, adapter: ResponseAdapter, fallback: string): Promise<unknown> {
  const body: unknown = await response.json();
  if (!response.ok) throw adapter.error(body, fallback);
  return adapter.unwrap(body);
}
