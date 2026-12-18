<script setup lang="ts">
import {difficultyOptions} from "./difficulties"
import {ref,reactive,onMounted} from 'vue'
import {useI18n} from 'vue-i18n'
const {t,locale}=useI18n()
const props=defineProps<{api:Function,cats:any[]}>()
const emit=defineEmits(['reload'])
const api=props.api
const maintenance=ref(false),changes=ref<any[]>([])
const keys=ref<any[]>([]),pending=ref<any[]>([]),review=ref(false),secret=ref('')
const languages=['zh-CN','en']
const category=reactive({slug:'',labels:{}})
const difficulty=ref('UNRATED')
const slug=ref('java'),url=ref('')
const child=ref('general'),parent=ref('java')
const newChild=reactive({slug:'',labels:{}})
async function createChild(){
  await change('categories/'+parent.value+'/subcategories','POST',newChild)
  slug.value=parent.value
  child.value=newChild.slug
  newChild.slug=''
  newChild.labels={}
}
const newSolution=(programmingLanguage='C++')=>({programmingLanguage,code:'',timeComplexity:'',spaceComplexity:''})
const solutions=ref([newSolution()])
const fields={title:'title',promptMd:'prompt',answerMd:'answer',analysisMd:'analysis'}
const texts=ref<any>({'zh-CN':{},en:{}}),topics=ref<any>({'zh-CN':{},en:{}})
async function refresh(){
  review.value=(await api('admin/import-settings')).reviewRequired
  changes.value=await api('admin/changes')
  keys.value=await api('admin/api-keys')
  const [zh,en]=await Promise.all(languages.map(l=>api('questions?pending=true&locale='+l)))
  pending.value=zh.map(q=>({...q,other:en.find(x=>x.id===q.id)}))
}
onMounted(refresh)
async function change(path:string,method:string,data?:any){
  const result=await api('admin/'+path,method,data)
  if(result?.secret)secret.value=result.secret
  await refresh();emit('reload')
  return result
}
const images=ref<Record<string,string>>({})
const reading=ref(false)
async function submit(){
  if(reading.value)return
  const body=JSON.stringify(texts.value)
  const attached=Object.fromEntries(Object.entries(images.value).filter(([key])=>body.includes('(image:'+key+')')))
  const result=await change('questions','POST',{externalId:crypto.randomUUID(),categorySlugs:[slug.value],subcategorySlugs:{[slug.value]:child.value},difficulty:difficulty.value,translations:texts.value,images:attached,
    topics:[{translations:topics.value}],...(url.value?{leetcodeUrl:url.value,solutions:solutions.value}:{})})
  if(result.status==='CREATED'){images.value={};texts.value={'zh-CN':{},en:{}};topics.value={'zh-CN':{},en:{}};url.value='';solutions.value=[newSolution()]}
  alert(result.status)
}
async function attach(e:Event){
  const input=e.target as HTMLInputElement
  const files=Array.from(input.files||[])
  input.value=''
  reading.value=true
  try{
    for(const file of files){
      const key='fig'+(Object.keys(images.value).length+1)
      images.value[key]=await new Promise<string>((resolve,reject)=>{
        const reader=new FileReader()
        reader.onload=()=>resolve(String(reader.result).split(',')[1])
        reader.onerror=()=>reject(reader.error)
        reader.readAsDataURL(file)
      })
      for(const l of languages)texts.value[l].promptMd=(texts.value[l].promptMd||'')+'\n!['+(l==='en'?'Diagram':'示意图')+'](image:'+key+')'
    }
  }finally{reading.value=false}
}
</script>
<template>
<details open><summary>{{t('create')}}</summary>
<form @submit.prevent="change('categories','POST',category)">
<input required v-model="category.slug" pattern="[a-z0-9-]+" :placeholder="t('slug')">
<input required v-for="l in languages" v-model="category.labels[l]" :placeholder="l">
<button class="primary">{{t('save')}}</button></form></details>
<details><summary>{{t('createChild')}}</summary>
<form @submit.prevent="createChild">
<label>{{t('categories')}}<select v-model="parent"><option v-for="c in cats" :value="c.slug">{{c.labels[locale]}}</option></select></label>
<input required v-model="newChild.slug" pattern="[a-z0-9-]+" :placeholder="t('slug')">
<input required v-for="l in languages" v-model="newChild.labels[l]" :placeholder="l">
<button class="primary">{{t('save')}}</button></form></details>
<details><summary>{{t('add')}}</summary>
<form @submit.prevent="submit">
<label>{{t('categories')}}<select v-model="slug" @change="child='general'"><option v-for="c in cats" :value="c.slug">{{c.labels[locale]}}</option></select></label>
<label>{{t('children')}}<select required v-model="child"><option v-for="k in cats.find(c=>c.slug===slug)?.subcategories" :value="k.slug">{{k.labels[locale]}}</option></select></label>
<label>{{t('difficulty')}}<select v-model="difficulty"><option v-for="d in difficultyOptions" :value="d">{{t(d)}}</option></select></label>
<div class="pair"><div v-for="l in languages"><h3>{{l}}</h3>
<input required v-model="topics[l].name" :placeholder="t('topic')">
<textarea v-for="(label,key) in fields" required v-model="texts[l][key]" :placeholder="t(label)+' · Markdown'"></textarea></div></div>
<label>{{t('image')}}<input type="file" accept="image/png,image/jpeg" multiple :disabled="reading" @change="attach"></label>
<input v-model="url" :required="slug==='leetcode'" placeholder="LeetCode URL">
<template v-if="url">
<fieldset v-for="(sol,i) in solutions" :key="i">
<input required v-model.trim="sol.programmingLanguage" :placeholder="t('programmingLanguage')">
<textarea required rows="7" spellcheck="false" v-model="sol.code" :placeholder="t('solutionCode')"></textarea>
<input required v-model="sol.timeComplexity" :placeholder="t('timeComplexity')">
<input required v-model="sol.spaceComplexity" :placeholder="t('spaceComplexity')">
<button v-if="solutions.length>1" type="button" @click="solutions.splice(i,1)">{{t('removeSolution')}}</button>
</fieldset>
<button type="button" @click="solutions.push(newSolution(''))">+ {{t('addSolution')}}</button>
</template>
<button :disabled="reading" class="primary">{{t('publish')}}</button></form></details>
<details><summary>{{t('pending')}} · {{pending.length+changes.length}}</summary>
<label class="row"><input type="checkbox" v-model="review" @change="change('import-settings','PUT',{reviewRequired:review})">{{t('review')}}</label>
<section v-for="item in changes" :key="item.id">
<h3>{{t(item.command.action)}} · {{item.command.category}} · {{item.title}}</h3>
<small>{{item.command.questionId}} · {{item.categories.join(" / ")}}</small>
<pre v-if="item.command.patch" class="wrap">{{JSON.stringify(item.command.patch,null,2)}}</pre>
<button class="primary" @click="change('changes/'+item.id+'?approve=true','POST')">{{t('approve')}}</button>
<button @click="change('changes/'+item.id+'?approve=false','POST')">{{t('reject')}}</button>
</section>
<div v-for="q in pending"><small>{{q.categorySlugs.map(p=>p+'/'+q.subcategorySlugs[p]).join(' · ')}}</small><template v-for="v in [q,q.other]"><section v-if="v"><h3>{{v.title}}</h3><p>{{v.promptMd}}</p><p>{{v.answerMd}}</p><p>{{v.analysisMd}}</p></section></template><section v-for="sol in q.solutions">{{sol.programmingLanguage}}<pre>{{sol.code}}</pre></section><button @click="change('questions/publish','POST',[q.id])">{{t('publish')}}</button></div>
</details>
<details><summary>API Keys</summary>
<label class="row"><input type="checkbox" v-model="maintenance">{{t('maintenance')}}</label>
<button @click="change('api-keys?maintenance='+maintenance,'POST')">{{t('key')}}</button>
<pre class="wrap" v-if="secret">{{secret}}</pre>
<div v-for="k in keys">{{k.id}} <small v-if="k.maintenance">{{t('maintenance')}}</small> <button @click="change('api-keys/'+k.id,'DELETE')">{{t('revoke')}}</button></div>
</details>
</template>
