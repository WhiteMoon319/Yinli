import { httpFetch } from '../request.js'
import { eapi } from './crypto.js'

export const eapiRequest = (url, data, cookie) => {
  const headers = {
    'User-Agent': 'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/60.0.3112.90 Safari/537.36',
    origin: 'https://music.163.com',
  }
  if (cookie) headers.cookie = cookie
  return httpFetch('http://interface.music.163.com/eapi/batch', {
    method: 'post',
    headers,
    form: eapi(url, data),
  })
  // requestObj.promise = requestObj.promise.then(({ body }) => {
  //   // console.log(raw)
  //   console.log(body)
  //   // console.log(eapiDecrypt(raw))
  //   // return eapiDecrypt(raw)
  //   return body
  // })
  // return requestObj
}
