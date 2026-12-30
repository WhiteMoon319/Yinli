// Entry point bundled to assets/ext/libs.js. It installs globalThis.__yinliLibs
// (the module table consumed by runtime.js's require()) and exposes Buffer /
// process globals before any plugin script runs.

import * as bufferNs from 'buffer'
import CryptoJS from 'crypto-js'
import * as cheerioNs from 'cheerio'
import he from 'he'
import qs from 'qs'
import bigInt from 'big-integer'
import dayjs from 'dayjs'
import * as pakoNs from 'pako'

import axios from './axios-shim.mjs'
import * as cryptoNs from './crypto-shim.mjs'
import * as urlNs from './url-shim.mjs'
import * as querystringNs from './querystring-shim.mjs'
import * as zlibNs from './zlib-shim.mjs'
import * as stringDecoderNs from './string-decoder-shim.mjs'
import processShim from './process-shim.mjs'

const BufferCtor = bufferNs.Buffer || bufferNs

function withDefault(moduleObject) {
  const object = Object.assign({}, moduleObject)
  if (!object.default) object.default = object
  return object
}

const cheerio = (cheerioNs && typeof cheerioNs.load === 'function') ? cheerioNs : (cheerioNs.default || cheerioNs)
const pako = (pakoNs && typeof pakoNs.inflate === 'function') ? pakoNs : (pakoNs.default || pakoNs)
const bufferModule = withDefault(bufferNs)
const cryptoModule = withDefault(cryptoNs)
const urlModule = withDefault(urlNs)
const querystringModule = withDefault(querystringNs)
const zlibModule = withDefault(zlibNs)
const stringDecoderModule = withDefault(stringDecoderNs)

const libs = {
  axios,
  cheerio,
  'crypto-js': CryptoJS.default || CryptoJS,
  he: he.default || he,
  qs: qs.default || qs,
  'big-integer': bigInt.default || bigInt,
  dayjs: dayjs.default || dayjs,
  pako,
  buffer: bufferModule,
  crypto: cryptoModule,
  url: urlModule,
  querystring: querystringModule,
  zlib: zlibModule,
  string_decoder: stringDecoderModule,
}

// Aliases occasionally used by bundlers/plugins.
libs.cryptojs = libs['crypto-js']
libs.bigInt = libs['big-integer']
libs.stringDecoder = libs.string_decoder
libs['node:crypto'] = cryptoModule
libs['node:url'] = urlModule
libs['node:buffer'] = bufferModule
libs['node:querystring'] = querystringModule
libs['node:zlib'] = zlibModule
libs['node:string_decoder'] = stringDecoderModule

globalThis.__yinliLibs = libs
if (!globalThis.Buffer) globalThis.Buffer = BufferCtor
if (!globalThis.process) globalThis.process = processShim
if (!globalThis.global) globalThis.global = globalThis
