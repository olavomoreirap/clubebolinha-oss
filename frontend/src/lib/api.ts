const TOKEN_KEY = 'cb.token'

/** Só diz à Vercel se "/" abre o app (logado) ou a landing. Não carrega o token. */
const SESSION_COOKIE = 'cb_on=1; path=/; SameSite=Lax'

export const tokenStore = {
  get: () => localStorage.getItem(TOKEN_KEY),
  set: (token: string) => {
    localStorage.setItem(TOKEN_KEY, token)
    document.cookie = `${SESSION_COOKIE}; max-age=31536000`
  },
  clear: () => {
    localStorage.removeItem(TOKEN_KEY)
    document.cookie = `${SESSION_COOKIE}; max-age=0`
  },
}

export const UNAUTHORIZED_EVENT = 'cb:unauthorized'

export class ApiError extends Error {
  readonly status: number
  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

/** Chamada à API com o token da sessão. Em 401 (fora o login) avisa o app para sair. */
export async function api<T = void>(path: string, options: { method?: string; body?: unknown } = {}): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  const token = tokenStore.get()
  if (token) headers.Authorization = `Bearer ${token}`
  if (options.body !== undefined) headers['Content-Type'] = 'application/json'

  let res: Response
  try {
    res = await fetch(path, {
      method: options.method ?? (options.body !== undefined ? 'POST' : 'GET'),
      headers,
      ...(options.body !== undefined ? { body: JSON.stringify(options.body) } : {}),
    })
  } catch {
    throw new ApiError(0, 'Não consegui falar com o servidor. Tente de novo.')
  }

  if (res.status === 401 && path !== '/api/auth/login') {
    tokenStore.clear()
    window.dispatchEvent(new Event(UNAUTHORIZED_EVENT))
  }
  if (!res.ok) {
    let detail = ''
    try {
      const problem = (await res.json()) as { detail?: string }
      detail = problem.detail ?? ''
    } catch {
      /* corpo vazio */
    }
    throw new ApiError(res.status, detail || fallbackMessage(res.status))
  }
  if (res.status === 204) return undefined as T
  return (await res.json()) as T
}

function fallbackMessage(status: number): string {
  if (status === 400) return 'Confira os dados e tente de novo.'
  if (status === 403) return 'Você não tem permissão para isso.'
  if (status === 401) return 'Sessão expirada. Entre de novo.'
  return 'Algo deu errado. Tente de novo.'
}

/** Senha provisória aleatória (sem letras que se confundem). */
export function generatePassword(length = 12): string {
  const alphabet = 'abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789'
  const bytes = crypto.getRandomValues(new Uint32Array(length))
  return Array.from(bytes, (b) => alphabet[b % alphabet.length]).join('')
}
