import { Link } from 'react-router'
import { useT } from '../i18n/i18n'

/** Chữ vẽ bằng nét tròn đầu, không dùng font. */
const MINI =
  'M0 74V0M0 26A26 26 0 0 1 52 26V74M52 26A26 26 0 0 1 104 26V74M151 0V74M151 -38V-37.9M198 74V0M198 31A31 31 0 0 1 260 31V74M307 0V74M307 -38V-37.9'
const MY =
  'M0 74V0M0 26A26 26 0 0 1 52 26V74M52 26A26 26 0 0 1 104 26V74M151 0V43A31 31 0 0 0 213 43V0M213 40V84A30 30 0 0 1 165 108'
const DOCS =
  'M74 37A37 37 0 1 1 0 37A37 37 0 1 1 74 37M74 -42V74M189 37A37 37 0 1 1 115 37A37 37 0 1 1 189 37M288 10.5A37 37 0 1 0 288 63.5M374 9C368 3 360 0 351 0C336 0 327 7 327 18C327 30 338 34 351 37C365 40 377 45 377 56C377 68 366 74 351 74C340 74 330 70 324 63'

const Page = () => (
  <>
    <path
      className="fill-logo"
      d="M28 0H104L160 56V172A28 28 0 0 1 132 200H28A28 28 0 0 1 0 172V28A28 28 0 0 1 28 0Z"
    />
    <path className="fill-logo-soft" d="M104 0L160 56H124A20 20 0 0 1 104 36Z" />
    <g strokeWidth={17} strokeLinecap="round">
      <path className="stroke-logo-soft" d="M36 88H100M36 156H88" />
      <path className="stroke-logo-mark" d="M36 122H124" />
    </g>
  </>
)

const word = { fill: 'none', strokeWidth: 26, strokeLinecap: 'round', strokeLinejoin: 'round' } as const

const SHAPES = {
  /** Một dòng, cho thanh điều hướng. */
  row: {
    box: '0 0 1240 200',
    art: (
      <>
        <g transform="translate(8 8) scale(.92)">
          <Page />
        </g>
        <g {...word}>
          <path className="stroke-logo-text" d={MINI} transform="translate(208 71)" />
          <path className="stroke-logo" d={MY} transform="translate(587 71)" />
          <path className="stroke-logo-text" d={DOCS} transform="translate(842 71)" />
        </g>
      </>
    ),
  },
  /** Hai tầng, cho chỗ rộng. */
  stacked: {
    box: '0 0 1014 310',
    art: (
      <>
        <g transform="translate(14 56) rotate(-12 80 100) scale(1.12)">
          <Page />
        </g>
        <g {...word}>
          <path className="stroke-logo-text" d={MINI} transform="translate(260 58) scale(.56)" />
          <path className="stroke-logo" d={MY} transform="translate(260 150) scale(1.15)" />
          <path className="stroke-logo-text" d={DOCS} transform="translate(552.95 150) scale(1.15)" />
          <path className="stroke-logo-line" strokeWidth={17} d="M258 286Q318 292 368 275" />
        </g>
      </>
    ),
  },
  /** Chỉ trang giấy, cho chỗ hẹp. */
  mark: { box: '0 0 160 200', art: <Page /> },
}

type Props = {
  shape?: keyof typeof SHAPES
  onColor?: boolean
  intro?: boolean
  className?: string
  onClick?: () => void
}

/**
 * Logo, bấm vào thì về trang chủ. `intro`: ở các trang cho khách, để mở trang giới thiệu kể cả khi vừa đăng xuất.
 * Màu tự đảo theo giao diện sáng/tối. `onColor`: đặt trên nền màu đậm thì luôn dùng màu của chế độ tối.
 */
export function LogoLink({ shape = 'row', onColor = false, intro = false, className = 'h-8', onClick }: Props) {
  const t = useT()
  const { box, art } = SHAPES[shape]
  return (
    <Link
      to="/"
      state={intro ? { intro } : null}
      aria-label={t('Mini MyDocs – trang chủ')}
      onClick={onClick}
      className={`block w-fit shrink-0 rounded-lg ${onColor ? 'logo-on-color' : ''}`}
    >
      <svg viewBox={box} aria-hidden className={`w-auto ${className}`}>
        {art}
      </svg>
    </Link>
  )
}
