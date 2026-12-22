import { useState, type ReactNode } from 'react'
import { Alert, AlertDescription, AlertTitle } from '../components/ui/Alert'
import { Avatar, AvatarGroup } from '../components/ui/Avatar'
import { Badge } from '../components/ui/Badge'
import { Button } from '../components/ui/Button'
import { NumberTicker } from '../components/ui/NumberTicker'
import { Skeleton } from '../components/ui/Skeleton'
import { TabPanel, Tabs, type TabsVariant } from '../components/ui/Tabs'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/Table'
import { toast } from '../components/ui/Toast'
import { FallbackPrizeIcon, PRIZE_ICON } from '../components/ui/PrizeIcons'

function Block({ title, note, children }: { title: string; note?: string; children: ReactNode }) {
  return (
    <section className="flex flex-col gap-3 border-b border-fu-line pb-6 last:border-b-0">
      <div>
        <h2 className="text-sm font-medium text-fu-ink">{title}</h2>
        {note && <p className="mt-0.5 text-xs text-fu-muted">{note}</p>}
      </div>
      <div className="flex flex-wrap items-center gap-3">{children}</div>
    </section>
  )
}

const VARIANTS: TabsVariant[] = ['segment', 'pill', 'underline']
type Rows = { name: string; games: number; kda: number }
const ROWS: Rows[] = [
  { name: 'Fulano', games: 12, kda: 3.4 },
  { name: 'Ciclano', games: 9, kda: 2.8 },
  { name: 'Beltrano', games: 7, kda: 1.9 },
]

export function ComponentsShowcasePage() {
  const [tab, setTab] = useState<Record<TabsVariant, string>>({ segment: 'a', pill: 'a', underline: 'a' })
  const [count, setCount] = useState(1280)
  const [sort, setSort] = useState<'asc' | 'desc'>('desc')
  const rows = [...ROWS].sort((a, b) => (sort === 'asc' ? 1 : -1) * (a.kda - b.kda))
  return (
    <div className="flex max-w-4xl flex-col gap-6 p-4 sm:p-5">
      <p className="text-sm text-fu-muted">
        Componentes recriados de EaseUI e beUI (MIT, sem pacote novo). Com “reduzir movimento” ligado no sistema, nada daqui se mexe.
      </p>

      <Block title="Tabs" note="beUI. Setas, Home e End trocam de aba. Três variantes.">
        {VARIANTS.map((v) => (
          <div key={v} className="flex flex-col gap-2">
            <span className="text-xs text-fu-faint">{v}</span>
            <Tabs
              variant={v}
              label={`Exemplo ${v}`}
              value={tab[v]}
              onChange={(x) => setTab((t) => ({ ...t, [v]: x }))}
              items={[
                { value: 'a', label: 'Este mês' },
                { value: 'b', label: 'Tudo', count: 24 },
                { value: 'c', label: 'Desativada', disabled: true },
              ]}
            />
          </div>
        ))}
        <div className="w-full">
          <TabPanel>Conteúdo da aba “{tab.segment === 'a' ? 'Este mês' : 'Tudo'}”.</TabPanel>
        </div>
      </Block>

      <Block title="Table" note="EaseUI. Cabeçalho ordenável, linha selecionada, célula em carregamento.">
        <div className="w-full">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Jogador</TableHead>
                <TableHead align="right">Jogos</TableHead>
                <TableHead align="right" sorted={sort} onSort={() => setSort((s) => (s === 'desc' ? 'asc' : 'desc'))}>
                  KDA
                </TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {rows.map((r, i) => (
                <TableRow key={r.name} selected={i === 0}>
                  <TableCell emphasis>{r.name}</TableCell>
                  <TableCell align="right" className="tabular-nums">{r.games}</TableCell>
                  <TableCell align="right" className="tabular-nums">{r.kda.toFixed(1).replace('.', ',')}</TableCell>
                </TableRow>
              ))}
              <TableRow>
                <TableCell emphasis>Carregando…</TableCell>
                <TableCell align="right"><Skeleton className="ml-auto h-4 w-8" /></TableCell>
                <TableCell align="right"><Skeleton className="ml-auto h-4 w-10" /></TableCell>
              </TableRow>
            </TableBody>
          </Table>
        </div>
      </Block>

      <Block title="Badge" note="EaseUI. O acento usa o azul do clube.">
        <Badge>Neutro</Badge>
        <Badge variant="accent" dot>Aberta</Badge>
        <Badge variant="success" dot>Vitória</Badge>
        <Badge variant="warning" dot>Senha provisória</Badge>
        <Badge variant="destructive" dot>Derrota</Badge>
      </Block>

      <Block title="Avatar e grupo" note="EaseUI. Iniciais quando não há imagem; o grupo se abre ao passar o mouse.">
        <Avatar name="Fulano Silva" size="sm" />
        <Avatar name="Ciclano Souza" size="md" status="online" />
        <Avatar name="Beltrano" size="lg" status="away" />
        <Avatar name="Zé" size="md" status="busy" />
        <AvatarGroup max={3}>
          {['Ana', 'Bruno Lima', 'Caio', 'Duda', 'Edu'].map((n) => (
            <Avatar key={n} name={n} />
          ))}
        </AvatarGroup>
      </Block>

      <Block title="NumberTicker" note="EaseUI. Só os dígitos que mudam se movem.">
        <span className="text-2xl text-fu-ink"><NumberTicker value={count} /></span>
        <Button variant="ghost" onClick={() => setCount((c) => c + 1)}>+1</Button>
        <Button variant="ghost" onClick={() => setCount((c) => c + 100)}>+100</Button>
      </Block>

      <Block title="Toast" note="EaseUI. Empilha no canto; passar o mouse abre a pilha e pausa o tempo.">
        <Button onClick={() => toast('Aviso simples', { description: 'Sem ícone.' })}>Padrão</Button>
        <Button variant="ghost" onClick={() => toast.success('Jogo salvo')}>Sucesso</Button>
        <Button variant="ghost" onClick={() => toast.error('Não consegui salvar', { description: 'Tente de novo em instantes.' })}>Erro</Button>
        <Button variant="ghost" onClick={() => toast('Jogador removido', { action: { label: 'Desfazer', onClick: () => toast.success('Desfeito') } })}>
          Com ação
        </Button>
      </Block>

      <Block title="Skeleton" note="EaseUI. O brilho passa alinhado entre todos; é o único movimento contínuo e só vale enquanto carrega.">
        <div className="flex w-full flex-col gap-2">
          <Skeleton className="h-4 w-1/3" />
          <Skeleton className="h-10" />
          <Skeleton className="h-10" />
        </div>
      </Block>

      <Block title="Alert" note="EaseUI. Faixa lateral na cor do tipo.">
        <div className="flex w-full flex-col gap-3">
          <Alert><AlertTitle>Informação</AlertTitle><AlertDescription>A série abre quando os dois times estiverem completos.</AlertDescription></Alert>
          <Alert variant="success"><AlertTitle>Tudo certo</AlertTitle><AlertDescription>Riot ID conferido e vinculado.</AlertDescription></Alert>
          <Alert variant="warning"><AlertTitle>Atenção</AlertTitle><AlertDescription>Essa chave não aparece de novo.</AlertDescription></Alert>
          <Alert variant="destructive"><AlertTitle>Não deu</AlertTitle><AlertDescription>A Riot não respondeu.</AlertDescription></Alert>
        </div>
      </Block>

      <Block title="Ícones dos prêmios" note="SVG próprio, um por prêmio.">
        {Object.entries(PRIZE_ICON).map(([key, I]) => (
          <span key={key} className="inline-flex items-center gap-2 rounded-full bg-fu-sunken px-3 py-1 text-xs text-fu-body">
            <I /> {key}
          </span>
        ))}
        <span className="inline-flex items-center gap-2 text-xs text-fu-faint"><FallbackPrizeIcon /> reserva</span>
      </Block>
    </div>
  )
}
