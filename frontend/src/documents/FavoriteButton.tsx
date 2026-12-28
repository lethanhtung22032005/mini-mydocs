import { Star } from 'lucide-react'

export function FavoriteButton({ favorite, onClick }: { favorite: boolean; onClick: () => void }) {
  const label = favorite ? 'Bỏ yêu thích' : 'Đánh dấu yêu thích'
  return (
    <button
      type="button"
      aria-label={label}
      title={label}
      onClick={onClick}
      className="shrink-0 cursor-pointer rounded p-2 text-slate-500 hover:bg-slate-100"
    >
      <Star className={`size-5 ${favorite ? 'fill-amber-400 text-amber-500' : ''}`} aria-hidden />
    </button>
  )
}
