# ADR 0007: Frontend con React + Vite

- Estado: Aceptado
- Fecha: 2026-12-29

## Contexto

El frontend tiene unas 8 pantallas: autenticación, grupos, alumnos con carga CSV, QR en vivo con renovación periódica, dashboard con gráfica y página pública móvil. Se aloja como sitio estático en S3 + CloudFront.

## Decisión

React 19 + Vite + TypeScript, React Router, TanStack Query para datos remotos, el módulo de autenticación de AWS Amplify para Cognito, Recharts para la gráfica y CSS Modules. La ruta pública `/r` se carga de forma diferida para mantener su paquete pequeño.

## Consecuencias

- Menos código propio para ruteo, sesión, caché y estados de carga.
- Es el framework más pedido en ofertas de empleo, lo que suma al portafolio.
- Requiere paso de build y dependencias de npm que hay que auditar en CI.

## Alternativas

- **HTML/CSS/JS sin framework:** sin build, pero habría que escribir ruteo, manejo de tokens y renovación de estado a mano.
- **Next.js:** su valor está en el renderizado en servidor, que no aplica a un sitio estático en S3.
