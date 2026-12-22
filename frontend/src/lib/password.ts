/** Regras da senha definitiva (as mesmas do back, em AuthController.ChangePasswordRequest). */
export interface PasswordRule {
  key: string
  label: string
  test: (p: string) => boolean
}

export const PASSWORD_RULES: PasswordRule[] = [
  { key: 'len', label: 'Pelo menos 8 caracteres', test: (p) => p.length >= 8 },
  { key: 'lower', label: 'Uma letra minúscula', test: (p) => /\p{Ll}/u.test(p) },
  { key: 'upper', label: 'Uma letra maiúscula', test: (p) => /\p{Lu}/u.test(p) },
  { key: 'digit', label: 'Um número', test: (p) => /\d/.test(p) },
  { key: 'special', label: 'Um caractere especial', test: (p) => /[^\p{L}\p{N}]/u.test(p) },
]

export const passedRules = (p: string) => PASSWORD_RULES.filter((r) => r.test(p)).length
