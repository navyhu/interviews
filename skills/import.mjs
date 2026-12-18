import {readFileSync} from 'node:fs'
import {randomUUID} from 'node:crypto'
import {parseEnv} from 'node:util'

let local={}
try{
  local=parseEnv(readFileSync(new URL('./.env',import.meta.url),'utf8'))
}catch(error){
  if(error.code!=='ENOENT')throw error
}
const [env='test',file,flag]=process.argv.slice(2)
if(!/^[a-z][a-z0-9_]*$/.test(env)||!file||flag&&flag!=='--write')throw Error('Usage: node skills/import.mjs test questions.json [--write]')
const config=k=>{
  const name='INTERVIEWS_'+env.toUpperCase()+'_'+k
  return process.env[name]??local[name]
}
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
const print=value=>console.log(JSON.stringify(value,null,2))
if(file==='context'){print(ctx);process.exit(0)}
function parentFor(slug){
  const parent=ctx.categories.find(c=>c.slug===slug)
  if(!parent)throw Error('Unknown category: '+slug+'. Check context.')
  return parent
}
function checkChild(parent,slug){
  if(!parentFor(parent).subcategories?.some(c=>c.slug===slug))
    throw Error('Unknown subcategory: '+parent+'/'+slug+'. Check context.')
}
if(file.startsWith('list:')){
  const [category,child,...extra]=file.slice(5).split('/')
  parentFor(category)
  if(extra.length)throw Error('Expected list:parent/child')
  const params=new URLSearchParams({category})
  if(child!==undefined){
    checkChild(category,child)
    params.set('subcategory',child)
  }
  print(await call('agent/questions?'+params))
  process.exit(0)
}
const data=JSON.parse(readFileSync(file,'utf8'))
if(data?.createCategory||data?.createSubcategory){
  if(Object.keys(data).length!==1)throw Error('Use a separate file for each category or subcategory')
  const child=Boolean(data.createSubcategory)
  const body={...(child?data.createSubcategory:data.createCategory),environment:env,instanceId}
  if(child)parentFor(body.parent)
  else if('parent' in body)throw Error('Use createSubcategory when a parent is specified')
  const endpoint=child?'agent/subcategories':'agent/categories'
  print(await call(endpoint+'?dryRun=true',body))
  if(flag){
    if(!ctx.maintenance||ctx.reviewRequired)throw Error('Category creation requires maintenance permission and review disabled. Ask an administrator to create it.')
    print(await call(endpoint+'?dryRun=false',body))
  }
  process.exit(0)
}
if(data && !Array.isArray(data) && Array.isArray(data.changes)){
  if(!data.changes.length || new Set(data.changes.map(c=>c.questionId)).size!==data.changes.length)
    throw Error('Use one command per question')
  if(flag&&!ctx.maintenance)throw Error('Maintenance permission required')
  const commands=data.changes.map(c=>{
    if(!ctx.categories.some(k=>k.slug===c.category)||!c.questionId||!Number.isInteger(c.revision))
      throw Error('Check category, questionId and revision against list:<slug>')
    if(c.patch?.subcategory!==undefined)checkChild(c.category,c.patch.subcategory)
    return {...c,environment:env,instanceId}
  })
  for(const command of commands){
    const preview=await call('agent/changes?dryRun=true',command)
    print({questionId:command.questionId,action:command.action,preview})
  }
  if(flag)for(const command of commands){
    const result=await call('agent/changes?dryRun=false',command)
    print({questionId:command.questionId,action:command.action,result})
  }
  process.exit(0)
}
if(!Array.isArray(data)||new Set(data.map(i=>i.externalId)).size!==data.length)throw Error('Expected array with unique externalId values')
for(const item of data){
  for(const parent of item.categorySlugs||[]){
    if(!item.subcategorySlugs)console.warn(item.externalId,'legacy input, using',parent+'/general')
    checkChild(parent,item.subcategorySlugs?item.subcategorySlugs[parent]:'general')
  }
}
for(let i=0;i<data.length;i+=50){
  const batch={environment:env,instanceId,batchId:randomUUID(),items:data.slice(i,i+50)}
  const preview=await call('imports/questions?dryRun=true',batch)
  console.log(env,batch.batchId,preview)
  const items=batch.items.filter((_,j)=>preview[j].status==='WOULD_CREATE')
  if(flag&&items.length)console.log(await call('imports/questions?dryRun=false',{...batch,items}))
}
