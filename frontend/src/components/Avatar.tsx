import { useEffect, useState } from 'react'
import { api } from '../api/client'
import type { User } from '../auth/context'
import { useT } from '../i18n/i18n'

/** Ảnh cần access token nên không đặt thẳng vào src được: tải về rồi tạo URL tạm. */
export function Avatar({ user }: { user: User }) {
  const t = useT()
  const [url, setUrl] = useState('')

  useEffect(() => {
    if (!user.hasAvatar) return
    let current = true
    let created = ''
    api.get<Blob>('/profile/avatar', { responseType: 'blob' }).then(
      ({ data }) => {
        if (!current) return
        created = URL.createObjectURL(data)
        setUrl(created)
      },
      () => {}, // không tải được thì dùng chữ cái đầu
    )
    return () => {
      current = false
      if (created) URL.revokeObjectURL(created)
    }
  }, [user.hasAvatar, user.avatarVersion])

  const shape = 'size-9 shrink-0 rounded-full'
  return user.hasAvatar && url ? (
    <img src={url} alt={t('Ảnh đại diện')} className={`${shape} object-cover`} />
  ) : (
    <span aria-hidden className={`${shape} grid place-items-center bg-indigo-100 text-link`}>
      {Array.from(user.fullName)[0]}
    </span>
  )
}
