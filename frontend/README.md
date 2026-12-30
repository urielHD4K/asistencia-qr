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

- `local`: `apiClient` sends `X-Debug-User` with the user stored in `localStorage` (`aqr.debugUser`).
- `cognito`: `apiClient` sends `Authorization: Bearer <JWT>`. The Cognito IDs are public identifiers, not secrets.

A 401 response calls `onUnauthorized` and dispatches the `aqr:unauthorized` window event, which signs the user out.
