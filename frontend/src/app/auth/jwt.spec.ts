import { describe, expect, it } from 'vitest';
import { decodeJwtPart } from './jwt';

function base64url(value: object): string {
  return btoa(JSON.stringify(value)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

describe('decodeJwtPart', () => {
  const token = `${base64url({ alg: 'RS256' })}.${base64url({ sub: '42', realm_access: { roles: ['USER'] } })}.sig`;

  it('decodes header and payload', () => {
    expect(decodeJwtPart(token, 0)).toEqual({ alg: 'RS256' });
    expect(decodeJwtPart(token, 1)).toEqual({ sub: '42', realm_access: { roles: ['USER'] } });
  });

  it('returns null for garbage', () => {
    expect(decodeJwtPart('not-a-jwt', 1)).toBeNull();
    expect(decodeJwtPart(null, 1)).toBeNull();
  });
});
