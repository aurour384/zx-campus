import { describe, expect, it } from 'vitest';
import { resolveRedirectTarget } from './redirect';

describe('resolveRedirectTarget', () => {
  it('keeps safe in-site paths', () => {
    expect(resolveRedirectTarget('/academic/directory')).toBe('/academic/directory');
    expect(resolveRedirectTarget('/platform/accounts?tab=1')).toBe('/platform/accounts?tab=1');
  });

  it('rejects protocol-relative and external-looking values', () => {
    expect(resolveRedirectTarget('//evil.example/path')).toBe('/');
    expect(resolveRedirectTarget('/\\evil.example/path')).toBe('/');
    expect(resolveRedirectTarget('https://evil.example/path')).toBe('/');
    expect(resolveRedirectTarget('academic/directory')).toBe('/');
    expect(resolveRedirectTarget('')).toBe('/');
  });

  it('handles missing query values', () => {
    expect(resolveRedirectTarget(undefined)).toBe('/');
    expect(resolveRedirectTarget(null)).toBe('/');
    expect(resolveRedirectTarget(['/academic/directory'])).toBe('/');
  });
});
