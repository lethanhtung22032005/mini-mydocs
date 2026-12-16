import { useEffect, useState, type FormEvent } from 'react'
import { api } from '../api/client'
import { apiError, errorMessage } from '../api/errors'
import { useAuth } from '../auth/context'
import { isWeak, PASSWORD_RULE, WEAK_PASSWORD } from '../auth/password'
import { Field } from '../components/Field'
import { ErrorState, Loading } from '../components/states'
import { useToast } from '../components/toast'

type Profile = {
  email: string
  fullName: string
  aiLanguage: string
  usedBytes: number
  quotaBytes: number
}

const MAX_AVATAR = 2 * 1024 * 1024
const card = 'rounded-lg border border-slate-200 bg-white p-5'
const megabytes = (bytes: number) => `${Number((bytes / 1024 / 1024).toFixed(1))} MB`

export function SettingsPage() {
  const [profile, setProfile] = useState<Profile>()
  const [error, setError] = useState('')
  const [version, setVersion] = useState(0)

  useEffect(() => {
    let current = true
    api.get<Profile>('/profile').then(
      ({ data }) => current && setProfile(data),
      (e: unknown) => current && setError(errorMessage(e)),
    )
    return () => {
      current = false
    }
  }, [version])

  return (
    <>
      <h1 className="mb-4 text-2xl font-bold">Cài đặt</h1>
      {error ? (
        <ErrorState
          message={error}
          onRetry={() => {
            setError('')
            setVersion((v) => v + 1)
          }}
        />
      ) : !profile ? (
        <Loading />
      ) : (
        <div className="grid max-w-4xl items-start gap-4 lg:grid-cols-2">
          <ProfileForm profile={profile} />
          <div className="space-y-4">
            <Storage used={profile.usedBytes} quota={profile.quotaBytes} />
            <PasswordForm email={profile.email} />
          </div>
        </div>
      )}
    </>
  )
}

function ProfileForm({ profile }: { profile: Profile }) {
  const { updateUser } = useAuth()
  const toast = useToast()
  const [fullName, setFullName] = useState(profile.fullName)
  const [aiLanguage, setAiLanguage] = useState(profile.aiLanguage)
  const [avatar, setAvatar] = useState<File>()
  const [errors, setErrors] = useState<{ fullName?: string; avatar?: string }>({})
  const [busy, setBusy] = useState(false)

  function chooseAvatar(file: File | undefined) {
    const problem = !file
      ? undefined
      : !['image/jpeg', 'image/png'].includes(file.type)
        ? 'Chỉ nhận ảnh JPG hoặc PNG.'
        : file.size > MAX_AVATAR
          ? 'Ảnh vượt quá 2 MB.'
          : undefined
    setAvatar(problem ? undefined : file)
    setErrors((e) => ({ ...e, avatar: problem }))
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (!fullName.trim()) return setErrors((e) => ({ ...e, fullName: 'Vui lòng nhập họ tên' }))
    setErrors((e) => ({ avatar: e.avatar }))
    setBusy(true)
    try {
      const { data } = await api.put<Profile>('/profile', { fullName: fullName.trim(), aiLanguage })
      updateUser({ fullName: data.fullName })
      if (avatar) {
        const form = new FormData()
        form.append('file', avatar)
        await api.post('/profile/avatar', form)
        updateUser({ hasAvatar: true, avatarVersion: Date.now() })
        setAvatar(undefined)
      }
      toast('Đã lưu hồ sơ.')
    } catch (e) {
      toast(errorMessage(e), 'error')
    }
    setBusy(false)
  }

  return (
    <form onSubmit={submit} noValidate className={`${card} space-y-4`}>
      <h2 className="font-bold">Hồ sơ</h2>
      <Field label="Email" value={profile.email} readOnly hint="Email không sửa được" />
      <Field
        label="Họ tên"
        value={fullName}
        maxLength={100}
        onChange={(e) => setFullName(e.target.value)}
        error={errors.fullName}
      />
      <Field
        label="Ảnh đại diện"
        type="file"
        accept="image/jpeg,image/png"
        hint="JPG hoặc PNG, tối đa 2 MB"
        onChange={(e) => chooseAvatar(e.target.files?.[0])}
        error={errors.avatar}
      />
      <label className="block text-sm font-medium">
        Ngôn ngữ AI
        <select
          value={aiLanguage}
          onChange={(e) => setAiLanguage(e.target.value)}
          className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2.5"
        >
          <option value="vi">Tiếng Việt</option>
          <option value="en">English</option>
        </select>
      </label>
      <button type="submit" disabled={busy} className="btn-primary">
        Lưu
      </button>
    </form>
  )
}

function Storage({ used, quota }: { used: number; quota: number }) {
  return (
    <section className={card}>
      <h2 className="mb-2 font-bold">Dung lượng lưu trữ</h2>
      <p className="mb-2 text-sm">{`Đã dùng ${megabytes(used)} / ${megabytes(quota)}`}</p>
      <progress className="w-full" max={quota} value={used} aria-label="Dung lượng đã dùng" />
    </section>
  )
}

type PasswordErrors = { currentPassword?: string; newPassword?: string; confirm?: string }

function PasswordForm({ email }: { email: string }) {
  const { login } = useAuth()
  const toast = useToast()
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [confirm, setConfirm] = useState('')
  const [errors, setErrors] = useState<PasswordErrors>({})
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    const found: PasswordErrors = {}
    if (!current) found.currentPassword = 'Vui lòng nhập mật khẩu hiện tại'
    if (isWeak(next)) found.newPassword = WEAK_PASSWORD
    if (next !== confirm) found.confirm = 'Mật khẩu nhập lại không khớp'
    setErrors(found)
    if (Object.keys(found).length) return
    setBusy(true)
    try {
      await api.put('/profile/password', { currentPassword: current, newPassword: next })
    } catch (e) {
      const details = apiError(e).details
      if (details?.currentPassword || details?.newPassword) setErrors(details)
      else toast(errorMessage(e), 'error')
      return setBusy(false)
    }
    setCurrent('')
    setNext('')
    setConfirm('')
    setBusy(false)
    toast('Đã đổi mật khẩu.')
    // Cookie refresh không được gửi tới /api/profile nên máy chủ thu hồi cả phiên này: đăng nhập lại để giữ phiên
    await login(email, next).catch(() => toast('Hãy đăng nhập lại bằng mật khẩu mới khi được hỏi.', 'error'))
  }

  return (
    <form onSubmit={submit} noValidate className={`${card} space-y-4`}>
      <h2 className="font-bold">Đổi mật khẩu</h2>
      <Field
        label="Mật khẩu hiện tại"
        type="password"
        autoComplete="current-password"
        value={current}
        onChange={(e) => setCurrent(e.target.value)}
        error={errors.currentPassword}
      />
      <Field
        label="Mật khẩu mới"
        type="password"
        autoComplete="new-password"
        hint={PASSWORD_RULE}
        value={next}
        onChange={(e) => setNext(e.target.value)}
        error={errors.newPassword}
      />
      <Field
        label="Nhập lại mật khẩu mới"
        type="password"
        autoComplete="new-password"
        value={confirm}
        onChange={(e) => setConfirm(e.target.value)}
        error={errors.confirm}
      />
      <button type="submit" disabled={busy} className="btn-primary">
        Đổi mật khẩu
      </button>
    </form>
  )
}
