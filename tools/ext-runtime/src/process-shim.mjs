// Minimal process shim. It is intentionally inert: no file system, argv or env
// from the host is exposed to untrusted plugins.

const processShim = {
  env: {},
  platform: 'android',
  version: '',
  versions: {},
  browser: true,
  argv: [],
  cwd() { return '/' },
  nextTick(callback, ...args) {
    Promise.resolve().then(() => callback(...args))
  },
  on() { return this },
  once() { return this },
  off() { return this },
  addListener() { return this },
  removeListener() { return this },
  emit() { return false },
  hrtime(previous) {
    const now = Date.now()
    const sec = Math.floor(now / 1000)
    const nano = (now % 1000) * 1e6
    let seconds = sec
    let nanoseconds = nano
    if (Array.isArray(previous)) {
      seconds -= previous[0]
      nanoseconds -= previous[1]
      if (nanoseconds < 0) { seconds -= 1; nanoseconds += 1e9 }
    }
    return [seconds, nanoseconds]
  },
  uptime() { return 0 },
  memoryUsage() { return { rss: 0, heapTotal: 0, heapUsed: 0, external: 0 } },
}

export default processShim
