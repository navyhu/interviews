"""Read visible article headings and catalog links, without executing site scripts."""
import json
import re
import sys
from html.parser import HTMLParser
from urllib.parse import urljoin, urlsplit

class Notes(HTMLParser):
    def __init__(self, url):
        super().__init__()
        self.url = url
        self.stack = []
        self.breadcrumb = {}
        self.links = {}
        self.headings = []
        self.questions = []
        self.images = []
        self.restricted = False

    def handle_starttag(self, tag, attrs):
        a = dict(attrs)
        parent = self.stack[-1] if self.stack else {}
        hidden = (parent.get('hidden') or tag in ('script','style','template','noscript','aside')
                  or 'hidden' in a or a.get('aria-hidden')=='true'
                  or 'display:none' in a.get('style','').replace(' ','').lower())
        active = parent.get('active') or 'theme-default-content' in a.get('class','').split() or tag=='article'
        if tag=='img' and active and not hidden:
            src = a.get('data-src') or a.get('src')
            if src and urlsplit(urljoin(self.url,src)).scheme=='https':
                self.images.append(dict(url=urljoin(self.url,src),alt=a.get('alt'),section=list(self.breadcrumb.values())))
        if tag in 'area base br col embed hr img input link meta param source track wbr'.split():
            return
        self.stack.append(dict(tag=tag,attrs=a,active=active,hidden=hidden,text=[]))

    def handle_data(self, data):
        for node in reversed(self.stack):
            if node['hidden']:
                return
            if node['tag'] in ('a','h1','h2','h3','h4','h5','h6','p','li','summary'):
                node['text'].append(data)

    def handle_endtag(self, tag):
        index = next((i for i in reversed(range(len(self.stack))) if self.stack[i]['tag']==tag),None)
        if index is None:
            return
        node = self.stack[index]
        del self.stack[index:]
        text = ' '.join(''.join(node['text']).split()).lstrip('# ').strip()
        if node['hidden'] or not text:
            return
        a = node['attrs']
        if tag=='a' and a.get('href') and not a['href'].startswith('#'):
            dest = urlsplit(urljoin(self.url,a['href']))
            if (dest.scheme=='https' and dest.netloc=='notes.kamacoder.com' and not dest.query
                and re.match(r'^/(base|cpp|python|java|go|llm|interview)/',dest.path)
                and (node['active'] or dest.path.endswith('/'))):
                self.links[dest.path] = dict(title=text[:160],path=dest.path,
                    section=list(self.breadcrumb.values()) if node['active'] else [])
        if not node['active']:
            return
        if re.search('登录后(查看|阅读|可见)|解锁全文|购买后|会员专享|订阅后',text):
            self.restricted=True
        if re.fullmatch('h[1-6]',tag):
            depth=int(tag[1])
            self.breadcrumb={k:v for k,v in self.breadcrumb.items() if k<depth}
            self.breadcrumb[depth]=text[:160]
            self.headings.append(dict(title=text[:160],anchor=a.get('id'),section=list(self.breadcrumb.values())))
        elif tag in ('p','li','summary') and len(text)<=180 and re.search('[?？]$',text):
            self.questions.append(dict(candidate=text,section=list(self.breadcrumb.values())))

if __name__=='__main__':
    parser=Notes(sys.argv[1])
    parser.feed(sys.stdin.read())
    parser.close()
    print(json.dumps(dict(url=parser.url,requiresReview=parser.restricted or not parser.headings,
          links=list(parser.links.values()),headings=parser.headings,questions=parser.questions,images=parser.images),ensure_ascii=False))
