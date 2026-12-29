import { configure } from '@testing-library/react'

// jsdom khai trình duyệt tiếng Anh; test viết theo giao diện tiếng Việt
Object.defineProperty(navigator, 'languages', { value: ['vi-VN'], configurable: true })

// Trang tải lười (PDF, chat) lần đầu có thể mất hơn 1 giây mặc định
configure({ asyncUtilTimeout: 5000 })
