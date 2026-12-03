"""Print repository PRD/SRS and defence editions. Requires Markdown, Playwright, Chrome and pypdf."""
from pathlib import Path
import markdown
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
with sync_playwright() as runtime:
 browser=runtime.chromium.launch(channel='chrome')
 page=browser.new_page()
 page.goto((release/'defence-slides.html').as_uri())
 page.pdf(path=str(release/'defence-slides.pdf'),prefer_css_page_size=True,print_background=True)
 html=''.join('<section><div class="edition">VERICRED &nbsp; / &nbsp; ADVANCED BACKEND &nbsp; / &nbsp; 03 DEC 2026</div>'+markdown.markdown((root/'docs'/name).read_text(),extensions=['tables','fenced_code'])+'</section>' for name in sections)
 page.set_content('<meta charset="utf-8"><title>VeriCred · reconciled PRD and SRS</title><style>'+style+'</style>'+html)
 # Repository-relative sources are meaningful in the Markdown edition, not as PDF URI annotations.
 page.locator('a').evaluate_all("links => links.forEach(a=>{if(!a.getAttribute('href').startsWith('https://')) a.removeAttribute('href')})")
 page.pdf(path=str(release/'reconciled-prd-srs.pdf'),prefer_css_page_size=True,print_background=True,
          display_header_footer=True,header_template='<span></span>',
          footer_template='<div style="width:100%;text-align:center;font:8px Arial;color:#315952">VeriCred · 3 December 2026 &nbsp; | &nbsp; <span class="pageNumber"></span> / <span class="totalPages"></span></div>')
 browser.close()
for name in ('defence-slides','reconciled-prd-srs'):
 doc=PdfReader(release/(name+'.pdf'))
 print(name,len(doc.pages),[len(page.extract_text()) for page in doc.pages])
