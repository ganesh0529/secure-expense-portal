/**
 * Public configuration only. Nothing in a frontend bundle is secret: anyone can read it in the
 * browser's dev tools. That is why the SPA is a PUBLIC OAuth client with no client secret.
 */
export const environment = {
  apiUrl: 'http://localhost:8080/api',
  keycloak: {
    issuer: 'http://localhost:8180/realms/expense-portal',
    clientId: 'expense-portal-spa',
  },
};
