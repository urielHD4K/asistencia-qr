/**
 * Backend DTO types.
 *
 * `schema.d.ts` is generated from `docs/api/openapi.yaml` with openapi-typescript:
 *   npm run generate:api
 * Regenerate it whenever the OpenAPI contract changes; do not edit it by hand.
 * This module re-exports the schemas under friendly names.
 */
import type { components } from './schema';

type Schemas = components['schemas'];

export type SessionStatus = Schemas['SessionStatus'];
export type AttendanceStatus = Schemas['AttendanceStatus'];
export type GroupRequest = Schemas['GroupRequest'];
export type GroupResponse = Schemas['GroupResponse'];
export type AddStudentRequest = Schemas['AddStudentRequest'];
export type StudentResponse = Schemas['StudentResponse'];
export type UploadTicketResponse = Schemas['UploadTicketResponse'];
export type CsvImportResponse = Schemas['CsvImportResponse'];
export type StartSessionRequest = Schemas['StartSessionRequest'];
export type ClassSessionResponse = Schemas['ClassSessionResponse'];
export type SessionPageResponse = Schemas['SessionPageResponse'];
export type QrTicket = Schemas['QrTicket'];
export type AttendanceEntry = Schemas['AttendanceEntry'];
export type SessionAttendanceResponse = Schemas['SessionAttendanceResponse'];
export type CorrectAttendanceRequest = Schemas['CorrectAttendanceRequest'];
export type DashboardResponse = Schemas['DashboardResponse'];
export type CreateReportRequest = Schemas['CreateReportRequest'];
export type ReportResponse = Schemas['ReportResponse'];
export type PublicSessionInfo = Schemas['PublicSessionInfo'];
export type RegisterAttendanceRequest = Schemas['RegisterAttendanceRequest'];
export type AttendanceRegisteredResponse = Schemas['AttendanceRegisteredResponse'];
export type ApiErrorBody = Schemas['ApiError'];

export type ErrorCode =
  | 'VALIDATION_ERROR'
  | 'UNAUTHORIZED'
  | 'NOT_FOUND'
  | 'CONFLICT'
  | 'DEVICE_ALREADY_USED'
  | 'QR_EXPIRED'
  | 'INVALID_CSV'
  | 'RATE_LIMITED'
  | 'INTERNAL_ERROR'
  | 'NETWORK_ERROR';

export interface FieldError {
  field: string;
  message: string;
}
