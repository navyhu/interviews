import {readFileSync} from 'node:fs'
import {parseEnv} from 'node:util'

export function secret(name){
  let value=process.env[name]
  if(!value){
    try{value=parseEnv(readFileSync(new URL('./.env',import.meta.url),'utf8'))[name]}
    catch(err){if(err.code!=='ENOENT')throw Error('Cannot read skills/.env')}
  }
  if(!value||/[\r\n]/.test(value))throw Error('Missing or invalid '+name+' in skills/.env')
  return value
}

export async function readSource(url,origin,headers={}){
  if(url.origin!==origin||url.username||url.password)throw Error('Unexpected source host')
  let response
  try{
    response=await fetch(url,{redirect:'manual',signal:AbortSignal.timeout(20000),headers})
  }catch{throw Error('Source request failed. Check network access.')}
  if(!response.ok)throw Error('HTTP '+response.status+' from '+origin+'. Stop and check access, redirects or rate limits.')
  const chunks=[]
  let size=0
  for await(const chunk of response.body){
    size+=chunk.length
    if(size>8*1024*1024)throw Error('Response exceeds 8 MiB. Narrow the request.')
    chunks.push(chunk)
  }
  return Buffer.concat(chunks).toString('utf8')
}
