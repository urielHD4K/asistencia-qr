/** Mirrors the Cognito policy: at least 8 chars with uppercase, lowercase and digit. */
export const PASSWORD_RULES = [
  { id: 'length', label: 'Al menos 8 caracteres', test: (p: string) => p.length >= 8 },
  { id: 'upper', label: 'Una letra mayúscula', test: (p: string) => /[A-Z]/.test(p) },
  { id: 'lower', label: 'Una letra minúscula', test: (p: string) => /[a-z]/.test(p) },
  { id: 'digit', label: 'Un dígito', test: (p: string) => /\d/.test(p) },
] as const;

export function passwordIssues(password: string): string[] {
  return PASSWORD_RULES.filter((r) => !r.test(password)).map((r) => r.label);
}

export function isValidPassword(password: string): boolean {
  return passwordIssues(password).length === 0;
}
