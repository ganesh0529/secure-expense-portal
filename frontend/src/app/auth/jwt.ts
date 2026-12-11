/**
 * Decodes the payload of a JWT for DISPLAY purposes only.
 *
 * A JWT is header.payload.signature, each part base64url-encoded. Decoding is not verifying!
 * Anyone can create a token with "ADMIN" in it. The backend verifies the signature with Keycloak's
 * public key; the frontend only reads claims to decide what to SHOW.
 */
export function decodeJwtPart(token: string | null | undefined, part: 0 | 1): Record<string, unknown> | null {
  if (!token) {
    return null;
  }
  const segment = token.split('.')[part];
  if (!segment) {
    return null;
  }
  try {
    const base64 = segment.replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64 + '='.repeat((4 - (base64.length % 4)) % 4);
    const bytes = Uint8Array.from(atob(padded), (c) => c.charCodeAt(0));
    return JSON.parse(new TextDecoder().decode(bytes));
  } catch {
    return null;
  }
}
