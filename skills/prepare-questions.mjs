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

export function prepareQuestions(data,labels,validateEvidence){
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
    validateEvidence(sources,requireField)
    requireField(sources.some(s=>s.sourceType==='ANSWER_REFERENCE'),'missing answer reference')
    return {...item,sources}
  })
}
