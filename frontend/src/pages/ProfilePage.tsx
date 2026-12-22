import { useEffect, useState, type FormEvent, type ReactNode } from 'react'
import { Button } from '../components/ui/Button'
import { Badge } from '../components/ui/Badge'
import { TextField } from '../components/ui/TextField'
import { PlayerAvatar } from '../components/ui/Avatar'
import { toast } from '../components/ui/Toast'
import { Alert } from '../components/ui/Alert'
import { NumberTicker } from '../components/ui/NumberTicker'
import { ResultStrip } from '../components/ui/ResultStrip'
import { UltimosJogos, type Jogo } from './HomePage'
import { ACHIEVEMENT_ICON } from '../components/ui/PrizeIcons'
import { cx } from '../components/ingot/cx'
import { n1, n2 } from '../lib/prizes'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'

interface Profile {
  nickname: string | null
  gameName: string | null
  tagLine: string | null
  showInRanking: boolean
  profileIconId: number | null
  summonerLevel: number | null
  achievements?: AchievementTotal[]
  discordId?: string | null
}

interface AchievementTotal {
  key: string
  title: string
  count: number
  lastAt: string | null
}

const RULES: Record<string, string> = {
  varrida: 'Ganhe uma série MD3 por 2–0 ou uma MD5 por 3–0, sem perder nenhum jogo.',
  'virada-historica': 'Perca os dois primeiros jogos de uma MD5 e vença por 3–2.',
}

const fullDate = (iso: string) =>
  new Date(iso).toLocaleDateString('pt-BR', { day: 'numeric', month: 'numeric', year: 'numeric', timeZone: 'America/Sao_Paulo' })

function Medals({ items }: { items: AchievementTotal[] }) {
  return (
    <section aria-label="Conquistas" className="rounded-[20px] bg-fu-surface p-5 ring-1 ring-inset ring-fu-line">
      <h2 className="text-sm text-fu-muted">Conquistas</h2>
      <ul className="mt-3 grid gap-3 sm:grid-cols-2">
        {items.map((a) => {
          const Icon = ACHIEVEMENT_ICON[a.key]
          const on = a.count > 0
          const rule = RULES[a.key] ?? ''
          return (
            <li
              key={a.key}
              tabIndex={on ? undefined : 0}
              aria-label={on ? undefined : `${a.title}, ainda não conquistada. ${rule}`}
              className={cx(
                'group relative flex items-center gap-3 rounded-2xl p-3 outline-fu-primary ring-1 ring-inset ring-fu-line transition-opacity duration-150 focus-visible:outline-2 focus-visible:outline-offset-2',
                on ? 'bg-fu-accent-soft text-fu-ink' : 'bg-fu-page text-fu-muted opacity-50 hover:opacity-80 focus-visible:opacity-80',
              )}
            >
              <span className={cx('grid size-10 shrink-0 place-items-center rounded-full', on ? 'bg-fu-accent text-white' : 'bg-fu-line text-fu-faint')}>
                {Icon && <Icon width={20} height={20} />}
              </span>
              <span className="min-w-0">
                <span className="block text-sm text-fu-ink">
                  {a.title}
                  {on && <span className="tabular-nums"> ×{a.count}</span>}
                </span>
                <span className="block text-xs text-fu-muted">
                  {on && a.lastAt ? `Última em ${fullDate(a.lastAt)}` : 'Ainda não conquistada'}
                </span>
              </span>
              {!on && (
                <span
                  role="tooltip"
                  className="pointer-events-none absolute inset-x-2 -top-2 z-10 -translate-y-full rounded-lg bg-fu-ink px-3 py-2 text-xs text-fu-surface opacity-0 transition-opacity duration-150 group-hover:opacity-100 group-focus-visible:opacity-100"
                >
                  {rule}
                </span>
              )}
            </li>
          )
        })}
      </ul>
    </section>
  )
}

interface MonthStats {
  games: number
  wins: number
  winPct: number
  kills: number
  deaths: number
  assists: number
  kda: number
}
interface Resumo {
  meuMes: { atual: MonthStats; last5: boolean[]; rankPos: number | null }
  ultimosJogos: Jogo[]
}

function ProfileSummary({ profile, resumo }: { profile: Profile; resumo: Resumo | null }) {
  const linked = profile.gameName && profile.tagLine
  const a = resumo?.meuMes.atual
  const g = Math.max(1, a?.games ?? 1)
  return (
    <div className="flex flex-col gap-4 lg:col-span-2">
      <section
        aria-label="Resumo do perfil"
        className="flex flex-col gap-5 rounded-[20px] bg-fu-surface p-5 ring-1 ring-inset ring-fu-line sm:flex-row sm:items-center sm:justify-between"
      >
        <div className="flex items-center gap-4">
          <PlayerAvatar name={profile.gameName ?? profile.nickname ?? '?'} size={72} iconId={profile.profileIconId} />
          <div className="min-w-0">
            {linked ? (
              <p className="truncate text-xl text-fu-ink">
                {profile.gameName}
                <span className="text-fu-muted">#{profile.tagLine}</span>
              </p>
            ) : (
              <p className="text-xl text-fu-ink">{profile.nickname ?? 'Sem Riot ID'}</p>
            )}
            <p className="mt-0.5 text-sm text-fu-muted">
              {linked
                ? profile.summonerLevel != null
                  ? `Nível de invocador ${profile.summonerLevel}`
                  : 'Riot ID vinculado'
                : 'Vincule seu Riot ID para o ícone e o nível aparecerem.'}
            </p>
          </div>
        </div>
        {resumo && (
          <div className="flex flex-col gap-1 sm:items-end">
            <span className="text-xs text-fu-muted">Últimos 5 jogos</span>
            <ResultStrip results={resumo.meuMes.last5} slots={5} />
          </div>
        )}
      </section>
      {a && a.games > 0 && (
        <section aria-label="Números do mês" className="grid grid-cols-2 gap-3 lg:grid-cols-4">
          <Stat label="Jogos" value={<NumberTicker value={a.games} />} hint={`${a.wins} vitórias`} />
          <Stat label="Vitórias" value={<><NumberTicker value={Math.round(a.winPct)} />%</>} hint={`${a.wins} de ${a.games}`} />
          <Stat label="KDA" value={n2(a.kda)} hint={`${n1(a.kills / g)} / ${n1(a.deaths / g)} / ${n1(a.assists / g)} por jogo`} />
          <Stat
            label="Ranking do mês"
            value={resumo?.meuMes.rankPos ? `${resumo.meuMes.rankPos}º` : '–'}
            hint={resumo?.meuMes.rankPos ? 'entre quem joga' : 'fora do ranking'}
          />
        </section>
      )}
      {profile.achievements && <Medals items={profile.achievements} />}
      {resumo && <UltimosJogos jogos={resumo.ultimosJogos.slice(0, 5)} />}
    </div>
  )
}

function Stat({ label, value, hint }: { label: string; value: ReactNode; hint: string }) {
  return (
    <div className="rounded-[20px] bg-fu-surface p-4 ring-1 ring-inset ring-fu-line">
      <p className="text-xs text-fu-muted">{label}</p>
      <p className="mt-1 text-2xl tabular-nums text-fu-ink">{value}</p>
      <p className="mt-0.5 text-xs text-fu-muted">{hint}</p>
    </div>
  )
}

export function ProfilePage() {
  const { user } = useAuth()
  const [profile, setProfile] = useState<Profile | null>(null)
  const [resumo, setResumo] = useState<Resumo | null>(null)
  const [nickname, setNickname] = useState('')
  const [showInRanking, setShowInRanking] = useState(false)
  const [riotId, setRiotId] = useState('')
  const [discordId, setDiscordId] = useState('')
  const [discordError, setDiscordError] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [riotError, setRiotError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const apply = (p: Profile) => {
    setProfile(p)
    setNickname(p.nickname ?? '')
    setShowInRanking(p.showInRanking)
  }


  useEffect(() => {
    api<Profile>('/api/profile')
      .then((p) => {
        apply(p)
        setDiscordId(p.discordId ?? '')
      })
      .catch((err: unknown) => setError(err instanceof Error ? err.message : 'Não consegui carregar o perfil.'))
  }, [])

  useEffect(() => {
    api<Resumo>('/api/inicio').then(setResumo).catch(() => setResumo(null))
  }, [])

  const run = async (fn: () => Promise<void>, onError: (m: string) => void) => {
    setBusy(true)
    setNotice(null)
    onError('')
    try {
      await fn()
    } catch (err) {
      onError(err instanceof Error ? err.message : 'Algo deu errado.')
    } finally {
      setBusy(false)
    }
  }

  const save = (e: FormEvent) => {
    e.preventDefault()
    void run(async () => {
      apply(await api<Profile>('/api/profile', { method: 'PUT', body: { nickname, showInRanking } }))
      setNotice('Perfil salvo.')
    }, setError)
  }

  const link = (e: FormEvent) => {
    e.preventDefault()
    void run(async () => {
      apply(await api<Profile>('/api/profile/riot-id', { method: 'PUT', body: { riotId } }))
      setRiotId('')
      setNotice('Riot ID conferido e vinculado.')
    }, setRiotError)
  }

  const unlink = () =>
    void run(async () => {
      apply(await api<Profile>('/api/profile/riot-id', { method: 'DELETE' }))
      setNotice('Vínculo removido.')
    }, setRiotError)

  // salva só o ID: não passa pelo apply para não apagar o que estiver sendo digitado nos outros campos
  const saveDiscord = (value: string, done: string) =>
    void run(async () => {
      const saved = await api<Profile>('/api/profile/discord-id', { method: 'PUT', body: { discordId: value } })
      setProfile(saved)
      setDiscordId(saved.discordId ?? '')
      setNotice(done)
    }, setDiscordError)

  if (!profile && !error) return <p className="p-5 text-sm text-fu-muted">Carregando…</p>

  const linked = profile?.gameName && profile.tagLine

  return (
    <div className="grid gap-4 p-4 sm:p-5 lg:grid-cols-2">
      {notice && <Alert variant="success" className="lg:col-span-2">{notice}</Alert>}
      {profile && <ProfileSummary profile={profile} resumo={resumo} />}

      <form onSubmit={save} className="flex flex-col gap-4 rounded-[20px] bg-fu-surface p-5 ring-1 ring-inset ring-fu-line">
        <h2 className="text-base font-normal text-fu-ink">Dados do perfil</h2>
        <TextField
          label="Apelido"
          value={nickname}
          onChange={(e) => setNickname(e.target.value)}
          maxLength={24}
          hint="Como você aparece para o grupo. Vazio usa seu usuário."
        />
        <label className="flex cursor-pointer items-start gap-2.5 text-sm text-fu-ink">
          <input
            type="checkbox"
            checked={showInRanking}
            onChange={(e) => setShowInRanking(e.target.checked)}
            className="mt-0.5 size-4 accent-[var(--color-fu-accent)]"
          />
          <span>
            Aparecer no ranking
            <span className="block text-xs text-fu-muted">Desligado por padrão. Só entra no ranking quem ligar.</span>
          </span>
        </label>
        {error && <Alert variant="destructive">{error}</Alert>}
        <Button type="submit" disabled={busy} className="self-start">
          Salvar
        </Button>
      </form>

      <section className="flex flex-col gap-4 rounded-[20px] bg-fu-surface p-5 ring-1 ring-inset ring-fu-line">
        <div className="flex items-center justify-between gap-2">
          <h2 className="text-base font-normal text-fu-ink">Riot ID</h2>
          {linked ? <Badge dot variant="success">Vinculado</Badge> : <Badge dot variant="warning">Não vinculado</Badge>}
        </div>
        <form onSubmit={link} className="flex flex-col gap-3">
          <TextField
            label={linked ? 'Trocar por outro Riot ID' : 'Seu Riot ID'}
            value={riotId}
            onChange={(e) => setRiotId(e.target.value)}
            placeholder="Nome#TAG"
            autoCapitalize="none"
            autoComplete="off"
            hint="A gente confere na Riot antes de salvar."
          />
          {riotError && <Alert variant="destructive">{riotError}</Alert>}
          <div className="flex flex-wrap gap-2">
            <Button type="submit" disabled={busy || riotId.trim().length < 5}>
              {busy ? 'Conferindo…' : linked ? 'Conferir e trocar' : 'Conferir e vincular'}
            </Button>
            {linked && (
              <Button variant="ghost" disabled={busy} onClick={unlink}>
                Remover vínculo
              </Button>
            )}
          </div>
        </form>
      </section>

      <form
        onSubmit={(e) => {
          e.preventDefault()
          saveDiscord(discordId, discordId.trim() ? 'ID do Discord salvo.' : 'ID do Discord apagado.')
        }}
        className="flex flex-col gap-3 rounded-[20px] bg-fu-surface p-5 ring-1 ring-inset ring-fu-line"
      >
        <div className="flex items-center justify-between gap-2">
          <h2 className="text-base font-normal text-fu-ink">Discord</h2>
          {profile?.discordId ? <Badge dot variant="success">Cadastrado</Badge> : <Badge dot variant="neutral">Opcional</Badge>}
        </div>
        <TextField
          label="ID do Discord"
          value={discordId}
          onChange={(e) => setDiscordId(e.target.value)}
          inputMode="numeric"
          autoComplete="off"
          maxLength={20}
          hint="Com ele, o aviso de sorteio no Discord te marca com @. Só você e o admin veem."
        />
        <ol className="list-decimal pl-4 text-xs text-fu-muted">
          <li>No Discord, abra Configurações {'>'} Avançado e ligue o Modo desenvolvedor.</li>
          <li>Clique com o botão direito no seu próprio nome e escolha Copiar ID do usuário.</li>
        </ol>
        {discordError && <Alert variant="destructive">{discordError}</Alert>}
        <div className="flex flex-wrap gap-2">
          <Button type="submit" disabled={busy || discordId.trim() === (profile?.discordId ?? '')}>
            Salvar ID
          </Button>
          {profile?.discordId && (
            <Button variant="ghost" disabled={busy} onClick={() => saveDiscord('', 'ID do Discord apagado.')}>
              Apagar
            </Button>
          )}
        </div>
      </form>

      {user?.role === 'ADMIN' && <ProgramKeyCard />}
    </div>
  )
}

interface KeyStatus {
  active: boolean
  createdAt: string | null
  lastUsedAt: string | null
}

const when = (iso: string) =>
  new Date(iso).toLocaleString('pt-BR', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' })

function ProgramKeyCard() {
  const [status, setStatus] = useState<KeyStatus | null>(null)
  const [fresh, setFresh] = useState<string | null>(null)
  const [copied, setCopied] = useState(false)
  const [confirmRevoke, setConfirmRevoke] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    api<KeyStatus>('/api/profile/programinha-key')
      .then(setStatus)
      .catch(() => setError('Não consegui ver a chave do programinha.'))
  }, [])

  const act = async (fn: () => Promise<void>) => {
    setBusy(true)
    setError(null)
    try {
      await fn()
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Algo deu errado.')
    } finally {
      setBusy(false)
    }
  }

  const generate = () =>
    void act(async () => {
      const created = await api<{ key: string; createdAt: string }>('/api/profile/programinha-key', { method: 'POST' })
      setFresh(created.key)
      setCopied(false)
      setStatus({ active: true, createdAt: created.createdAt, lastUsedAt: null })
      toast.success('Chave gerada', { description: 'Copie agora: ela não aparece de novo.' })
    })

  const revoke = () =>
    void act(async () => {
      await api('/api/profile/programinha-key', { method: 'DELETE' })
      setFresh(null)
      setConfirmRevoke(false)
      setStatus({ active: false, createdAt: null, lastUsedAt: null })
    })

  const copy = async () => {
    if (!fresh) return
    try {
      await navigator.clipboard.writeText(fresh)
      setCopied(true)
    } catch {
      setError('Não consegui copiar. Selecione a chave e copie à mão.')
    }
  }

  const endpoint = `${window.location.origin}/api/ingest/game`

  return (
    <section className="flex flex-col gap-4 rounded-[20px] bg-fu-surface p-5 ring-1 ring-inset ring-fu-line lg:col-span-2">
      <div className="flex items-center justify-between gap-2">
        <h2 className="text-base font-normal text-fu-ink">Programinha do Mayhem</h2>
        {status &&
          (status.active ? <Badge dot variant="success">Chave ativa</Badge> : <Badge dot variant="neutral">Sem chave</Badge>)}
      </div>
      <p className="text-sm text-fu-body">
        O programinha roda no seu PC e manda o placar final de cada ARAM Mayhem direto para a série aberta. Ele usa uma chave só
        sua, que não é a sua senha.
      </p>

      {fresh && (
        <div className="flex flex-col gap-2 rounded-[14px] bg-fu-warning-soft p-4">
          <p className="text-sm font-medium text-fu-warning-text">Copie agora: essa chave não aparece de novo.</p>
          <div className="flex flex-wrap items-center gap-2">
            <code
              aria-label="Chave do programinha"
              className="min-w-0 flex-1 select-all break-all rounded-[10px] bg-fu-surface px-3 py-2 font-mono text-xs text-fu-ink ring-1 ring-inset ring-fu-line"
            >
              {fresh}
            </code>
            <Button variant="ghost" onClick={() => void copy()}>
              {copied ? 'Copiada' : 'Copiar'}
            </Button>
          </div>
          <p className="text-xs text-fu-muted">Cole no programinha. Se perder, gere outra (a antiga para de valer).</p>
        </div>
      )}

      {status?.active && !fresh && (
        <p className="text-sm text-fu-muted">
          Criada em {status.createdAt ? when(status.createdAt) : '–'}
          {' · '}
          {status.lastUsedAt ? `último envio em ${when(status.lastUsedAt)}` : 'ainda sem envios'}
        </p>
      )}

      <p className="text-xs text-fu-muted">
        Endereço de envio: <code className="font-mono text-fu-body">{endpoint}</code>
      </p>

      {error && (
        <p role="alert" className="text-sm text-fu-negative">
          {error}
        </p>
      )}

      <div className="flex flex-wrap gap-2">
        <Button disabled={busy || !status} onClick={generate}>
          {status?.active ? 'Gerar outra chave' : 'Gerar chave'}
        </Button>
        {status?.active &&
          (confirmRevoke ? (
            <>
              <Button variant="ghost" disabled={busy} onClick={revoke}>
                Sim, revogar
              </Button>
              <Button variant="ghost" onClick={() => setConfirmRevoke(false)}>
                Voltar
              </Button>
            </>
          ) : (
            <Button variant="ghost" disabled={busy} onClick={() => setConfirmRevoke(true)}>
              Revogar chave
            </Button>
          ))}
      </div>
      {status?.active && !fresh && (
        <p className="text-xs text-fu-muted">Gerar outra troca a atual: o programinha precisa da chave nova.</p>
      )}
    </section>
  )
}
