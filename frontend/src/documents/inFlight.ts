/** Lệnh gọi AI đang chạy, giữ ngoài component: rời trang rồi quay lại thì nối tiếp chứ không gọi lần nữa. */
export function inFlight<T>() {
  const running = new Map<number, Promise<T>>()
  return {
    get: (key: number) => running.get(key),
    start(key: number, request: () => Promise<T>) {
      const promise = request().finally(() => running.delete(key))
      running.set(key, promise)
      return promise
    },
  }
}
