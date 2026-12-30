export type AuthMode = 'local' | 'cognito';

export interface AppConfig {
  apiUrl: string;
  authMode: AuthMode;
  cognito: { userPoolId: string; clientId: string; region: string };
}

export function readConfig(env: Partial<ImportMetaEnv> = import.meta.env): AppConfig {
  return {
    apiUrl: (env.VITE_API_URL ?? '').replace(/\/+$/, ''),
    authMode: env.VITE_AUTH_MODE === 'cognito' ? 'cognito' : 'local',
    cognito: {
      userPoolId: env.VITE_COGNITO_USER_POOL_ID ?? '',
      clientId: env.VITE_COGNITO_CLIENT_ID ?? '',
      region: env.VITE_COGNITO_REGION ?? '',
    },
  };
}

export const config = readConfig();
