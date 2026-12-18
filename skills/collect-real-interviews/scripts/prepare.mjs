import {readFileSync,writeFileSync} from 'node:fs'
import {pathToFileURL} from 'node:url'

const labels=new Map([
  ['FIRST_HAND','候选人自述 / Candidate'],
  ['INTERVIEWER','面试官自述 / Interviewer'],
  ['ANSWER_REFERENCE','答案依据 / Reference']
])
const nonempty=x=>typeof x==='string'&&x.trim().length>0
const slug=x=>nonempty(x)&&/^[a-z0-9-]{1,64}$/.test(x)
function uniqueURL(value){
  const u=new URL(value)
  if(!value.startsWith('https://')||u.username||u.password)throw Error('Expected public HTTPS URL')
  u.hash=''
  for(const k of [...u.searchParams.keys()]){
    if(/^(utm_.*|fbclid|gclid|sourceSSR|weFlow)$/i.test(k))u.searchParams.delete(k)
  }
  u.searchParams.sort()
  u.pathname=u.pathname.replace(/\/+$/,'')
  return u.href
}

export function prepare(data){
  if(!Array.isArray(data)||!data.length)throw Error('Expected non-empty question array')
  const ids=new Set()
  return data.map((item,i)=>{
    function requireField(ok,message){
      if(!ok)throw Error('Item '+(i+1)+': '+message)
    }
    requireField(nonempty(item?.externalId)&&!ids.has(item.externalId),'missing or duplicate externalId')
    ids.add(item.externalId)
    const parents=item.categorySlugs,children=item.subcategorySlugs
    requireField(Array.isArray(parents)&&parents.length&&new Set(parents).size===parents.length,'categorySlugs')
    requireField(children&&!Array.isArray(children)&&Object.keys(children).length===parents.length&&
      parents.every(p=>slug(p)&&Object.hasOwn(children,p)&&slug(children[p])),'subcategorySlugs')
    requireField(['EASY','MEDIUM','HARD','EXPERT'].includes(item.difficulty),'difficulty')
    for(const lang of ['zh-CN','en']){
      for(const field of ['title','promptMd','answerMd','analysisMd'])
        requireField(nonempty(item.translations?.[lang]?.[field]),lang+'.'+field)
      requireField(Array.isArray(item.topics)&&item.topics.length&&item.topics.every(t=>nonempty(t?.translations?.[lang]?.name)),lang+' topics')
    }
    requireField(Array.isArray(item.sources),'missing sources')
    const urls=new Set()
    const sources=item.sources.map(s=>{
      requireField(labels.has(s?.sourceType),'unsupported sourceType')
      for(const k of ['title','url','sourcePlatform','locator'])requireField(nonempty(s[k]),'source '+k)
      let key
      try{key=uniqueURL(s.url)}catch{requireField(false,'invalid HTTPS source URL')}
      requireField(!urls.has(key),'duplicate source URL')
      urls.add(key)
      const originalTitle=s.originalTitle||s.title
      const tag=[labels.get(s.sourceType),s.sourcePlatform,s.company,s.interviewRound,s.interviewDate].filter(nonempty).join(' · ')
      return {...s,originalTitle,title:'['+tag+'] '+originalTitle}
    })
    requireField(sources.some(s=>s.sourceType==='FIRST_HAND'||s.sourceType==='INTERVIEWER'),'missing interview evidence')
    requireField(sources.some(s=>s.sourceType==='ANSWER_REFERENCE'),'missing answer reference')
    return {...item,sources}
  })
}

if(process.argv[1]&&import.meta.url===pathToFileURL(process.argv[1]).href){
  const [input,output]=process.argv.slice(2)
  if(!input||!output)throw Error('Usage: node prepare.mjs raw.json ready.json')
  const items=prepare(JSON.parse(readFileSync(input,'utf8')))
  const paths=new Map(),sources=new Map()
  const increment=(map,k)=>map.set(k,(map.get(k)||0)+1)
  for(const item of items){
    for(const [parent,child] of Object.entries(item.subcategorySlugs))increment(paths,parent+'/'+child)
    for(const s of item.sources)increment(sources,s.sourceType+' / '+s.sourcePlatform)
  }
  writeFileSync(output,JSON.stringify(items,null,2)+'\n',{flag:'wx',mode:0o600})
  console.log({questions:items.length,placements:Object.fromEntries(paths),sourceRecords:Object.fromEntries(sources)})
}
