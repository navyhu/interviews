import {readFileSync} from 'node:fs'
import {randomUUID} from 'node:crypto'
const [env='test',file,flag]=process.argv.slice(2)
if(!/^[a-z][a-z0-9_]*$/.test(env)||!file||flag&&flag!=='--write')throw Error('Usage: node skills/import.mjs test questions.json [--write]')
const config=k=>process.env['INTERVIEWS_'+env.toUpperCase()+'_'+k]
const service=new URL(config('URL')||(env==='test'?'http://127.0.0.1:8080':''))
if(service.protocol!=='https:'&&!(env==='test'&&service.protocol==='http:'&&['localhost','127.0.0.1'].includes(service.hostname)))throw Error('HTTPS required')
const key=config('KEY'),instanceId=config('INSTANCE')||(env==='test'?'local':null)
if(!key||!instanceId)throw Error('Missing instance or key')
async function call(path,body){
  for(let n=0;n<4;n++){
    let r
    try{
      r=await fetch(new URL('/api/v1/'+path,service),{method:body?'POST':'GET',redirect:'error',signal:AbortSignal.timeout(30000),
        headers:{Authorization:'Bearer '+key,'Content-Type':'application/json'},body:JSON.stringify(body)})
    }catch(e){if(n===3)throw e}
    if(r?.ok)return r.json()
    if(r&&r.status!==429&&r.status<500)throw Error('HTTP '+r.status)
    if(n===3)throw Error('Retry limit')
    await new Promise(res=>setTimeout(res,1000*(Number(r?.headers.get('Retry-After'))||2**n)))
  }
}
const ctx=await call('agent/context')
if(ctx.instanceId!==instanceId||ctx.environment!==env)throw Error('Wrong target')
if(file==='context'){console.log(ctx);process.exit(0)}
const data=JSON.parse(readFileSync(file,'utf8'))
if(!Array.isArray(data)||new Set(data.map(i=>i.externalId)).size!==data.length)throw Error('Expected array with unique externalId values')
for(let i=0;i<data.length;i+=50){
  const batch={environment:env,instanceId,batchId:randomUUID(),items:data.slice(i,i+50)}
  const preview=await call('imports/questions?dryRun=true',batch)
  console.log(env,batch.batchId,preview)
  const items=batch.items.filter((_,j)=>preview[j].status==='WOULD_CREATE')
  if(flag&&items.length)console.log(await call('imports/questions?dryRun=false',{...batch,items}))
}
