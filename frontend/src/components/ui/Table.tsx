/*
 * Recriado do EaseUI (https://github.com/rjcuff/easeui), sem pacote novo.
 * MIT License, Copyright (c) 2026 Ryan Cuff, Portions copyright (c) 2026 Saurabh Chauhan
 * Licença completa em ./LICENSES.md
 */
import type { HTMLAttributes, MouseEventHandler, PointerEventHandler, ReactNode, TdHTMLAttributes, ThHTMLAttributes } from 'react'
import { cx } from '../ingot/cx'
import { ArrowUpIcon } from './uiIcons'

export function Table({ className, children, ...rest }: HTMLAttributes<HTMLTableElement>) {
  return (
    <div className="lib-easeui ui-table-wrap">
      <table className={cx('ui-table', className)} {...rest}>
        {children}
      </table>
    </div>
  )
}

export function TableHeader({ children, ...rest }: HTMLAttributes<HTMLTableSectionElement>) {
  return (
    <thead className="ui-thead" {...rest}>
      {children}
    </thead>
  )
}

export function TableBody({ children, ...rest }: HTMLAttributes<HTMLTableSectionElement>) {
  return (
    <tbody className="ui-tbody" {...rest}>
      {children}
    </tbody>
  )
}

export function TableRow({ selected, children, ...rest }: HTMLAttributes<HTMLTableRowElement> & { selected?: boolean }) {
  return (
    <tr className="ui-tr" data-selected={selected ? 'true' : undefined} {...rest}>
      {children}
    </tr>
  )
}

export interface TableHeadProps extends Omit<ThHTMLAttributes<HTMLTableCellElement>, 'onResize'> {
  /** Coluna ordenável: 'asc' | 'desc' marca a ordenada, false mostra a seta ao passar o mouse. */
  sorted?: 'asc' | 'desc' | false
  onSort?: MouseEventHandler<HTMLButtonElement>
  /** Pega de redimensionar na borda direita. */
  onResize?: PointerEventHandler<HTMLSpanElement>
  align?: 'left' | 'right'
  children?: ReactNode
}

export function TableHead({ sorted, onSort, onResize, align, className, children, ...rest }: TableHeadProps) {
  const ariaSort = sorted === 'asc' ? 'ascending' : sorted === 'desc' ? 'descending' : undefined
  return (
    <th
      scope="col"
      aria-sort={ariaSort}
      className={cx('ui-th', onSort && 'ui-th-sort', align === 'right' && 'ui-th-right', className)}
      {...rest}
    >
      {onSort ? (
        <button type="button" className="ui-th-btn" onClick={onSort}>
          {children}
          <ArrowUpIcon className="ui-th-arrow" data-sorted={sorted ? 'true' : 'false'} data-dir={sorted || undefined} />
        </button>
      ) : (
        children
      )}
      {onResize && <span aria-hidden className="ui-th-resize" onPointerDown={onResize} />}
    </th>
  )
}

export function TableCell({
  emphasis,
  align,
  className,
  children,
  ...rest
}: TdHTMLAttributes<HTMLTableCellElement> & { emphasis?: boolean; align?: 'left' | 'right' }) {
  return (
    <td className={cx('ui-td', emphasis && 'ui-td-emphasis', align === 'right' && 'ui-td-right', className)} {...rest}>
      {children}
    </td>
  )
}
