// esbuild --inject target: provides Node globals to bundled libraries that
// reference free identifiers such as Buffer/process/global.

import { Buffer } from 'buffer'
import process from './process-shim.mjs'

const global = globalThis

export { Buffer, process, global }
