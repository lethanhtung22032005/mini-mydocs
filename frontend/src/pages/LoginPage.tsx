import { useState, type FormEvent } from 'react'
import { Link, useLocation } from 'react-router'
import { errorMessage } from '../api/errors'
import { useAuth } from '../auth/context'
import { Field } from '../components/Field'
import { AuthShell } from './AuthShell'

export function LoginPage() {
  const { session, login } = useAuth()
  const location = useLocation()
  const registered = (location.state as { registered?: boolean } | null)?.registered
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (!email.trim() || !password) return setError('Vui lòng nhập email và mật khẩu.')
    setBusy(true)
    setError('')
    try {
      await login(email.trim(), password)
    } catch (e) {
      setError(errorMessage(e))
      setBusy(false)
    }
  }

  return (
    <AuthShell title="Đăng nhập" subtitle="Nhập thông tin tài khoản để truy cập kho tài liệu của bạn.">
      {session.status === 'anonymous' && session.reason === 'expired' && (
        <p className="notice-warn">Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.</p>
      )}
      {registered && !error && <p className="notice-ok">Đăng ký thành công, mời bạn đăng nhập.</p>}
      {error && (
        <p role="alert" className="notice-error">
          {error}
        </p>
      )}
      <form onSubmit={submit} noValidate className="space-y-4">
        <Field
          label="Email"
          type="email"
          autoComplete="email"
          value={email}
          onChange={(e) => setEmail(e.target.value)}
        />
        <Field
          label="Mật khẩu"
          type="password"
          autoComplete="current-password"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
        />
        <button type="submit" disabled={busy} className="btn-primary w-full">
          Đăng nhập
        </button>
      </form>
      <p className="mt-4 text-center text-sm text-slate-500">Tài khoản tạm khóa đăng nhập 15 phút sau 5 lần sai</p>
      <p className="mt-4 border-t border-slate-200 pt-4 text-center">
        Chưa có tài khoản?{' '}
        <Link to="/register" className="font-semibold text-primary">
          Đăng ký
        </Link>
      </p>
    </AuthShell>
  )
}
