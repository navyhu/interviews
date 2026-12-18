import {readSource,secret} from '../../source-http.mjs'

const args=process.argv.slice(2)
const useToken=args.at(-1)==='--token'
if(useToken)args.pop()
const [mode,target,ref='HEAD',path]=args
const origin='https://api.github.com'
const headers={Accept:'application/vnd.github+json'}
if(useToken)headers.Authorization='Bearer '+secret('INTERVIEWS_GITHUB_TOKEN')
const get=async route=>JSON.parse(await readSource(new URL(route,origin),origin,headers))
const print=data=>console.log(JSON.stringify(data,null,2))
if(mode==='search'&&target&&args.length===2){
  const params=new URLSearchParams({q:target+' is:public fork:false archived:false',per_page:'15'})
  const {items,incomplete_results}=await get('/search/repositories?'+params)
  print({incomplete_results,repositories:items.filter(r=>!r.private&&!r.fork&&!r.archived)
    .map(r=>({repository:r.full_name,license:r.license?.spdx_id,updated:r.pushed_at,description:r.description}))})
}else{
  if(!['tree','file'].includes(mode)||!/^[\w-]+\/[\w.-]+$/.test(target)||target.endsWith('/..')||
    target.endsWith('/.')||!(ref==='HEAD'||/^[a-f0-9]{40}$/i.test(ref))||
    (mode==='file'?(args.length!==4||ref==='HEAD'):args.length>3))
    throw Error('Usage: search "terms" | tree owner/repo [commit] | file owner/repo commit path.md')
  const repo='/repos/'+target
  const meta=await get(repo)
  if(meta.private||meta.visibility!=='public'||meta.full_name.toLowerCase()!==target.toLowerCase())
    throw Error('Use the canonical public repository name')
  if(mode==='tree'){
    const commit=await get(repo+'/commits/'+ref)
    const tree=await get(repo+'/git/trees/'+commit.commit.tree.sha+'?recursive=1')
    print({repository:target,commit:commit.sha,license:meta.license?.spdx_id,truncated:tree.truncated,
      files:tree.tree.filter(f=>f.type==='blob'&&f.mode!=='120000'&&/\.(md|mdx|txt|rst)$/i.test(f.path)).map(f=>f.path)})
  }else{
    const parts=path.split('/')
    if(!/\.(md|mdx|txt|rst)$/i.test(path)||parts.some(s=>!s||s==='.'||s==='..'))throw Error('Invalid document path')
    const encoded=parts.map(encodeURIComponent).join('/')
    const file=await get(repo+'/contents/'+encoded+'?ref='+ref)
    if(file.type!=='file'||file.encoding!=='base64'||file.path!==path||!file.content)
      throw Error('Document unavailable through Contents API')
    const lines=Buffer.from(file.content,'base64').toString('utf8').split(/\r?\n/)
    const url='https://github.com/'+target+'/blob/'+ref+'/'+encoded
    const candidates=[],section=[],images=[]
    let fence=''
    for(const [i,line] of lines.entries()){
      const delimiter=line.trimStart().match(/^([`~])\1{2,}/)
      if(delimiter){
        if(!fence)fence=delimiter[1]
        else if(fence===delimiter[1])fence=''
        continue
      }
      if(fence)continue
      for(const match of line.matchAll(/!\[[^\]]*\]\(([^)]+)\)|<img\b[^>]*?\bsrc=["']([^"']+)["']/gi))
        images.push({line:i+1,src:match[1]||match[2],section:section.filter(Boolean)})
      const heading=line.match(/^(#{1,6})\s+(.+)/)
      const title=(heading?.[2]||line).trim()
      if(heading){
        section.length=heading[1].length-1
        section.push(title.slice(0,160))
      }
      if(title.length<=200&&(heading||/[?？]$/.test(title)||/^\s*(?:[-*+]\s+|\d+[.)、]\s*)(?:为什么|如何|什么|what|why|how)/i.test(line)))
        candidates.push({line:i+1,title,section:section.filter(Boolean),url:url+'#L'+(i+1)})
    }
    print({url,license:meta.license?.spdx_id,candidates,images})
  }
}
