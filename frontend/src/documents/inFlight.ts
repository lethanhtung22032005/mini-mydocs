/** Lệnh gọi AI đang chạy, giữ ngoài component: rời trang rồi quay lại thì nối tiếp chứ không gọi lần nữa. */
export function inFlight<T, K = number>() {
  const running = new Map<K, Promise<T>>()
  return {
    get: (key: K) => running.get(key),
    start(key: K, request: () => Promise<T>) {
      const promise = request().finally(() => running.delete(key))
      running.set(key, promise)
      return promise
    },
  }
}
