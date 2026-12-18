import {test} from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import {prepare} from './prepare.mjs'
const sample=()=>JSON.parse(readFileSync(new URL('../references/example.json',import.meta.url),'utf8'))
test('labels survive repeated preparation and keep the original link',()=>{
  const raw=sample(),result=prepare(raw)
  assert.deepEqual(prepare(result),result)
  assert.equal(result[0].sources[0].url,raw[0].sources[0].url)
  assert.match(result[0].sources[0].title,/候选人自述.*Infosys/)
  assert.match(result[0].sources[1].title,/答案依据/)
  assert.deepEqual(result[0].subcategorySlugs,{spring:'mvc'})
})
for(const [name,mutate] of [
  ['no interview',q=>q.sources.shift()],
  ['no answer evidence',q=>q.sources.pop()],
  ['repost',q=>q.sources[0].sourceType='SECOND_HAND'],
  ['no locator',q=>delete q.sources[0].locator],
  ['duplicate URL',q=>q.sources[1].url=q.sources[0].url+'?utm_source=repost'],
  ['wrong category',q=>q.categorySlugs=['java']],
  ['missing English',q=>delete q.translations.en]
]){
  test('reject '+name,()=>{const raw=sample();mutate(raw[0]);assert.throws(()=>prepare(raw))})
}
