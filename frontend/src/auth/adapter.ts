/** Provider-agnostic authentication contract used by AuthContext. */
export interface AuthUser {
  /** Stable identifier shown in the UI (email in Cognito, debug user in local mode). */
  username: string;
}

export type AuthErrorCode =
  | 'INVALID_CREDENTIALS'
  | 'USER_NOT_CONFIRMED'
  | 'USERNAME_EXISTS'
  | 'INVALID_PASSWORD'
  | 'CODE_MISMATCH'
  | 'EXPIRED_CODE'
  | 'LIMIT_EXCEEDED'
  | 'UNKNOWN';

export class AuthError extends Error {
  readonly code: AuthErrorCode;
  constructor(code: AuthErrorCode, message?: string) {
    super(message ?? code);
    this.name = 'AuthError';
    this.code = code;
  }
}

export interface AuthAdapter {
  currentUser(): Promise<AuthUser | null>;
  /** Password is ignored in local mode. */
  signIn(username: string, password: string): Promise<AuthUser>;
  signOut(): Promise<void>;
  /** Credential for the API: Cognito ID token or local debug user. */
  getToken(): Promise<string | null>;
  signUp?(name: string, email: string, password: string): Promise<void>;
  confirmSignUp?(email: string, code: string): Promise<void>;
  resendSignUpCode?(email: string): Promise<void>;
}

/** Spanish messages; INVALID_CREDENTIALS is generic so it never reveals whether the email exists. */
export const AUTH_MESSAGES: Record<AuthErrorCode, string> = {
  INVALID_CREDENTIALS: 'Correo o contraseña incorrectos.',
  USER_NOT_CONFIRMED:
    'Tu cuenta aún no está verificada. Ingresa el código que enviamos a tu correo.',
  USERNAME_EXISTS: 'No se pudo crear la cuenta con ese correo.',
  INVALID_PASSWORD: 'La contraseña no cumple la política.',
  CODE_MISMATCH: 'El código de verificación es incorrecto.',
  EXPIRED_CODE: 'El código de verificación expiró. Solicita uno nuevo.',
  LIMIT_EXCEEDED: 'Demasiados intentos. Espera unos minutos.',
  UNKNOWN: 'Ocurrió un error inesperado. Intenta más tarde.',
};

export function authErrorMessage(err: unknown): string {
  return err instanceof AuthError ? AUTH_MESSAGES[err.code] : AUTH_MESSAGES.UNKNOWN;
}
