import {spawnSync} from 'node:child_process'
import {fileURLToPath} from 'node:url'
import {readSource,secret} from '../../source-http.mjs'

const [path='/base/',auth='anonymous',...extra]=process.argv.slice(2)
const origin='https://notes.kamacoder.com'
const url=new URL(path,origin)
if(extra.length||url.origin!==origin||url.search||url.hash||url.username||url.password||
   !/^\/(?:base|cpp|python|java|go|llm|interview)\/(?:[a-z0-9_-]+\/)*(?:[a-z0-9_.-]+\.html)?$/i.test(url.pathname))
  throw Error('Expected a notes.kamacoder.com directory or article path, without query or fragment')
const headers={}
if(auth==='--bearer')headers.Authorization='Bearer '+secret('KAMACODER_TOKEN')
else if(auth==='--cookie')headers.Cookie=secret('KAMACODER_COOKIE')
else if(auth!=='anonymous')throw Error('Choose --bearer or --cookie only if authorized')
const html=await readSource(url,origin,headers)
const result=spawnSync('python3',[fileURLToPath(new URL('./parse.py',import.meta.url)),url.href],{
  input:html,encoding:'utf8',maxBuffer:8*1024*1024,env:{PATH:process.env.PATH,PYTHONUTF8:'1'}
})
if(result.status!==0)throw Error(result.stderr||'Python 3 is required')
process.stdout.write(result.stdout)
