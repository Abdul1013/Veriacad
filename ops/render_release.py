"""Print repository PRD/SRS and defence editions. Requires Markdown, Playwright, Chrome and pypdf."""
from pathlib import Path
import html
import re
from playwright.sync_api import sync_playwright
from pypdf import PdfReader

root=Path(__file__).resolve().parents[1]
release=root/'docs/release'
sections=['product-requirements.md','software-requirements.md','requirements-matrix.md','delivery-plan.md']
style='''
@page { size:A4; margin:16mm 14mm 18mm; }
body {font:10.4pt/1.45 Arial,sans-serif;color:#163b41;}
h1 {font: bold 23pt/1.15 Georgia,serif;color:#104a48;margin:0 0 10pt;}
h2 {font: bold 15pt Georgia,serif;color:#104a48;margin:16pt 0 6pt;break-after:avoid;}
table {border-collapse:collapse;width:100%;font-size:9pt;margin:8pt 0;overflow-wrap:anywhere}
th,td {border-bottom:1px solid #bdceca; padding:5pt; vertical-align:top;text-align:left;}
th {background:#e6f1ee;color:#174b46} tr {break-inside:avoid;} thead{display:table-header-group}
section+section{break-before:page;} a{color:#174b46;} code{font-size:.9em;overflow-wrap:anywhere}
.edition{font:9pt Arial;letter-spacing:.08em;color:#437a72;margin-bottom:11pt}
'''

def inline(text):
    safe=html.escape(text)
    safe=re.sub(r'`([^`]+)`',r'<code>\1</code>',safe)
    safe=re.sub(r'\*\*([^*]+)\*\*',r'<strong>\1</strong>',safe)
    safe=re.sub(r'\[([^\]]+)\]\(([^)]+)\)',r'<a href="\2">\1</a>',safe)
    return safe

def render_markdown(source):
    lines=source.splitlines(); blocks=[]; paragraph=[]; list_items=[]; table=[]; code=[]; in_code=False
    def flush():
        nonlocal paragraph,list_items,table
        if paragraph: blocks.append('<p>'+inline(' '.join(paragraph))+'</p>'); paragraph=[]
        if list_items: blocks.append('<ul>'+''.join('<li>'+inline(item)+'</li>' for item in list_items)+'</ul>'); list_items=[]
        if table:
            rows=[]
            for row in table:
                cells=[cell.strip() for cell in row.strip().strip('|').split('|')]
                if all(re.fullmatch(r':?-{3,}:?',cell) for cell in cells): continue
                rows.append(cells)
            if rows:
                head='<tr>'+''.join('<th>'+inline(cell)+'</th>' for cell in rows[0])+'</tr>'
                body=''.join('<tr>'+''.join('<td>'+inline(cell)+'</td>' for cell in row)+'</tr>' for row in rows[1:])
                blocks.append('<table><thead>'+head+'</thead><tbody>'+body+'</tbody></table>')
            table=[]
    for line in lines:
        if line.startswith('```'):
            if in_code: blocks.append('<pre><code>'+html.escape('\n'.join(code))+'</code></pre>'); code=[]; in_code=False
            else: flush(); in_code=True
            continue
        if in_code: code.append(line); continue
        if line.startswith('|'):
            if paragraph or list_items: flush()
            table.append(line); continue
        if table: flush()
        heading=re.match(r'^(#{1,3})\s+(.+)$',line)
        item=re.match(r'^\s*[-*]\s+(.+)$',line)
        numbered=re.match(r'^\s*\d+\.\s+(.+)$',line)
        if not line.strip() or heading or item or numbered: flush()
        if heading:
            level=len(heading.group(1)); blocks.append(f'<h{level}>{inline(heading.group(2))}</h{level}>')
        elif item or numbered: list_items.append((item or numbered).group(1))
        elif line.strip(): paragraph.append(line.strip())
    flush()
    return ''.join(blocks)

with sync_playwright() as runtime:
 browser=runtime.chromium.launch(channel='chrome')
 page=browser.new_page()
 page.goto((release/'defence-slides.html').as_uri())
 page.pdf(path=str(release/'defence-slides.pdf'),prefer_css_page_size=True,print_background=True)
 html=''.join('<section><div class="edition">VERICRED &nbsp; / &nbsp; ADVANCED BACKEND &nbsp; / &nbsp; 04 DEC 2026</div>'+render_markdown((root/'docs'/name).read_text())+'</section>' for name in sections)
 page.set_content('<meta charset="utf-8"><title>VeriCred · reconciled PRD and SRS</title><style>'+style+'</style>'+html)
 # Repository-relative sources are meaningful in the Markdown edition, not as PDF URI annotations.
 page.locator('a').evaluate_all("links => links.forEach(a=>{if(!a.getAttribute('href').startsWith('https://')) a.removeAttribute('href')})")
 page.pdf(path=str(release/'reconciled-prd-srs.pdf'),prefer_css_page_size=True,print_background=True,
          display_header_footer=True,header_template='<span></span>',
          footer_template='<div style="width:100%;text-align:center;font:8px Arial;color:#315952">VeriCred · 4 December 2026 &nbsp; | &nbsp; <span class="pageNumber"></span> / <span class="totalPages"></span></div>')
 browser.close()
for name in ('defence-slides','reconciled-prd-srs'):
 doc=PdfReader(release/(name+'.pdf'))
 print(name,len(doc.pages),[len(page.extract_text()) for page in doc.pages])
