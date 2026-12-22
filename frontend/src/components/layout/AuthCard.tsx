import type { ReactNode } from 'react'

/** Cartão centralizado das telas sem menu (login e troca de senha obrigatória). */
export function AuthCard({ title, subtitle, children }: { title: string; subtitle: string; children: ReactNode }) {
  return (
    <div
      data-system="loopo"
      className="flex min-h-full items-center justify-center bg-fu-page p-4 font-(family-name:--fu-font) text-fu-body"
    >
      <div className="page-enter w-full max-w-sm rounded-[20px] bg-fu-surface p-6 shadow-fu-button ring-1 ring-inset ring-fu-line sm:p-8">
        <div className="mb-6 flex flex-col items-center gap-3 text-center">
          <img src="/logo-192.png" alt="Clube do Bolinha" width={72} height={72} className="size-[72px]" />
          <div>
            <h1 className="text-xl font-normal text-fu-ink">{title}</h1>
            <p className="mt-1 text-sm text-fu-muted">{subtitle}</p>
          </div>
        </div>
        {children}
      </div>
    </div>
  )
}
