import { useEffect, useState, type FormEvent } from 'react'
import { useLocation } from 'react-router'
import { api } from '../api/client'
import { apiError, errorMessage } from '../api/errors'
import { useAuth } from '../auth/context'
import { isWeak, PASSWORD_RULE, WEAK_PASSWORD } from '../auth/password'
import { Field } from '../components/Field'
import { ErrorState, Loading } from '../components/states'
import { useToast } from '../components/toast'
import { AiQuotaCard } from '../usage/AiQuotaCard'
import { megabytes } from '../documents/types'
import { serverText } from '../i18n/serverText'
import { LANGS, useT } from '../i18n/i18n'

type Profile = {
  email: string
  fullName: string
  aiLanguage: string
  usedBytes: number
  quotaBytes: number
}

const MAX_AVATAR = 2 * 1024 * 1024
const jump = 'scroll-mt-4 rounded-lg focus:outline-2 focus:outline-offset-2 focus:outline-primary'
const card = 'rounded-lg border border-slate-200 bg-surface p-5'

export function SettingsPage() {
  const t = useT()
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

  // Vào từ menu người dùng (/settings#password): đưa tới đúng phần và viền sáng phần đó
  const { hash, key } = useLocation()
  const ready = !!profile
  useEffect(() => {
    const section = ready && hash ? document.getElementById(hash.slice(1)) : null
    if (!section) return
    section.scrollIntoView?.({ block: 'start' })
    // Hồ sơ tải chậm, người dùng đã gõ ở ô khác thì không giành con trỏ
    if (document.activeElement?.matches('input, textarea, select')) return
    // Chỉ nhận focus lần này, để sau đó bấm vào chỗ trống trong khung không làm viền hiện lại
    section.tabIndex = -1
    section.addEventListener('blur', () => section.removeAttribute('tabindex'), { once: true })
    section.focus({ preventScroll: true })
  }, [ready, hash, key])

  return (
    <>
      <h1 className="mb-4 text-2xl font-bold">{t('Cài đặt')}</h1>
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
            <div id="usage" className={`${jump} space-y-4`}>
              <Storage used={profile.usedBytes} quota={profile.quotaBytes} />
              <AiQuotaCard />
            </div>
            <PasswordForm />
          </div>
        </div>
      )}
    </>
  )
}

function ProfileForm({ profile }: { profile: Profile }) {
  const t = useT()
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
        ? t('Chỉ nhận ảnh JPG hoặc PNG.')
        : file.size > MAX_AVATAR
          ? t('Ảnh vượt quá 2 MB.')
          : undefined
    setAvatar(problem ? undefined : file)
    setErrors((e) => ({ ...e, avatar: problem }))
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (!fullName.trim()) return setErrors((e) => ({ ...e, fullName: t('Vui lòng nhập họ tên') }))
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
      toast(t('Đã lưu hồ sơ.'))
    } catch (e) {
      toast(errorMessage(e), 'error')
    }
    setBusy(false)
  }

  return (
    <form id="profile" onSubmit={submit} noValidate className={`${card} ${jump} space-y-4`}>
      <h2 className="font-bold">{t('Hồ sơ')}</h2>
      <Field label={t('Email')} value={profile.email} readOnly hint={t('Email không sửa được')} />
      <Field
        label={t('Họ tên')}
        value={fullName}
        maxLength={100}
        onChange={(e) => setFullName(e.target.value)}
        error={errors.fullName}
      />
      <Field
        label={t('Ảnh đại diện')}
        type="file"
        accept="image/jpeg,image/png"
        hint={t('JPG hoặc PNG, tối đa 2 MB')}
        onChange={(e) => chooseAvatar(e.target.files?.[0])}
        error={errors.avatar}
      />
      <label className="block text-sm font-medium">
        {t('Ngôn ngữ AI')}
        <select
          value={aiLanguage}
          onChange={(e) => setAiLanguage(e.target.value)}
          className="mt-1 w-full rounded-lg border border-slate-300 bg-surface px-3 py-2.5"
        >
          <option value="vi">{LANGS.vi}</option>
          <option value="en">{LANGS.en}</option>
          <option value="ja">{LANGS.ja}</option>
        </select>
      </label>
      <button type="submit" disabled={busy} className="btn-primary">
        {t('Lưu')}
      </button>
    </form>
  )
}

function Storage({ used, quota }: { used: number; quota: number }) {
  const t = useT()
  return (
    <section className={card}>
      <h2 className="mb-2 font-bold">{t('Dung lượng lưu trữ')}</h2>
      <p className="mb-2 text-sm">
        {t('Đã dùng {used} / {quota}', { used: megabytes(used), quota: megabytes(quota) })}
      </p>
      <progress className="w-full" max={quota} value={used} aria-label={t('Dung lượng đã dùng')} />
    </section>
  )
}

type PasswordErrors = { currentPassword?: string; newPassword?: string; confirm?: string }

function PasswordForm() {
  const t = useT()
  const toast = useToast()
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [confirm, setConfirm] = useState('')
  const [errors, setErrors] = useState<PasswordErrors>({})
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    const found: PasswordErrors = {}
    if (!current) found.currentPassword = t('Vui lòng nhập mật khẩu hiện tại')
    if (isWeak(next)) found.newPassword = t(WEAK_PASSWORD)
    if (next !== confirm) found.confirm = t('Mật khẩu nhập lại không khớp')
    setErrors(found)
    if (Object.keys(found).length) return
    setBusy(true)
    try {
      await api.put('/profile/password', { currentPassword: current, newPassword: next })
    } catch (e) {
      const details = apiError(e).details
      if (details?.currentPassword || details?.newPassword)
        setErrors(Object.fromEntries(Object.entries(details).map(([field, text]) => [field, serverText(text)])))
      else toast(errorMessage(e), 'error')
      return setBusy(false)
    }
    setCurrent('')
    setNext('')
    setConfirm('')
    setBusy(false)
    toast(t('Đã đổi mật khẩu.'))
  }

  return (
    <form id="password" onSubmit={submit} noValidate className={`${card} ${jump} space-y-4`}>
      <h2 className="font-bold">{t('Đổi mật khẩu')}</h2>
      <Field
        label={t('Mật khẩu hiện tại')}
        type="password"
        autoComplete="current-password"
        value={current}
        onChange={(e) => setCurrent(e.target.value)}
        error={errors.currentPassword}
      />
      <Field
        label={t('Mật khẩu mới')}
        type="password"
        autoComplete="new-password"
        hint={t(PASSWORD_RULE)}
        value={next}
        onChange={(e) => setNext(e.target.value)}
        error={errors.newPassword}
      />
      <Field
        label={t('Nhập lại mật khẩu mới')}
        type="password"
        autoComplete="new-password"
        value={confirm}
        onChange={(e) => setConfirm(e.target.value)}
        error={errors.confirm}
      />
      <button type="submit" disabled={busy} className="btn-primary">
        {t('Đổi mật khẩu')}
      </button>
    </form>
  )
}
