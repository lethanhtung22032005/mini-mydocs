import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { api } from '../api/client'
import { apiError, errorMessage } from '../api/errors'
import { Field } from '../components/Field'
import { AuthShell } from './AuthShell'

const RULE = 'Tối thiểu 8 ký tự, có cả chữ và số'

type Errors = Partial<Record<'fullName' | 'email' | 'password' | 'form', string>>

/** Cùng luật với máy chủ (FR-AUTH-01); máy chủ vẫn là nơi quyết định. */
function validate(fullName: string, email: string, password: string): Errors {
  const errors: Errors = {}
  if (!fullName.trim()) errors.fullName = 'Vui lòng nhập họ tên'
  if (!/^\S+@\S+$/.test(email.trim())) errors.email = 'Email không hợp lệ'
  if (password.length < 8 || !/\p{L}/u.test(password) || !/\d/.test(password)) {
    errors.password = 'Mật khẩu yếu: cần tối thiểu 8 ký tự, có cả chữ và số'
  }
  return errors
}

export function RegisterPage() {
  const navigate = useNavigate()
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [errors, setErrors] = useState<Errors>({})
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    const found = validate(fullName, email, password)
    setErrors(found)
    if (Object.keys(found).length) return
    setBusy(true)
    try {
      await api.post('/auth/register', { fullName: fullName.trim(), email: email.trim(), password })
      await navigate('/login', { state: { registered: true } })
    } catch (e) {
      setErrors(apiError(e).code === 'EMAIL_EXISTS' ? { email: errorMessage(e) } : { form: errorMessage(e) })
      setBusy(false)
    }
  }

  return (
    <AuthShell title="Đăng ký" subtitle="Tạo tài khoản để bắt đầu quản lý kho tài liệu của bạn.">
      {errors.form && (
        <p role="alert" className="notice-error">
          {errors.form}
        </p>
      )}
      <form onSubmit={submit} noValidate className="space-y-4">
        <Field
          label="Họ tên"
          autoComplete="name"
          maxLength={100}
          value={fullName}
          onChange={(e) => setFullName(e.target.value)}
          error={errors.fullName}
        />
        <Field
          label="Email"
          type="email"
          autoComplete="email"
          value={email}
          onChange={(e) => setEmail(e.target.value)}
          error={errors.email}
        />
        <Field
          label="Mật khẩu"
          type="password"
          autoComplete="new-password"
          hint={RULE}
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          error={errors.password}
        />
        <button type="submit" disabled={busy} className="btn-primary w-full">
          Đăng ký
        </button>
      </form>
      <p className="mt-4 border-t border-slate-200 pt-4 text-center">
        Đã có tài khoản?{' '}
        <Link to="/login" className="font-semibold text-primary">
          Đăng nhập
        </Link>
      </p>
    </AuthShell>
  )
}
