import type { ReactElement, SVGProps } from 'react'

type P = SVGProps<SVGSVGElement>
const base = {
  viewBox: '0 0 24 24',
  width: 16,
  height: 16,
  fill: 'none',
  stroke: 'currentColor',
  strokeWidth: 1.75,
  strokeLinecap: 'round',
  strokeLinejoin: 'round',
  'aria-hidden': true,
} as const

/** Saco de pancada: corrente, tampa e o saco com uma faixa. */
const PunchingBag = (p: P) => (
  <svg {...base} {...p}>
    <path d="M12 2v3M9 5h6" />
    <path d="M8 8a1 1 0 0 1 1-1h6a1 1 0 0 1 1 1v10a3 3 0 0 1-3 3h-2a3 3 0 0 1-3-3V8Z" />
    <path d="M8 12h8" />
  </svg>
)
/** Escudo: o jogador que ninguém derruba. */
const Shield = (p: P) => (
  <svg {...base} {...p}>
    <path d="M12 3 5 6v5c0 4.5 3 8 7 10 4-2 7-5.5 7-10V6l-7-3Z" />
    <path d="m9 12 2 2 4-4" />
  </svg>
)
/** Onda: maré de azar. */
const Wave = (p: P) => (
  <svg {...base} {...p}>
    <path d="M2 9c2.5 0 2.5-2 5-2s2.5 2 5 2 2.5-2 5-2 2.5 2 5 2" />
    <path d="M2 14c2.5 0 2.5-2 5-2s2.5 2 5 2 2.5-2 5-2 2.5 2 5 2" />
    <path d="M2 19c2.5 0 2.5-2 5-2s2.5 2 5 2 2.5-2 5-2 2.5 2 5 2" />
  </svg>
)
/** Coroa: Rei da Arena. */
const Crown = (p: P) => (
  <svg {...base} {...p}>
    <path d="m3 7 4.5 4L12 5l4.5 6L21 7l-2 11H5L3 7Z" />
    <path d="M5 21h14" />
  </svg>
)
/** Martelo: britadeira. */
const Hammer = (p: P) => (
  <svg {...base} {...p}>
    <path d="m14 4 6 6-3 3-6-6 3-3Z" />
    <path d="m11 7-1.5-1.5L12 3l1.5 1.5" />
    <path d="m13.5 11.5L4 21" />
  </svg>
)
/** Floco de neve: pé-frio. */
const Snowflake = (p: P) => (
  <svg {...base} {...p}>
    <path d="M12 2v20M3.3 7l17.4 10M3.3 17 20.7 7" />
    <path d="m9.5 4 2.5 2 2.5-2M9.5 20l2.5-2 2.5 2" />
  </svg>
)

/** Cloche de garçom: cúpula, alça e a base. */
const Cloche = (p: P) => (
  <svg {...base} {...p}>
    <path d="M12 5V3.5M10.5 3.5h3" />
    <path d="M4 16a8 8 0 0 1 16 0" />
    <path d="M2.5 19h19" />
  </svg>
)
/** Teclas de piano: carregador de piano. */
const PianoKeys = (p: P) => (
  <svg {...base} {...p}>
    <rect x="3" y="5" width="18" height="14" rx="2" />
    <path d="M9 5v14M15 5v14M7 5v7M11 5v7M17 5v7" />
  </svg>
)
/** Bomba com pavio: kamikaze. */
const Bomb = (p: P) => (
  <svg {...base} {...p}>
    <circle cx="10.5" cy="14" r="6.5" />
    <path d="m15 9.5 2.5-2.5M17.5 7l1.5-3M19.5 8l2-.5M18 5.5 21 4" />
  </svg>
)
/** Câmera: o turista que só passeia. */
const Camera = (p: P) => (
  <svg {...base} {...p}>
    <path d="M3 8.5a1.5 1.5 0 0 1 1.5-1.5H7l1.5-2h7L17 7h2.5A1.5 1.5 0 0 1 21 8.5v10a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 18.5v-10Z" />
    <circle cx="12" cy="13" r="3.5" />
  </svg>
)
/** Medalha de prata com fitas: vice eterno. */
const Medal = (p: P) => (
  <svg {...base} {...p}>
    <path d="m8 3 3 6M16 3l-3 6" />
    <circle cx="12" cy="15" r="5.5" />
    <path d="M10 14.2c.3-.8 1-1.2 2-1.2s1.8.5 1.8 1.4c0 1.4-3.8 1.9-3.8 3.6H14" />
  </svg>
)
/** Cruz de cura num círculo: enfermeira do grupo. */
const HealCross = (p: P) => (
  <svg {...base} {...p}>
    <circle cx="12" cy="12" r="9" />
    <path d="M12 8v8M8 12h8" />
  </svg>
)
/** Bandeira branca: freguês que se rendeu. */
const WhiteFlag = (p: P) => (
  <svg {...base} {...p}>
    <path d="M5 21V3" />
    <path d="M5 4.5c3-1.5 5 1.5 8 0s4 .5 6 0v8c-2 .5-3-1.5-6 0s-5-1.5-8 0" />
  </svg>
)

/** Vassoura: a série varrida, sem perder jogo. */
const Broom = (p: P) => (
  <svg {...base} {...p}>
    <path d="M14.5 3.5 10 10" />
    <path d="M7.5 10.5 13 12.5l2.5-2.5c1.5 3 .5 7-1.5 10.5H7c-1-3-.5-7 .5-9.5Z" />
    <path d="M9.5 15.5l-1 5M12.5 15.5l-.5 5" />
  </svg>
)
/** Seta curva para cima: a virada depois de perder os dois primeiros. */
const Comeback = (p: P) => (
  <svg {...base} {...p}>
    <path d="M4 18c3 0 4-5 8-5s4 2 8-6" />
    <path d="M15 7h5v5" />
  </svg>
)

/** Cabeça de bode: o bode expiatório. */
export const GoatHead = (p: P) => (
  <svg {...base} {...p}>
    <path d="M9 8C8 4.5 5.5 3 3 3.5c1.5.8 3 2.5 3.500 5M15 8c1-3.500 3.500-5 6-4.500-1.500.8-3 2.500-3.500 5" />
    <path d="M8 9c1-1 2.500-1.500 4-1.500s3 .5 4 1.500l-1.500 7.500a2.500 2.500 0 0 1-5 0L8 9Z" />
    <path d="M8 10.500 4 12.500l4.700.5M16 10.500l4 2-4.700.5M10.500 12h.01M13.500 12h.01M12 19v2.500" />
  </svg>
)
/** Conquistas de série (chave igual à do back). */
export const ACHIEVEMENT_ICON: Record<string, (p: P) => ReactElement> = {
  varrida: Broom,
  'virada-historica': Comeback,
}

export const PRIZE_ICON: Record<string, (p: P) => ReactElement> = {
  'mais-mortes': PunchingBag,
  'maior-kda': Shield,
  'maior-sequencia-derrotas': Wave,
  'mais-primeiros': Crown,
  'mais-dano-arena': Hammer,
  'pe-frio': Snowflake,
  garcom: Cloche,
  'carregador-piano': PianoKeys,
  kamikaze: Bomb,
  turista: Camera,
  'vice-eterno': Medal,
  enfermeira: HealCross,
  fregues: WhiteFlag,
  'bode-mayhem': GoatHead,
  'bode-arena': GoatHead,
}

export const FallbackPrizeIcon = Crown
