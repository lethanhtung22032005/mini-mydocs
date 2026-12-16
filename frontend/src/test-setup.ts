import { configure } from '@testing-library/react'

// Trang tải lười (PDF, chat) lần đầu có thể mất hơn 1 giây mặc định
configure({ asyncUtilTimeout: 5000 })
