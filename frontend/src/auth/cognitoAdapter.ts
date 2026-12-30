/**
 * Cognito adapter built on the Amplify v6 auth category only.
 * Loaded with a dynamic import so Amplify never lands in the entry chunk or the public /r page.
 *
 * Token choice: the API Gateway HTTP API JWT authorizer validates `aud` against the app client id.
 * Cognito ID tokens carry `aud = clientId`; access tokens carry `client_id` and no `aud`.
 * Therefore the API receives the ID token.
 */
import { Amplify } from 'aws-amplify';
import {
  confirmSignUp,
  fetchAuthSession,
  getCurrentUser,
  resendSignUpCode,
  signIn,
  signOut,
  signUp,
} from 'aws-amplify/auth';
import type { AppConfig } from '../config';
import { AuthError, type AuthAdapter, type AuthErrorCode } from './adapter';

function mapError(err: unknown, fallback: AuthErrorCode = 'UNKNOWN'): AuthError {
  const name = err instanceof Error ? err.name : '';
  switch (name) {
    case 'NotAuthorizedException':
    case 'UserNotFoundException':
      return new AuthError('INVALID_CREDENTIALS');
    case 'UserNotConfirmedException':
      return new AuthError('USER_NOT_CONFIRMED');
    case 'UsernameExistsException':
      return new AuthError('USERNAME_EXISTS');
    case 'InvalidPasswordException':
      return new AuthError('INVALID_PASSWORD');
    case 'CodeMismatchException':
      return new AuthError('CODE_MISMATCH');
    case 'ExpiredCodeException':
      return new AuthError('EXPIRED_CODE');
    case 'LimitExceededException':
    case 'TooManyRequestsException':
    case 'TooManyFailedAttemptsException':
      return new AuthError('LIMIT_EXCEEDED');
    default:
      return new AuthError(fallback);
  }
}

export function createCognitoAdapter(cfg: AppConfig['cognito']): AuthAdapter {
  Amplify.configure({
    Auth: {
      Cognito: {
        userPoolId: cfg.userPoolId,
        userPoolClientId: cfg.clientId,
        loginWith: { email: true },
      },
    },
  });

  return {
    async currentUser() {
      try {
        const u = await getCurrentUser();
        return { username: u.signInDetails?.loginId ?? u.username };
      } catch {
        return null;
      }
    },
    async signIn(email, password) {
      try {
        const res = await signIn({ username: email.trim(), password });
        if (res.nextStep.signInStep === 'CONFIRM_SIGN_UP')
          throw new AuthError('USER_NOT_CONFIRMED');
        if (!res.isSignedIn) throw new AuthError('UNKNOWN');
        return { username: email.trim() };
      } catch (err) {
        if (err instanceof AuthError) throw err;
        throw mapError(err, 'INVALID_CREDENTIALS');
      }
    },
    async signOut() {
      await signOut();
    },
    async getToken() {
      try {
        // Amplify refreshes expired tokens automatically using the refresh token.
        const session = await fetchAuthSession();
        return session.tokens?.idToken?.toString() ?? null;
      } catch {
        return null;
      }
    },
    async signUp(name, email, password) {
      try {
        await signUp({
          username: email.trim(),
          password,
          options: { userAttributes: { email: email.trim(), name: name.trim() } },
        });
      } catch (err) {
        throw mapError(err);
      }
    },
    async confirmSignUp(email, code) {
      try {
        await confirmSignUp({ username: email.trim(), confirmationCode: code.trim() });
      } catch (err) {
        throw mapError(err);
      }
    },
    async resendSignUpCode(email) {
      try {
        await resendSignUpCode({ username: email.trim() });
      } catch (err) {
        throw mapError(err);
      }
    },
  };
}
