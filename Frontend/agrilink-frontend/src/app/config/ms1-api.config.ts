export const MS1_API_CONFIG = {
  gatewayBaseUrl: 'http://localhost:9000',
  usersBaseUrl: '/api/ms1/users',
  keycloak: {
    baseUrl: 'http://localhost:8080',
    realm: 'agrilink',
    clientId: 'agrilink-frontend',
    tokenUrl: 'http://localhost:8080/realms/agrilink/protocol/openid-connect/token',
  },
};
