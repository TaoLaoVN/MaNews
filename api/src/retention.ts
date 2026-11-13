import type { Env } from './types.ts';

/** Days an article is kept. Must match RETENTION_DAYS of the crawler (crawler/config.py) and the app. */
export const DEFAULT_RETENTION_DAYS = 3;

export function retentionDays(env: Pick<Env, 'RETENTION_DAYS'>): number {
  const n = parseInt(env.RETENTION_DAYS || '', 10);
  return Number.isFinite(n) && n >= 1 ? Math.min(n, 365) : DEFAULT_RETENTION_DAYS;
}
