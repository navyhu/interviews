import {test} from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import {execFileSync} from 'node:child_process'
import {fileURLToPath} from 'node:url'
import {prepareStudy} from './prepare-study.mjs'
import {prepare} from './collect-real-interviews/scripts/prepare.mjs'
import {readSource} from './source-http.mjs'

function fixture(){
  const [q]=JSON.parse(readFileSync(new URL('./example.json',import.meta.url)))
  const ref={...q.sources[0],sourceType:'ANSWER_REFERENCE',sourcePlatform:'Java SE',locator:'Map'}
  q.sources=[{sourceType:'COMMUNITY',sourcePlatform:'GitHub',title:'Test',locator:'Test file line 20',
    url:'https://github.com/example/test/blob/'+'f'.repeat(40)+'/map.md#L20'},ref]
  return [q]
}
test('study sources are distinct from firsthand interviews',()=>{
  const raw=fixture()
  assert.throws(()=>prepare(raw))
  const result=prepareStudy(raw)
  assert.match(result[0].sources[0].title,/八股整理.*GitHub/)
  assert.deepEqual(prepareStudy(result),result)
  raw[0].sources[0].sourceType='FIRST_HAND'
  assert.throws(()=>prepareStudy(raw))
})
test('GitHub requires exact commit and lines',()=>{
  for(const url of ['https://github.com/example/test/blob/main/map.md#L2',fixture()[0].sources[0].url.split('#')[0]]){
    const raw=fixture()
    raw[0].sources[0].url=url
    assert.throws(()=>prepareStudy(raw))
  }
})
test('KamaCoder requires article URLs, not catalogs or credential-bearing links',()=>{
  const raw=fixture(),s=raw[0].sources[0]
  s.sourcePlatform='KamaCoder'
  s.url='https://notes.kamacoder.com/java/map.html#test'
  assert.match(prepareStudy(raw)[0].sources[0].title,/KamaCoder/)
  for(const url of ['https://notes.kamacoder.com/base/','https://notes.kamacoder.com/java/map.html?token=test','https://example.org/java/map.html']){
    s.url=url
    assert.throws(()=>prepareStudy(raw))
  }
})
test('chapter parsing preserves hierarchy and skips hidden content',()=>{
  const parser=fileURLToPath(new URL('./collect-kamacoder-interviews/scripts/parse.py',import.meta.url))
  const input='<article><h2>Database</h2><h3>Indexes</h3><a href="query.html">Question?</a><p hidden>secret?</p><p>需要登录后查看</p></article>'
  const page=JSON.parse(execFileSync('python3',[parser,'https://notes.kamacoder.com/base/'],{input}))
  assert.deepEqual(page.links,[{title:'Question?',path:'/base/query.html',section:['Database','Indexes']}])
  assert.equal(page.questions.length,0)
  assert.equal(page.requiresReview,true)
})
test('reject cross-origin requests and refuse redirect forwarding',async t=>{
  let count=0
  t.mock.method(globalThis,'fetch',async(url,opts)=>{
    count++
    assert.equal(opts.redirect,'manual')
    return new Response(null,{status:302,headers:{Location:'https://example.org'}})
  })
  const origin='https://notes.kamacoder.com'
  await assert.rejects(readSource(new URL('https://example.org'),origin),/Unexpected/)
  await assert.rejects(readSource(new URL(origin),origin),/302/)
  assert.equal(count,1)
})
