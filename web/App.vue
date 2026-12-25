<script setup lang="ts">
import {ref,computed,reactive,onMounted,watch,nextTick} from 'vue'
import {useI18n} from 'vue-i18n'
import MarkdownIt from 'markdown-it'
import {difficultyOptions} from './difficulties'
import Admin from './Admin.vue'
const {locale,t}=useI18n()
const md=new MarkdownIt({html:false})
md.renderer.rules.image=(tokens,i)=>{
  const id=tokens[i].attrGet('src')?.match(/^asset:([a-f0-9]{64})$/)?.[1]
  return id?'<img src="/api/v1/assets/'+id+'" alt="'+md.utils.escapeHtml(tokens[i].content)+'">':''
}
const me=ref<any>({}), cats=ref<any[]>([]), items=ref<any[]>([])
import Bulk from './Bulk.vue'
const treeSearch=ref(''),search=ref('')
const tree=computed(()=>{
  const key=treeSearch.value.trim().toLowerCase()
  const matches=(c:any)=>[c.slug,...Object.values(c.labels)].some(v=>String(v).toLowerCase().includes(key))
  return cats.value.map(c=>({...c,children:matches(c)?c.subcategories:c.subcategories.filter(matches)}))
    .filter(c=>matches(c)||c.children.length)
})
function bulk(action:number,c?:any){
  const target=c?childPaths:selected
  const options=c?c.children.map(k=>c.slug+'/'+k.slug):tree.value.map(k=>k.slug)
  const result=new Set(target.value)
  for(const key of options){
    if(action===0||(action===2&&!result.has(key)))result.add(key)
    else result.delete(key)
  }
  target.value=[...result]
  if(c){
    if(target.value.some(k=>k.startsWith(c.slug+'/'))&&!selected.value.includes(c.slug))selected.value.push(c.slug)
  }else childPaths.value=childPaths.value.filter(k=>result.has(k.split('/')[0]))
}
function openCategory(parent:string){
  search.value=''
  selected.value=[parent]
  childPaths.value=[]
  expanded.value.add(parent)
  drawer.value=false
  nextTick(()=>{
    resume(parent)
    if(q.value)choose(q.value.id)
    else detail.value=false
  })
}
function resume(parent:string){
  const rows=list.value.filter(i=>i.categorySlugs.includes(parent))
  current.value=(rows.find(i=>i.id===me.value.positions?.[parent])||rows[0])?.id||''
  reveal()
}
function reveal(){
  if(window.innerWidth<768)return
  nextTick(()=>document.querySelector('.list .entry.active')?.scrollIntoView({block:'nearest'}))
}
let saving=Promise.resolve()
function remember(){
  const item=q.value
  if(!item||!me.value.email)return
  const account=me.value
  for(const slug of item.categorySlugs){
    if(selected.value.length&&!selected.value.includes(slug))continue
    if(account.positions[slug]===item.id)continue
    account.positions[slug]=item.id
    saving=saving.then(async()=>{
      if(account===me.value)await api('me/position','PUT',{slug,id:item.id})
    }).catch(()=>{if(account.positions[slug]===item.id)delete account.positions[slug]})
  }
}
const left=ref(Number(localStorage.recallLeft)||215),middle=ref(Number(localStorage.recallMiddle)||320)
function resize(e:PointerEvent,first:boolean){
  const handle=e.currentTarget as HTMLElement
  handle.setPointerCapture(e.pointerId)
  const width=first?left:middle
  const initial=width.value
  handle.onpointermove=event=>{
    width.value=Math.max(first?185:220,Math.min(first?420:600,initial+event.clientX-e.clientX))
  }
  handle.onlostpointercapture=()=>{
    handle.onpointermove=null
    localStorage.recallLeft=String(left.value)
    localStorage.recallMiddle=String(middle.value)
  }
}
const url=new URLSearchParams(location.search)
const selected=ref(url.getAll('c')),levels=ref(url.getAll('l'))
const childPaths=ref(url.getAll('s'))
const expanded=ref(new Set([...selected.value,...childPaths.value.map(path=>path.split('/')[0])]))
function toggleTree(parent:string){
  if(expanded.value.has(parent))expanded.value.delete(parent)
  else expanded.value.add(parent)
}
function toggleParent(parent:string){
  if(selected.value.includes(parent)){
    selected.value=selected.value.filter(v=>v!==parent)
    childPaths.value=childPaths.value.filter(v=>!v.startsWith(parent+'/'))
  }else{
    selected.value.push(parent)
    expanded.value.add(parent)
    nextTick(()=>resume(parent))
  }
}
function toggleChild(parent:string,child:string){
  const path=parent+'/'+child
  if(!selected.value.includes(parent))selected.value.push(parent)
  if(childPaths.value.includes(path))childPaths.value=childPaths.value.filter(v=>v!==path)
  else childPaths.value.push(path)
}
const pathsForFilter=computed(()=>{
  if(!childPaths.value.length||!selected.value.length)return childPaths.value
  return selected.value.flatMap(parent=>{
    const paths=childPaths.value.filter(v=>v.startsWith(parent+'/'))
    if(paths.length)return paths
    return cats.value.find(c=>c.slug===parent)?.subcategories.map(child=>parent+'/'+child.slug)||[]
  })
})
function pathLabels(item:any){
  return item.categorySlugs.map((parent:string)=>{
    const c=cats.value.find(c=>c.slug===parent)
    const child=c?.subcategories.find(k=>k.slug===item.subcategorySlugs[parent])
    return [c?.labels[locale.value]||parent,child?.labels[locale.value]].filter(Boolean).join(' › ')
  }).join(' · ')
}
const difficulties=ref(url.getAll('d').filter(d=>difficultyOptions.includes(d)))
const hideExcluded=ref(url.get('excluded')!=='show')
const changingExclusion=ref(false)
const statuses=['MASTERED','PARTIAL','UNFAMILIAR','UNSEEN']
const current=ref(''),show=ref(false),drawer=ref(false),detail=ref(false),notice=ref(''),wrap=ref(false)
const dialog=ref<HTMLDialogElement>(),mode=ref('login'),drafts=reactive<Record<string,string>>({})
const registering=ref(false)
const form=reactive({email:'',password:'',code:''})
const size=ref(5),queue=ref<string[]>([]),image=ref('')
const visibleItems=computed(()=>items.value.filter(i=>!hideExcluded.value||!i.excluded))
const pathCounts=computed(()=>{
  const counts=new Map<string,number>()
  for(const item of visibleItems.value){
    for(const parent of item.categorySlugs){
      const path=parent+'/'+item.subcategorySlugs[parent]
      counts.set(parent,(counts.get(parent)||0)+1)
      counts.set(path,(counts.get(path)||0)+1)
    }
  }
  return counts
})
const filtered=computed(()=>visibleItems.value.filter(i=>
  (!difficulties.value.length||difficulties.value.includes(i.difficulty))&&
  i.categorySlugs.some(parent=>
    (!selected.value.length||selected.value.includes(parent))&&
    (!pathsForFilter.value.length||pathsForFilter.value.includes(parent+'/'+i.subcategorySlugs[parent])))&&
  (!levels.value.length||levels.value.includes(i.level))))
const pool=computed(()=>queue.value.length?queue.value.map(id=>visibleItems.value.find(i=>i.id===id)).filter(Boolean):filtered.value)
const list=computed(()=>{
  const key=search.value.trim().toLowerCase()
  return key?pool.value.filter(i=>(i.title+' '+i.promptMd).toLowerCase().includes(key)):pool.value
})
const q=computed(()=>list.value.find(i=>i.id===current.value)||list.value[0])
const selectedLanguage=ref('')
function languageOf(sol:any){
  const name=sol.programmingLanguage.trim()
  return /^(c\+\+|cpp|cxx)$/i.test(name)?'C++':name
}
const codeLanguages=computed(()=>[...new Set<string>((q.value?.solutions||[]).map(languageOf))])
const activeLanguage=computed(()=>selectedLanguage.value||
  (codeLanguages.value.includes('C++')?'C++':codeLanguages.value[0]))
const visibleSolutions=computed(()=>(q.value?.solutions||[]).filter(sol=>languageOf(sol)===activeLanguage.value))
const index=computed(()=>list.value.indexOf(q.value))
let timer:number
function flash(msg:string){notice.value=msg;clearTimeout(timer);timer=window.setTimeout(()=>notice.value='',3500)}
async function api(path:string,method='GET',body?:any){
  const upload=body instanceof FormData
  const r=await fetch('/api/v1/'+path,{method,headers:{'X-Interviews':'1',...upload?{}:{'Content-Type':'application/json'}},body:upload?body:JSON.stringify(body),cache:'no-store'})
  if(!r.ok){flash(t(path==='auth/register'&&r.status===409?'emailTaken':path==='auth/register'&&r.status===400?'invalidRegistration':r.status===429?'limit':'error')+' · '+r.status);throw Error(path)}
  const text=await r.text()
  return text?JSON.parse(text):null
}
let generation=0
async function load(){
  const n=++generation
  document.documentElement.lang=locale.value
  const [categories,questions]=await Promise.all([api('categories'),api('questions?includeExcluded=true&locale='+locale.value)])
  if(n===generation){cats.value=categories;items.value=questions}
}
async function init(){
  me.value=await api('me')
  if(!me.value.email){levels.value=[];hideExcluded.value=true}
  if(me.value.locale)locale.value=me.value.locale
  await load()
  if(selected.value.length)resume(selected.value[0])
}
onMounted(init)
async function switchLang(){
  locale.value=locale.value==='en'?'zh-CN':'en'
  localStorage.lang=locale.value
  await load()
  if(me.value.email)await api('me/preferences','PATCH',{locale:locale.value})
}
function choose(id:string){current.value=id;remember();reveal();detail.value=true;show.value=false;if(window.matchMedia('(max-width:767px)').matches)window.scrollTo(0,0)}
watch(()=>q.value?.id,()=>{show.value=false;selectedLanguage.value=''})
watch([selected,childPaths,levels,difficulties,hideExcluded],()=>{
  const p=new URLSearchParams()
  selected.value.forEach(s=>p.append('c',s));levels.value.forEach(s=>p.append('l',s))
  childPaths.value.forEach(s=>p.append('s',s))
  difficulties.value.forEach(d=>p.append('d',d))
  if(!hideExcluded.value)p.set('excluded','show')
  history.replaceState({},'',location.pathname+'?'+p)
  queue.value=[];current.value=''
  if(selected.value.length)resume(selected.value[0])
},{deep:true})
async function shuffle(){
  search.value=''
  const result=await api('practice/random','POST',{categories:selected.value,subcategories:pathsForFilter.value,levels:levels.value,difficulties:difficulties.value,includeExcluded:!hideExcluded.value,count:size.value,locale:locale.value})
  queue.value=result.map(i=>i.id)
  if(queue.value.length)choose(queue.value[0]);else flash(t('empty'))
  drawer.value=false
}
async function moveQuestion(parent:string,event:Event){
  const field=event.target as HTMLSelectElement
  const item=q.value
  const subcategory=field.value
  field.value=item.subcategorySlugs[parent]
  field.disabled=true
  try{
    await api('admin/questions/'+item.id+'/subcategories/'+parent,'PUT',{subcategory,revision:item.revision})
    await load()
    queue.value=[]
    flash(t('done'))
  }finally{field.disabled=false}
}
async function toggleExclusion(){
  const item=q.value
  if(!item||changingExclusion.value)return
  changingExclusion.value=true
  const next=list.value[index.value+1]||list.value[index.value-1]
  try{
    await api('me/exclusions/'+item.id,item.excluded?'DELETE':'PUT')
    const updated=items.value.find(i=>i.id===item.id)
    if(updated)updated.excluded=!item.excluded
    if(updated?.excluded&&hideExcluded.value&&current.value===item.id)current.value=next?.id||''
    flash(t(updated?.excluded?'excludedNotice':'restoredNotice'))
  }finally{changingExclusion.value=false}
}
async function mark(level:string){
  const item=q.value
  await api('me/progress/'+item.id,level==='UNSEEN'?'DELETE':'PUT',{level})
  item.level=level
}
function open(modeName:string){mode.value=modeName;dialog.value?.showModal()}
async function authenticate(action:string){
  const body=action==='logout'?{}:action==='codes'?{email:form.email,purpose:'RESET_PASSWORD',locale:locale.value}:action==='reset-password'?{...form}:{email:form.email,password:form.password}
  if(registering.value)return
  registering.value=action==='register'
  try{await api('auth/'+action,'POST',body)}
  catch{return}
  finally{registering.value=false}
  if(action==='codes'){flash(t('done'));return}
  form.password='';form.code=''
  if(action==='logout')for(const key in drafts)delete drafts[key]
  if(action==='login'||action==='logout'){dialog.value?.close();queue.value=[];await init()}
  else{mode.value='login';flash(t('done'))}
}
function copy(text:string){navigator.clipboard.writeText(text||'').then(()=>flash(t('done')))}
function zoom(event:MouseEvent){if(event.target instanceof HTMLImageElement)image.value=event.target.src}
</script>

<template>
<header><div class="brand"><b>R</b> Recall</div><span class="subtitle">{{t('practice')}}</span>
<nav><button @click="switchLang">{{locale==='en'?'中文':'English'}}</button>
<button v-if="me.admin" @click="open('admin')">{{t('admin')}}</button>
<button class="primary" @click="me.email?authenticate('logout'):open('login')" :title="me.email">{{t(me.email?'logout':'login')}}</button></nav></header>
<main :style="{'--left':left+'px','--middle':middle+'px'}" :class="{reading:detail}">
<button class="mobile" @click="drawer=true">☰　{{t('filter')}} · {{selected.length+childPaths.length+levels.length+difficulties.length}}</button>
<div class="shade" v-if="drawer" @click="drawer=false"></div>
<aside :class="{drawer}">
<h3>{{t('categories')}}</h3>
<button class="row" :class="{active:!selected.length&&!childPaths.length}" @click="selected=[];childPaths=[]">{{t('all')}} <small>{{visibleItems.length}}</small></button>
<input type="search" v-model="treeSearch" :placeholder="locale==='en'?'Search categories':'搜索大类或子类'">
<Bulk @apply="bulk($event)"/>
<div v-for="c in tree" :key="c.slug">
<div class="tree-parent" :class="{active:selected.includes(c.slug)}">
<div class="row"><input type="checkbox" :aria-label="c.labels[locale]" :checked="selected.includes(c.slug)" :value="c.slug" @change="toggleParent(c.slug)">
<button class="category-name" @click="openCategory(c.slug)">{{c.labels[locale]}}</button><small>{{pathCounts.get(c.slug)||0}}</small></div>
<button :aria-label="c.labels[locale]+' '+t('children')" :aria-expanded="expanded.has(c.slug)" @click="toggleTree(c.slug)">{{expanded.has(c.slug)?'⌄':'›'}}</button>
</div>
<div class="tree-children" v-if="expanded.has(c.slug)||treeSearch.trim()">
<Bulk v-if="c.children.length" @apply="bulk($event,c)"/>
<label class="row" v-for="child in c.children" :key="child.slug">
<input type="checkbox" :value="c.slug+'/'+child.slug" :checked="childPaths.includes(c.slug+'/'+child.slug)" @change="toggleChild(c.slug,child.slug)">
{{child.labels[locale]}}<small>{{pathCounts.get(c.slug+'/'+child.slug)||0}}</small></label>
</div>
</div>
<h3>{{t('difficulty')}}</h3>
<label class="row" v-for="d in difficultyOptions" :key="d">
<input type="checkbox" v-model="difficulties" :value="d">{{t(d)}}</label>
<template v-if="me.email">
<label class="row hide-excluded"><input type="checkbox" v-model="hideExcluded">{{t('hideExcluded')}}</label>
<h3>{{t('levels')}}</h3>
<label class="row" v-for="s in statuses"><input type="checkbox" v-model="levels" :value="s">{{t(s)}}</label></template>
<hr><label class="row">{{t('batch')}} <input type="number" v-model.number="size" min="1" max="50"></label>
<button class="primary full" @click="shuffle">⤨　{{t('random')}}</button>
<button class="mobile full" @click="drawer=false">{{t('apply')}}</button>
</aside>
<button class="divider first" :aria-label="t('categories')" @pointerdown="resize($event,true)"></button>
<section class="list">
<input type="search" v-model="search" :placeholder="locale==='en'?'Search title or prompt':'搜索题名或题干'">
<h3>{{t('library')}} · {{list.length}}</h3>
<button v-if="queue.length" @click="queue=[]">{{t('end')}}</button>
<button class="entry" v-for="(i,n) in list" :key="i.id" :class="{active:i.id===q?.id}" @click="choose(i.id)">
<small>{{String(n+1).padStart(2,'0')}}　{{pathLabels(i)}} · {{t(i.difficulty)}}<span v-if="i.excluded"> · {{t('excluded')}}</span></small>{{i.title}}
<small v-if="me.email">{{t(i.level)}}</small></button>
<p v-if="!list.length">{{t('empty')}}</p>
</section>
<button class="divider" :aria-label="t('library')" @pointerdown="resize($event,false)"></button>
<article v-if="q" :key="q.id" @click="zoom">
<div class="bar"><button class="back" @click="detail=false">← {{t('library')}}</button>
<small>{{index+1}} / {{list.length}} · {{t(q.difficulty)}}</small>
<button v-if="me.email" class="exclude" :disabled="changingExclusion" @click="toggleExclusion">{{t(q.excluded?'restore':'exclude')}}</button>
<button :disabled="list.length<2" @click="choose(list[(index+1)%list.length].id)">{{t('next')}} →</button></div>
<div class="path-label">{{pathLabels(q)}}</div>
<details v-if="me.admin" :key="q.id">
<summary>{{t('moveChild')}}</summary>
<label v-for="parent in q.categorySlugs" :key="parent">
{{cats.find(c=>c.slug===parent)?.labels[locale]}}
<select :value="q.subcategorySlugs[parent]" @change="moveQuestion(parent,$event)">
<option v-for="child in cats.find(c=>c.slug===parent)?.subcategories" :key="child.slug" :value="child.slug">{{child.labels[locale]}}</option>
</select></label>
</details>
<span class="tag" v-for="topic in q.topics">{{topic.translations[locale].name}}</span>
<h1>{{q.title}}</h1>
<div v-html="md.render(q.promptMd)"></div>
<template v-if="q.leetcodeUrl || q.kamaUrl">
<textarea rows="8" spellcheck="false" v-model="drafts[q.id]" :placeholder="t('draft')"></textarea>
<div class="bar"><button @click="copy(drafts[q.id])">{{t('copy')}}</button><a :href="q.leetcodeUrl || q.kamaUrl" target="_blank" rel="noopener noreferrer">{{t(q.kamaUrl?'openKama':'open')}}</a></div>
</template>
<button class="outline" @click="show=!show">{{t(show?'hide':'reveal')}} {{show?'−':'+'}}</button>
<section v-if="show" class="answer">
<h3>{{t('answer')}}</h3><div v-html="md.render(q.answerMd)"></div>
<h3>{{t('analysis')}}</h3><div v-html="md.render(q.analysisMd)"></div>
<label v-if="codeLanguages.length" class="code-language">{{t('programmingLanguage')}}
<select :value="activeLanguage" @change="selectedLanguage=($event.target as HTMLSelectElement).value">
<option v-for="language in codeLanguages" :key="language" :value="language">{{language}}</option>
</select></label>
<div v-for="sol in visibleSolutions"><div class="bar">{{sol.programmingLanguage}}
<button @click="wrap=!wrap">{{t('wrap')}}</button><button @click="copy(sol.code)">{{t('copy')}}</button></div>
<pre :class="{wrap}">{{sol.code}}</pre><small>{{sol.timeComplexity}} · {{sol.spaceComplexity}}</small></div>
<template v-for="s in q.sources"><a v-if="/^https:\/\//.test(s.url)" :href="s.url" target="_blank" rel="noopener noreferrer">{{s.title||t('sources')}} ↗ </a></template>
</section>
<footer :class="{progress:me.email}"><template v-if="me.email"><button v-for="s in statuses" :class="{active:s===q.level}" @click="mark(s)">{{t(s)}}</button></template>
<button v-else @click="open('login')">{{t('signin')}} →</button></footer>
</article>
<article v-else>{{t('empty')}} <button @click="detail=false">{{t('back')}}</button></article>
</main>
<dialog ref="dialog" @close="mode='login';form.password='';form.code=''" :class="{wide:mode==='admin'}">
<div class="bar"><h2>{{t(mode)}}</h2><button @click="dialog?.close()">✕</button></div>
<Admin v-if="mode==='admin'" :api="api" :cats="cats" @reload="load" />
<form v-else @submit.prevent="authenticate(mode)">
<input type="email" required v-model="form.email" :placeholder="t('email')">
<input type="password" required minlength="8" maxlength="128" v-model="form.password" :placeholder="t('password')">
<div class="bar" v-if="mode==='reset-password'"><input required v-model="form.code" :placeholder="t('code')"><button type="button" @click="authenticate('codes')">{{t('send')}}</button></div>
<button :disabled="registering" class="primary full">{{t(mode)}}</button>
<template v-for="m in ['login','register','reset-password']"><button v-if="m!==mode" :disabled="registering" type="button" @click="mode=m">{{t(m)}}</button></template>
</form><p v-if="notice">{{notice}}</p>
</dialog>
<div class="toast" role="status" v-if="notice">{{notice}}</div>
<div class="zoom" v-if="image" @click="image=''"><img :src="image"></div>
</template>
