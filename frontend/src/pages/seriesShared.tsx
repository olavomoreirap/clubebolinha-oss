import { Badge, type BadgeVariant } from '../components/ui/Badge'

export type SeriesStatus = 'ABERTA' | 'ENCERRADA' | 'ENCERRADA_ANTES' | 'CANCELADA'

const TONE: Record<SeriesStatus, BadgeVariant> = { ABERTA: 'accent', ENCERRADA: 'success', ENCERRADA_ANTES: 'warning', CANCELADA: 'neutral' }
const LABEL: Record<SeriesStatus, string> = { ABERTA: 'Aberta', ENCERRADA: 'Encerrada', ENCERRADA_ANTES: 'Encerrada antes', CANCELADA: 'Cancelada' }

export function SeriesStatusBadge({ status }: { status: SeriesStatus }) {
  return <Badge dot variant={TONE[status]}>{LABEL[status]}</Badge>
}
