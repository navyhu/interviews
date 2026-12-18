import {readFileSync,writeFileSync} from 'node:fs'
import {pathToFileURL} from 'node:url'
import {prepareQuestions} from './prepare-questions.mjs'

const labels=new Map([['COMMUNITY','八股整理 / Study notes'],['ANSWER_REFERENCE','答案依据 / Reference']])
export function prepareStudy(data){
  return prepareQuestions(data,labels,(sources,check)=>{
    const evidence=sources.filter(s=>s.sourceType==='COMMUNITY')
    check(evidence.length,'missing question source')
    for(const s of evidence){
      const u=new URL(s.url)
      check(!u.search&&!u.port,'use a canonical source URL without query parameters')
      if(s.sourcePlatform==='KamaCoder'){
        check(u.hostname==='notes.kamacoder.com'&&/^\/(base|cpp|python|java|go|llm|interview)\/.+\.html$/i.test(u.pathname),'expected a KamaCoder article')
      }else{
        check(s.sourcePlatform==='GitHub'&&u.hostname==='github.com','unsupported source platform')
        check(/^\/[\w-]+\/[\w.-]+\/blob\/[a-f0-9]{40}\/.+\.(md|mdx|rst|txt)$/i.test(u.pathname)&&
          /^#L[1-9]\d*(-L[1-9]\d*)?$/.test(u.hash),'expected GitHub commit permalink with line number')
      }
    }
    for(const s of sources){
      const u=new URL(s.url)
      check(![...u.searchParams.keys()].some(k=>/token|signature|password|api[_-]?key|cookie|session/i.test(k)),'credential-like query parameter')
    }
  })
}

if(process.argv[1]&&import.meta.url===pathToFileURL(process.argv[1]).href){
  const [input,output]=process.argv.slice(2)
  if(!input||!output)throw Error('Usage: node skills/prepare-study.mjs raw.json ready.json')
  const items=prepareStudy(JSON.parse(readFileSync(input,'utf8')))
  writeFileSync(output,JSON.stringify(items,null,2)+'\n',{flag:'wx',mode:0o600})
  const counts=new Map()
  for(const item of items){
    for(const [parent,child] of Object.entries(item.subcategorySlugs)){
      const path=parent+'/'+child
      counts.set(path,(counts.get(path)||0)+1)
    }
  }
  console.log({questions:items.length,placements:Object.fromEntries(counts)})
}
