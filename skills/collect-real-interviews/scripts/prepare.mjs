import {prepareQuestions} from '../../prepare-questions.mjs'
import {readFileSync,writeFileSync} from 'node:fs'
import {pathToFileURL} from 'node:url'

const labels=new Map([
  ['FIRST_HAND','候选人自述 / Candidate'],
  ['INTERVIEWER','面试官自述 / Interviewer'],
  ['ANSWER_REFERENCE','答案依据 / Reference']
])
export function prepare(data){
  return prepareQuestions(data,labels,(sources,requireField)=>{
    requireField(sources.some(s=>s.sourceType==='FIRST_HAND'||s.sourceType==='INTERVIEWER'),'missing interview evidence')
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
