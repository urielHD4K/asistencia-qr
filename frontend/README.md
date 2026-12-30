# AsistenciaQR frontend

React 19 + Vite + TypeScript. Copy `.env.example` to `.env.local` to override values; `.env.development` points to the local backend (`http://localhost:8080`, `VITE_AUTH_MODE=local`).

| Script | Purpose |
|---|---|
| `npm run dev` | Dev server on http://localhost:5173 |
| `npm run build` | Type-check and production build in `dist/` |
| `npm run preview` | Serve the build |
| `npm run lint` | ESLint (flat config, react-hooks) |
| `npm run format` | Prettier |
| `npm test -- --run` | Vitest + React Testing Library (jsdom) |
| `npm run generate:api` | Regenerate `src/api/schema.d.ts` from `docs/api/openapi.yaml` |

## API types

`src/api/schema.d.ts` is generated with [openapi-typescript](https://openapi-ts.dev/) from the OpenAPI contract. Do not edit it by hand. `src/api/types.ts` re-exports its schemas with short names. Run `npm run generate:api` after changing `docs/api/openapi.yaml`.

## Auth modes

`AuthContext` (`src/auth/AuthContext.tsx`) exposes `user`, `status`, `signIn`, `signOut` and `getToken` through an `AuthAdapter` (`src/auth/adapter.ts`). It registers `getToken` with `apiClient` via `setCredentialProvider`. Protected routes use `RequireAuth` (redirects to `/login`); login goes to `/groups`; logout clears state and returns to `/login`.

- `local`: `/login` asks for a "usuario de prueba" (no password) stored in `localStorage` (`aqr.debugUser`) and sent as `X-Debug-User`. `/signup` and `/verify` redirect to `/login`.
- `cognito`: `src/auth/cognitoAdapter.ts` uses only `aws-amplify/auth` (signUp with `name` attribute and email as username, confirmSignUp, resendSignUpCode, signIn, signOut, fetchAuthSession), configured from `VITE_COGNITO_*`. It is loaded with a dynamic `import()`, so Amplify ends up in its own `cognitoAdapter-*.js` chunk and never in the entry or the public `/r` chunk. The API receives the **ID token** as `Authorization: Bearer <JWT>`: the HTTP API JWT authorizer checks `aud` against the app client id, and only Cognito ID tokens carry `aud` (access tokens carry `client_id`). Amplify refreshes expired tokens automatically. Wrong credentials and unknown emails show the same generic message.

A 401 response calls `onUnauthorized` and dispatches the `aqr:unauthorized` window event, which signs the user out.