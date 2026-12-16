export const PASSWORD_RULE = 'Tối thiểu 8 ký tự, có cả chữ và số'
export const WEAK_PASSWORD = 'Mật khẩu yếu: cần tối thiểu 8 ký tự, có cả chữ và số'

/** Cùng luật với máy chủ (FR-AUTH-01). */
export const isWeak = (password: string) => password.length < 8 || !/\p{L}/u.test(password) || !/\d/.test(password)
