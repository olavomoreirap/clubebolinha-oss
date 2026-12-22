import type { Key, ReactNode } from 'react'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from './Table'

export interface Column<Row> {
  key: string
  header: ReactNode
  render: (row: Row) => ReactNode
  align?: 'left' | 'right'
  className?: string
  /** Some no celular (a informação precisa aparecer em outra coluna). */
  hideOnMobile?: boolean
}

/** Tabela de dados do app, montada sobre as peças de Table (EaseUI). */
export function DataTable<Row>({
  columns,
  rows,
  rowKey,
  empty = 'Nada por aqui ainda.',
  tightOnMobile,
}: {
  columns: Column<Row>[]
  rows: Row[]
  rowKey: (row: Row) => Key
  empty?: ReactNode
  /** Menos respiro lateral no celular, para os botões da última coluna caberem sem rolar a tabela. */
  tightOnMobile?: boolean
}) {
  return (
    <Table className={tightOnMobile ? 'ui-table-tight sm:min-w-[520px]' : 'sm:min-w-[520px]'}>
      <TableHeader>
        <TableRow>
          {columns.map((c) => (
            <TableHead key={c.key} align={c.align ?? 'left'} {...(c.hideOnMobile ? { className: 'max-sm:hidden' } : {})}>
              {c.header}
            </TableHead>
          ))}
        </TableRow>
      </TableHeader>
      <TableBody>
        {rows.length === 0 ? (
          <TableRow>
            <TableCell colSpan={columns.length} className="h-24 text-center text-fu-muted">
              {empty}
            </TableCell>
          </TableRow>
        ) : (
          rows.map((row) => (
            <TableRow key={rowKey(row)}>
              {columns.map((c) => (
                <TableCell key={c.key} align={c.align ?? 'left'} {...(c.className || c.hideOnMobile ? { className: [c.className, c.hideOnMobile && 'max-sm:hidden'].filter(Boolean).join(' ') } : {})}>
                  {c.render(row)}
                </TableCell>
              ))}
            </TableRow>
          ))
        )}
      </TableBody>
    </Table>
  )
}
