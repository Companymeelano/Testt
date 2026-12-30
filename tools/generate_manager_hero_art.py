#!/usr/bin/env python3
"""Generate transparent emerald-and-gold hero illustrations for Manager v36.

Requires ImageMagick's `convert`.  The three existing AI illustrations (home,
analytics, buy) are intentionally preserved; this source generates the remaining
route, tab, visitor-workspace, report-category, and individual-report artwork.
"""
from __future__ import annotations

import argparse
import hashlib
import re
import shutil
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "manager/app/src/main/res/drawable-nodpi"
REPORT_CATALOG = ROOT / "manager/app/src/main/java/ir/meelano/manager/core/ReportCatalog.java"
PRESERVE = {"art_home.webp", "art_analytics.webp", "art_buy.webp"}

# Every registered Manager route, plus the existing local purchase-preinvoice page.
SCREEN_ART = {
    "home": "house",
    "assistant": "assistant",
    "sales": "sales",
    "buy": "basket",
    "dar_in": "cash_in",
    "dar_out": "cash_out",
    "cheques": "cheque",
    "cash": "cash",
    "products": "products",
    "product_file": "product_file",
    "customers": "customers",
    "visitors": "visitors",
    "visitor_work": "visitor_work",
    "visitor_orders": "visitor_orders",
    "users": "users",
    "profit": "profit",
    "production": "production",
    "dues": "dues",
    "reports": "report",
    "analytics": "analytics",
    "settings": "settings",
    "more": "more",
    "search": "search",
    "voice": "voice",
    "anbar": "warehouse",
    "tahvil": "delivery",
    "resid": "return",
    "takmil": "complete",
    "shomarsh": "scan",
    "score": "medal",
    "closeout": "safe",
    "manager_alerts": "bell",
    "sync_queue": "sync",
    "pick_wave": "pick_wave",
    "preinvoice": "invoice",
}

# Additional interactive sub-pages rendered inside a registered screen.
SUBPAGE_ART = {
    "sales_overdue": "cheque",
    "sales_visitors": "visitors",
    "sales_customers": "customers",
    "sales_routes": "visitor_work",
    "sales_groups": "products",
    "sales_products": "products",
    "sales_forecast": "profit",
    "buy_parties": "customers",
    "buy_products": "products",
    "dar_in_banks": "cash_in",
    "dar_out_banks": "cash_out",
    "products_low_stock": "warehouse",
    "products_group_value": "report",
    "products_top_sellers": "profit",
    "products_stale": "warehouse",
    "visitor_work_home": "house",
    "visitor_work_customers": "customers",
    "visitor_work_products": "products",
    "visitor_work_route": "visitor_work",
    "visitor_work_order": "invoice",
    "visitor_work_my_orders": "visitor_orders",
    "visitor_work_receipt": "cash_in",
    "visitor_work_reports": "report",
}

# Shared vector motifs.  They intentionally use a restrained, transparent
# emerald / porcelain / brushed-gold palette so the artwork sits inside all three
# Manager skins without a colored square behind it.
MOTIFS = {
    "house": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M137 192 256 103l119 89v179H137Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="m113 196 143-108 143 108-18 23-125-93-125 93Z" fill="url(#gold)" stroke="#F5D990" stroke-width="6"/>
      <path d="M203 258h106v113H203Z" rx="8" fill="url(#porcelain)" stroke="#B57C2A" stroke-width="7"/>
      <path d="M218 273h76M218 289h76" stroke="#D2AA5F" stroke-width="5"/>
      <path d="M153 232h31v38h-31zM328 232h31v38h-31z" fill="#E7F4EA" stroke="#D7AF63" stroke-width="5"/>
      <circle cx="286" cy="323" r="5" fill="#B57C2A" stroke="none"/>
    </g>''',
    "assistant": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="m256 88 35 91 96 7-73 62 24 94-82-52-82 52 24-94-73-62 96-7Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="m256 113 20 66 69 5-53 44 17 68-53-37-53 37 17-68-53-44 69-5Z" fill="url(#jadeLight)" opacity=".88"/>
      <path d="M308 278h75a17 17 0 0 1 17 17v39a17 17 0 0 1-17 17h-29l-22 20v-20h-24a17 17 0 0 1-17-17v-39a17 17 0 0 1 17-17Z" fill="url(#porcelain)" stroke="#C08B37" stroke-width="6"/>
      <circle cx="330" cy="315" r="5" fill="#087454" stroke="none"/><circle cx="354" cy="315" r="5" fill="#087454" stroke="none"/><circle cx="378" cy="315" r="5" fill="#087454" stroke="none"/>
      <path d="M127 225c27-31 58-48 92-53M392 156l19-23m-30 3 11-31" fill="none" stroke="#E8C46D" stroke-width="6"/>
    </g>''',
    "sales": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M160 133h185l18 28v213H160Z" fill="url(#porcelain)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M345 133v36h31" fill="#EAD6A8" stroke="#C18A38" stroke-width="6"/>
      <path d="M190 194h110M190 218h75" stroke="#B78A43" stroke-width="7"/>
      <rect x="190" y="252" width="28" height="72" rx="6" fill="url(#jade)"/><rect x="232" y="229" width="28" height="95" rx="6" fill="url(#jadeLight)"/><rect x="274" y="204" width="28" height="120" rx="6" fill="url(#jade)"/>
      <path d="m196 347 48-37 37 15 49-69" fill="none" stroke="#C18A38" stroke-width="9"/><path d="m318 250 14 2-1 15" fill="none" stroke="#C18A38" stroke-width="8"/>
      <circle cx="323" cy="354" r="39" fill="url(#gold)" stroke="#FFF0C3" stroke-width="6"/><path d="M323 329v50m14-38c-9-13-30-9-30 3 0 18 31 8 31 23 0 12-20 17-31 5" fill="none" stroke="#80581F" stroke-width="6"/>
    </g>''',
    "cash_in": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M129 241q127-37 254 0v116q-127 43-254 0Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M143 242q113-31 226 0v29q-113 37-226 0Z" fill="url(#gold)" stroke="#FFF0C4" stroke-width="5"/>
      <ellipse cx="256" cy="237" rx="102" ry="30" fill="url(#porcelain)" stroke="#B8802E" stroke-width="7"/>
      <ellipse cx="220" cy="201" rx="34" ry="14" fill="url(#gold)" stroke="#FFF0C4" stroke-width="5"/><path d="M186 200v22c0 19 68 19 68 0v-22" fill="url(#goldDeep)" stroke="#C5903D" stroke-width="5"/>
      <ellipse cx="289" cy="178" rx="37" ry="15" fill="url(#gold)" stroke="#FFF0C4" stroke-width="5"/><path d="M252 178v24c0 20 74 20 74 0v-24" fill="url(#goldDeep)" stroke="#C5903D" stroke-width="5"/>
      <path d="M340 146v-36m-19 19 19-20 19 20" fill="none" stroke="#E3B95D" stroke-width="9"/>
    </g>''',
    "cash_out": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M119 200q137-45 274 0v156q-137 42-274 0Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M135 224q119-36 241 0v39q-122 34-241 0Z" fill="url(#gold)" stroke="#FFF0C4" stroke-width="5"/>
      <path d="M145 267h221v87q-110 32-221 0Z" fill="url(#jadeLight)" stroke="#DBB65F" stroke-width="6"/>
      <circle cx="310" cy="308" r="45" fill="url(#gold)" stroke="#FFF1C8" stroke-width="6"/><path d="M310 278v59m17-45c-11-14-34-10-34 4 0 20 35 9 35 27 0 14-22 19-35 6" fill="none" stroke="#80581F" stroke-width="6"/>
      <path d="M183 140v39m-20-19 20 20 20-20" fill="none" stroke="#E3B95D" stroke-width="9"/>
      <path d="M140 215q116 38 232 0" fill="none" stroke="#FFF0C4" stroke-width="5" opacity=".8"/>
    </g>''',
    "cheque": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M145 111h202l25 27v222H145Z" fill="url(#porcelain)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M347 111v33h27" fill="#E9D5A7" stroke="#BA8432" stroke-width="6"/>
      <path d="M176 168h140M176 193h93" stroke="#B3863E" stroke-width="7"/>
      <path d="M178 230h160M178 254h117" stroke="#D2BC91" stroke-width="6"/>
      <path d="M183 306c20-33 35 25 56-2 16-21 21-18 34 1 13 18 31-17 48-6" fill="none" stroke="#087454" stroke-width="7"/>
      <circle cx="329" cy="330" r="38" fill="url(#jade)" stroke="#D9AF5D" stroke-width="6"/><path d="m312 330 12 13 24-29" fill="none" stroke="#FFF1C7" stroke-width="7"/>
      <path d="m330 186 45-46 19 19-45 45-26 8Z" fill="url(#gold)" stroke="#9B6A28" stroke-width="5"/>
    </g>''',
    "cash": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M142 207h229v156H142Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M128 207h257v39H128Z" fill="url(#gold)" stroke="#FFF1C6" stroke-width="6"/>
      <path d="M174 138h166v69H174Z" rx="12" fill="url(#porcelain)" stroke="#B58031" stroke-width="7"/>
      <rect x="193" y="154" width="128" height="37" rx="6" fill="url(#jadeLight)" stroke="#D7B76C" stroke-width="4"/>
      <rect x="168" y="265" width="83" height="74" rx="8" fill="#F7EED7" stroke="#D2A753" stroke-width="6"/>
      <circle cx="286" cy="279" r="10" fill="url(#gold)"/><circle cx="320" cy="279" r="10" fill="url(#gold)"/><circle cx="286" cy="312" r="10" fill="url(#gold)"/><circle cx="320" cy="312" r="10" fill="url(#gold)"/>
      <circle cx="359" cy="160" r="39" fill="url(#gold)" stroke="#FFF0C2" stroke-width="6"/><path d="M359 139v41m13-32c-8-11-26-7-26 3 0 14 27 7 27 20 0 10-18 14-27 4" fill="none" stroke="#815A22" stroke-width="5"/>
    </g>''',
    "products": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M127 236 256 165l129 71v121l-129 53-129-53Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="m127 236 129 62 129-62M256 298v111" fill="none" stroke="#EACB7C" stroke-width="7"/>
      <path d="M182 199v-48h40v-25h68v25h40v61l-74 40Z" fill="url(#porcelain)" stroke="#B98436" stroke-width="7"/>
      <path d="M222 151h68v55l-34 19-34-19Z" fill="url(#jadeLight)" stroke="#D9B35D" stroke-width="5"/>
      <path d="M163 338h62v32h-62zm128-23h58v49h-58z" fill="url(#gold)" stroke="#FFF0C4" stroke-width="5"/>
    </g>''',
    "product_file": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M131 164h102l28 33h120v188H131Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M157 147h111l25 31H157Z" fill="url(#gold)" stroke="#FFF0C2" stroke-width="6"/>
      <path d="M181 223h151v125H181Z" fill="url(#porcelain)" stroke="#B58032" stroke-width="6"/>
      <path d="M202 251h109M202 275h75M202 299h91" stroke="#BD9956" stroke-width="6"/>
      <path d="M306 305h26v27h-26z" fill="url(#jadeLight)" stroke="#A87731" stroke-width="4"/>
      <path d="M144 367h222" stroke="#FFF0C2" stroke-width="5" opacity=".8"/>
    </g>''',
    "customers": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <circle cx="211" cy="163" r="47" fill="url(#gold)" stroke="#FFF1C9" stroke-width="7"/>
      <path d="M128 347c3-73 36-113 84-113s81 40 84 113v21H128Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <circle cx="320" cy="194" r="37" fill="url(#porcelain)" stroke="#B57D2D" stroke-width="6"/>
      <path d="M281 350c4-56 20-85 53-85s50 29 54 85v14H281Z" fill="url(#jadeLight)" stroke="#D2A957" stroke-width="6"/>
      <path d="M160 346q51-33 103 0M298 345q34-22 69 0" fill="none" stroke="#EBD08A" stroke-width="6"/>
      <path d="M195 164h32M304 194h32" stroke="#A7742B" stroke-width="5"/>
    </g>''',
    "visitors": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M256 96c-62 0-108 47-108 107 0 76 108 174 108 174s108-98 108-174c0-60-46-107-108-107Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <circle cx="256" cy="202" r="61" fill="url(#porcelain)" stroke="#E4BE6A" stroke-width="7"/>
      <circle cx="256" cy="183" r="23" fill="url(#gold)" stroke="#A8752A" stroke-width="4"/>
      <path d="M211 251c6-33 21-49 45-49s39 16 45 49" fill="url(#jadeLight)" stroke="#B27D30" stroke-width="5"/>
      <path d="M98 308c32 18 56 20 85 8M329 315c31 10 57 8 86-7" fill="none" stroke="#DDB75F" stroke-width="6" stroke-dasharray="5 12"/>
    </g>''',
    "visitor_work": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M132 161h248v204H132Z" rx="23" fill="url(#porcelain)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M168 205c39 42 79 20 107 65s58 28 86 65" fill="none" stroke="#0E7659" stroke-width="11" stroke-dasharray="7 13"/>
      <path d="M174 150c-39 0-65 28-65 64 0 46 65 92 65 92s65-46 65-92c0-36-26-64-65-64Z" fill="url(#jade)" stroke="#E1B95F" stroke-width="7"/>
      <circle cx="174" cy="213" r="23" fill="url(#gold)" stroke="#FFF0C4" stroke-width="5"/>
      <path d="M303 147h69v73h-69z" fill="url(#jadeLight)" stroke="#B97E2B" stroke-width="6"/><path d="m303 147 35-24 34 24" fill="url(#gold)" stroke="#B97E2B" stroke-width="5"/>
      <circle cx="347" cy="286" r="25" fill="url(#gold)" stroke="#FFF0C4" stroke-width="5"/><path d="m337 286 8 9 15-18" fill="none" stroke="#80571E" stroke-width="5"/>
    </g>''',
    "visitor_orders": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M163 113h177l32 33v231H163Z" fill="url(#porcelain)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M340 113v38h32" fill="#E9D9B6" stroke="#B98435" stroke-width="6"/>
      <path d="M194 178h122M194 204h83" stroke="#BC9652" stroke-width="7"/>
      <path d="M192 249h153M192 275h106M192 301h121" stroke="#D7C49A" stroke-width="6"/>
      <circle cx="330" cy="334" r="39" fill="url(#jade)" stroke="#DDB65B" stroke-width="6"/><path d="m312 335 13 13 25-30" fill="none" stroke="#FFF1C5" stroke-width="7"/>
      <path d="M124 177h21v189h-21z" fill="url(#gold)" stroke="#B47B2D" stroke-width="5"/>
    </g>''',
    "users": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <circle cx="256" cy="154" r="47" fill="url(#gold)" stroke="#FFF0C4" stroke-width="7"/>
      <circle cx="153" cy="211" r="34" fill="url(#porcelain)" stroke="#C08A39" stroke-width="6"/>
      <circle cx="359" cy="211" r="34" fill="url(#porcelain)" stroke="#C08A39" stroke-width="6"/>
      <path d="M183 369c2-92 28-146 73-146s71 54 73 146v21H183Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M99 357c3-59 19-91 55-91 22 0 39 13 49 41M413 357c-3-59-19-91-55-91-22 0-39 13-49 41" fill="none" stroke="#D9AF5B" stroke-width="10"/>
      <path d="M222 154h68M137 211h32M343 211h32" stroke="#9A6B27" stroke-width="5"/>
    </g>''',
    "profit": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M135 350h47v-78h-47zM204 350h47V219h-47zM273 350h47V168h-47zM342 350h47V119h-47z" fill="url(#jade)" stroke="#D5AA52" stroke-width="6"/>
      <path d="m136 244 78-45 65 21 101-106" fill="none" stroke="url(#gold)" stroke-width="12"/>
      <path d="m352 112 29-4-4 30" fill="none" stroke="#F2D688" stroke-width="10"/>
      <circle cx="144" cy="167" r="35" fill="url(#gold)" stroke="#FFF1C6" stroke-width="6"/><path d="M144 147v41m12-32c-7-10-24-7-24 3 0 14 25 7 25 20 0 10-17 13-25 4" fill="none" stroke="#79531D" stroke-width="5"/>
    </g>''',
    "production": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M128 230h252v147H128Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="m128 230 65-54v54l67-54v54l59-54v54h61" fill="url(#gold)" stroke="#FFF0C5" stroke-width="6"/>
      <path d="M162 277h43v55h-43zM229 277h43v55h-43zM296 277h43v55h-43z" fill="url(#porcelain)" stroke="#D1A34D" stroke-width="5"/>
      <circle cx="332" cy="148" r="45" fill="url(#gold)" stroke="#FFF1C5" stroke-width="6"/><circle cx="332" cy="148" r="17" fill="url(#jade)" stroke="#A9792E" stroke-width="5"/>
      <path d="M332 94v-17m0 142v-17m54-54h17m-142 0h17m92-38 12-12m-100 100 12-12m76 0 12 12m-100-100 12 12" stroke="#E2B85F" stroke-width="8"/>
    </g>''',
    "dues": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M137 138h238v238H137Z" rx="20" fill="url(#porcelain)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M137 198h238v-45q0-15-15-15H152q-15 0-15 15Z" fill="url(#jade)" stroke="#DDB85D" stroke-width="6"/>
      <path d="M190 119v40m132-40v40" stroke="#E4BD66" stroke-width="13"/>
      <circle cx="256" cy="278" r="63" fill="url(#gold)" stroke="#FFF0C4" stroke-width="7"/><path d="M256 239v43l31 21" fill="none" stroke="#80561F" stroke-width="8"/>
      <path d="M177 355h50m58 0h48" stroke="#C9A761" stroke-width="6"/>
    </g>''',
    "report": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M145 96h198l27 29v251H145Z" fill="url(#porcelain)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M343 96v34h29" fill="#EAD9B6" stroke="#B78236" stroke-width="6"/>
      <path d="M177 162h146M177 187h95" stroke="#B88B45" stroke-width="7"/>
      <path d="M185 327v-71h31v71M232 327v-111h31v111M279 327v-94h31v94" fill="url(#jade)" stroke="#C99E4B" stroke-width="5"/>
      <path d="m185 240 60-37 42 12 39-57" fill="none" stroke="#D5A94F" stroke-width="8"/>
      <circle cx="348" cy="349" r="33" fill="url(#jade)" stroke="#E0B85E" stroke-width="6"/><path d="m335 349 9 10 18-22" fill="none" stroke="#FFF1C7" stroke-width="6"/>
    </g>''',
    "settings": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M240 105h32l9 36q15 4 27 15l35-14 23 28-24 29q6 16 2 32l26 26-17 31-37-8q-11 14-27 21l-6 38h-34l-8-37q-17-6-28-20l-37 9-18-31 27-27q-5-17 1-33l-25-28 22-28 36 13q11-12 27-17Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <circle cx="256" cy="244" r="62" fill="url(#gold)" stroke="#FFF2C9" stroke-width="7"/><circle cx="256" cy="244" r="29" fill="url(#porcelain)" stroke="#A8762B" stroke-width="6"/>
      <path d="m256 219 9 17 19 3-14 13 4 19-18-9-17 9 4-19-14-13 19-3Z" fill="url(#jadeLight)" stroke="#B27D30" stroke-width="4"/>
    </g>''',
    "more": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M137 137h103v103H137zM272 137h103v103H272zM137 272h103v103H137zM272 272h103v103H272z" rx="18" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M157 157h63v63h-63zM292 157h63v63h-63zM157 292h63v63h-63zM292 292h63v63h-63z" fill="url(#jadeLight)" opacity=".8"/>
      <path d="m189 170 21 21-21 21-21-21Zm135 1 18 18-18 18-18-18Zm-135 135 21 21-21 21-21-21Zm135 0c15 0 26 11 26 26s-11 26-26 26-26-11-26-26 11-26 26-26Z" fill="url(#gold)" stroke="#FFF1C5" stroke-width="5"/>
    </g>''',
    "search": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <circle cx="225" cy="209" r="105" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="10"/>
      <circle cx="225" cy="209" r="70" fill="url(#porcelain)" stroke="#E4BE68" stroke-width="7"/>
      <path d="m299 286 91 91" stroke="url(#gold)" stroke-width="30"/><path d="m305 290 84 84" stroke="#FFF0C5" stroke-width="8"/>
      <path d="M180 250v-49h25v49M216 250v-79h25v79M252 250v-61h25v61" fill="url(#jadeLight)" stroke="#B48231" stroke-width="4"/>
      <path d="m178 187 41-28 23 11 34-39" fill="none" stroke="#B9802D" stroke-width="6"/>
    </g>''',
    "voice": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <rect x="207" y="101" width="98" height="204" rx="49" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M173 230v18c0 57 37 96 83 96s83-39 83-96v-18" fill="none" stroke="url(#gold)" stroke-width="15"/>
      <path d="M256 344v41m-51 0h102" fill="none" stroke="#D9AE58" stroke-width="10"/>
      <path d="M231 143v66m50-66v66" stroke="#8BD3B3" stroke-width="6" opacity=".8"/>
      <path d="M141 182c-22 31-22 63 0 94m230-94c22 31 22 63 0 94" fill="none" stroke="#D8B15E" stroke-width="6"/>
      <path d="M111 157c-39 46-39 98 0 144m290-144c39 46 39 98 0 144" fill="none" stroke="#D8B15E" stroke-width="4" opacity=".75"/>
    </g>''',
    "warehouse": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M117 202 256 106l139 96v177H117Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="m99 207 157-111 157 111-19 24-138-96-138 96Z" fill="url(#gold)" stroke="#FFF0C5" stroke-width="6"/>
      <path d="M157 252h74v86h-74zM281 252h74v86h-74z" fill="url(#porcelain)" stroke="#D4AA57" stroke-width="6"/>
      <path d="M194 252v86m124-86v86" stroke="#B88736" stroke-width="5"/>
      <path d="M225 363v-81h62v81" fill="url(#jadeLight)" stroke="#D9AE57" stroke-width="6"/>
      <path d="M256 283v80" stroke="#B78432" stroke-width="5"/>
    </g>''',
    "delivery": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M108 207h194v142H108Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M302 248h59l44 53v48H302Z" fill="url(#jadeLight)" stroke="#D7AF5A" stroke-width="7"/>
      <path d="M321 264h34l28 34h-62Z" fill="url(#porcelain)" stroke="#B77F30" stroke-width="5"/>
      <circle cx="167" cy="353" r="32" fill="url(#gold)" stroke="#FFF1C7" stroke-width="7"/><circle cx="350" cy="353" r="32" fill="url(#gold)" stroke="#FFF1C7" stroke-width="7"/>
      <circle cx="167" cy="353" r="12" fill="url(#jade)"/><circle cx="350" cy="353" r="12" fill="url(#jade)"/>
      <path d="M145 207v-49h126v49" fill="url(#porcelain)" stroke="#C08A38" stroke-width="7"/>
      <path d="M164 178h86m-86 17h57" stroke="#B78943" stroke-width="5"/>
    </g>''',
    "return": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M163 228 256 177l93 51v105l-93 45-93-45Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="m163 228 93 47 93-47M256 275v103" fill="none" stroke="#E7C36E" stroke-width="7"/>
      <path d="M203 210v-48h107v48" fill="url(#porcelain)" stroke="#B98435" stroke-width="6"/>
      <path d="M224 185h66" stroke="#C7A15C" stroke-width="6"/>
      <path d="M347 142c-13-35-51-52-84-39-21 8-34 23-41 45" fill="none" stroke="url(#gold)" stroke-width="12"/>
      <path d="m216 133 7 18-19-2" fill="none" stroke="#F4D88F" stroke-width="8"/>
      <circle cx="158" cy="146" r="27" fill="url(#gold)" stroke="#FFF1C6" stroke-width="5"/><path d="M158 130v33m10-25c-6-8-20-6-20 2 0 11 20 6 20 16 0 8-14 11-20 3" fill="none" stroke="#78531E" stroke-width="4"/>
    </g>''',
    "complete": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M256 93 376 138v104c0 72-50 129-120 166-70-37-120-94-120-166V138Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="9"/>
      <path d="m256 123 89 34v84c0 52-35 97-89 130-54-33-89-78-89-130v-84Z" fill="url(#jadeLight)" stroke="#D7B15C" stroke-width="6"/>
      <path d="m198 244 41 42 81-91" fill="none" stroke="url(#gold)" stroke-width="19"/>
      <path d="m202 242 37 37 73-81" fill="none" stroke="#FFF3CC" stroke-width="7"/>
    </g>''',
    "scan": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M157 104h190l25 27v252H157Z" fill="url(#porcelain)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M347 104v33h26" fill="#E9D7B0" stroke="#B68132" stroke-width="6"/>
      <path d="M190 171h125m-125 27h83" stroke="#B98B43" stroke-width="6"/>
      <path d="M193 253h7v80h-7zm18-15h10v95h-10zm23 8h6v87h-6zm17-17h12v104h-12zm21 15h7v89h-7zm17-9h11v98h-11zm22 2h6v96h-6z" fill="url(#jade)" stroke="none"/>
      <path d="M174 232h163M174 348h163" stroke="#D7AD56" stroke-width="6"/>
      <path d="m125 220 37-19v105l-37-19Z" fill="url(#gold)" stroke="#A8762C" stroke-width="5"/>
      <path d="M125 253h231" stroke="#F4D98E" stroke-width="5" opacity=".85"/>
    </g>''',
    "medal": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="m192 259-29 119 79-32 47 57 32-123" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="m265 259 36 119 67-40-2 78-88-44" fill="url(#jadeLight)" stroke="#DAB15B" stroke-width="7"/>
      <circle cx="256" cy="204" r="112" fill="url(#gold)" stroke="#FFF2C8" stroke-width="9"/>
      <circle cx="256" cy="204" r="81" fill="url(#jade)" stroke="#9D6B27" stroke-width="7"/>
      <path d="m256 145 19 38 42 6-31 30 7 42-37-20-37 20 7-42-31-30 42-6Z" fill="url(#gold)" stroke="#FFF1C7" stroke-width="6"/>
    </g>''',
    "safe": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M143 132h226v245H143Z" rx="20" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="9"/>
      <path d="M164 155h184v197H164Z" rx="15" fill="url(#jadeLight)" stroke="#D8B35E" stroke-width="6"/>
      <circle cx="256" cy="253" r="69" fill="url(#porcelain)" stroke="url(#gold)" stroke-width="9"/>
      <circle cx="256" cy="253" r="16" fill="url(#jade)" stroke="#AD792C" stroke-width="5"/>
      <path d="M256 184v53m69 16h-53m-16 69v-53m-69-16h53" stroke="#B78432" stroke-width="8"/>
      <circle cx="190" cy="175" r="8" fill="url(#gold)"/><circle cx="322" cy="175" r="8" fill="url(#gold)"/><circle cx="190" cy="331" r="8" fill="url(#gold)"/><circle cx="322" cy="331" r="8" fill="url(#gold)"/>
    </g>''',
    "bell": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M160 319c26-28 30-61 31-116 2-54 26-93 65-93s63 39 65 93c2 55 6 88 31 116l-12 22H172Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M205 328c4 37 23 56 51 56s47-19 51-56" fill="url(#gold)" stroke="#FFF0C3" stroke-width="6"/>
      <path d="M148 341h216" stroke="#C18A38" stroke-width="12"/>
      <circle cx="256" cy="108" r="16" fill="url(#gold)" stroke="#FFF1C5" stroke-width="5"/>
      <path d="M125 173c-18 20-18 47 0 68m262-68c18 20 18 47 0 68" fill="none" stroke="#D8B35E" stroke-width="7"/>
      <circle cx="374" cy="129" r="31" fill="url(#gold)" stroke="#FFF2C8" stroke-width="6"/><path d="m361 129 9 9 17-19" fill="none" stroke="#79551F" stroke-width="5"/>
    </g>''',
    "sync": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M155 165h202v201H155Z" rx="18" fill="url(#porcelain)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M192 216h101m-101 44h101m-101 44h101" stroke="#B88A40" stroke-width="7"/>
      <circle cx="326" cy="216" r="10" fill="url(#jade)"/><circle cx="326" cy="260" r="10" fill="url(#jade)"/><circle cx="326" cy="304" r="10" fill="url(#jade)"/>
      <path d="M199 141c37-41 104-47 149-12l-22 26m-113 228c-37 41-104 47-149 12l22-26" fill="none" stroke="url(#gold)" stroke-width="13"/>
      <path d="m347 117 4 40-39-7M165 398l-4-40 39 7" fill="none" stroke="#F1D68E" stroke-width="8"/>
    </g>''',
    "pick_wave": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M137 238h238l-20 126q-99 41-198 0Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M147 245q109 40 218 0" fill="none" stroke="#E8C773" stroke-width="7"/>
      <path d="M176 255v85m44-76v85m44-85v85m44-85v85m44-89v85" stroke="#D7AE59" stroke-width="7"/>
      <path d="M210 216v-60h94v60" fill="url(#porcelain)" stroke="#B47C2B" stroke-width="7"/>
      <path d="M228 188h58" stroke="#C5984A" stroke-width="6"/>
      <path d="M339 178c0-43 32-72 68-72s68 29 68 72c0 48-68 103-68 103s-68-55-68-103Z" fill="url(#jadeLight)" stroke="#C69643" stroke-width="7" transform="translate(-45 0) scale(.86)"/>
      <circle cx="353" cy="153" r="21" fill="url(#gold)" stroke="#FFF0C4" stroke-width="5"/>
    </g>''',
    "invoice": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M136 105h190l39 39v224H136Z" fill="url(#porcelain)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M326 105v42h39" fill="#E8D7B1" stroke="#B77E2D" stroke-width="6"/>
      <path d="M171 175h142M171 201h95" stroke="#B8863D" stroke-width="7"/>
      <path d="M173 247h164m-164 28h116m-116 28h82" stroke="#D5C197" stroke-width="6"/>
      <path d="M217 341h99" stroke="#B77F2F" stroke-width="7"/>
      <circle cx="337" cy="337" r="36" fill="url(#gold)" stroke="#FFF0C3" stroke-width="6"/><path d="M337 317v41m13-32c-7-10-24-7-24 3 0 14 25 7 25 20 0 10-17 14-25 4" fill="none" stroke="#78531E" stroke-width="5"/>
    </g>''',
    "basket": r'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M143 221h226l-23 153q-90 42-180 0Z" fill="url(#jade)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M173 225c0-64 34-106 83-106s83 42 83 106" fill="none" stroke="url(#gold)" stroke-width="14"/>
      <path d="M176 249v95m50-93v108m50-108v108m50-105v91" stroke="#D6AE5D" stroke-width="8"/>
      <path d="M143 242q113 38 226 0" fill="none" stroke="#FFF0C3" stroke-width="6"/>
      <path d="M183 180h60v47h-60z" fill="url(#porcelain)" stroke="#C08B3B" stroke-width="5"/><path d="M254 170h66v57h-66z" fill="url(#porcelain)" stroke="#C08B3B" stroke-width="5"/>
    </g>''',
}

# Section-to-symbol choices for report shelves and report detail sheets.
REPORT_KIND = {
    "فروش": "sales",
    "ویژه مدیر": "bell",
    "مشتریان": "customers",
    "هوشمند": "assistant",
    "تحلیل ویزیتور و مسیر": "visitor_work",
    "خرید": "basket",
    "دریافتی‌ها و پرداخت": "cash_in",
    "چک‌ها": "cheque",
    "کالا و انبار": "warehouse",
    "پرسنل و نظارت": "users",
    "سود و زیان": "profit",
    "گزارش‌های اختصاصی": "report",
    "عملکرد صندوق": "cash",
    "سرفصل‌ها": "report",
    "هزینه‌ها": "cash_out",
    "برگشتی و ابطالی": "return",
    "بانک و صندوق": "cash",
}


def stable_seed(value: str) -> int:
    return int.from_bytes(hashlib.sha256(value.encode("utf-8")).digest()[:4], "big")


def read_report_catalog():
    text = REPORT_CATALOG.read_text(encoding="utf-8")
    rows = re.findall(r's\("([a-z0-9_]+)"\s*,\s*"[^"]*"\s*,\s*"([^"]+)"', text)
    if not rows:
        raise RuntimeError("Could not parse report ids from ReportCatalog.java")
    seen = set()
    reports = []
    first_by_section = {}
    for report_id, section in rows:
        if report_id in seen:
            continue
        seen.add(report_id)
        reports.append((report_id, section))
        first_by_section.setdefault(section, report_id)
    return reports, first_by_section


def registered_route_ids():
    activity = ROOT / "manager/app/src/main/java/ir/meelano/manager/MainActivity.java"
    screen_dir = ROOT / "manager/app/src/main/java/ir/meelano/manager/screens"
    classes = re.findall(r'reg\(new\s+([A-Za-z0-9_]+)\s*\(', activity.read_text(encoding="utf-8"))
    if not classes:
        raise RuntimeError("Could not find registered Manager routes in MainActivity.java")
    ids = set()
    for class_name in classes:
        source = screen_dir / f"{class_name}.java"
        text = source.read_text(encoding="utf-8")
        method = re.search(r'public\s+String\s+id\s*\(\s*\)\s*\{([^}]+)\}', text)
        if not method:
            raise RuntimeError(f"Could not parse id() for registered screen {class_name}")
        ids.update(re.findall(r'"([a-z][a-z0-9_]*)"', method.group(1)))
    return ids


def report_detail_motif(kind: str, seed: int) -> str:
    # Per-report data bars vary deterministically, so two detail pages never reuse
    # the exact same image even when they belong to one report family.
    heights = [58 + ((seed >> (i * 5)) & 0x3F) for i in range(4)]
    x0 = 181
    bars = []
    for i, height in enumerate(heights):
        x = x0 + i * 42
        y = 301 - height
        fill = "url(#jadeLight)" if i == ((seed >> 3) % 4) else "url(#jade)"
        bars.append(f'<rect x="{x}" y="{y}" width="27" height="{height}" rx="6" fill="{fill}" stroke="#C39343" stroke-width="4"/>')
    badge_value = 1 + (seed % 9)
    badges = [
        '<path d="M190 205c26-37 67-38 91-4 23 34-3 73-40 73s-76-31-51-69Z" fill="url(#jade)" stroke="#C99642" stroke-width="6"/>',
        '<circle cx="236" cy="233" r="36" fill="url(#jade)" stroke="#C99642" stroke-width="6"/><circle cx="275" cy="233" r="28" fill="url(#gold)" stroke="#FFF0C0" stroke-width="5"/>',
        '<path d="M185 258v-43l44-29 44 29v43l-44 25Z" fill="url(#jade)" stroke="#C99642" stroke-width="6"/><path d="m185 215 44 24 44-24m-44 24v44" fill="none" stroke="#F2D68A" stroke-width="5"/>',
        '<path d="M229 184c-31 0-52 23-52 52 0 36 52 79 52 79s52-43 52-79c0-29-21-52-52-52Z" fill="url(#jade)" stroke="#C99642" stroke-width="6"/><circle cx="229" cy="234" r="17" fill="url(#gold)"/>',
        '<path d="m225 185 13 29 33 5-24 23 6 33-28-16-29 16 6-33-24-23 33-5Z" fill="url(#gold)" stroke="#B37C2A" stroke-width="5"/>',
        '<circle cx="230" cy="232" r="38" fill="url(#gold)" stroke="#FFF0C2" stroke-width="5"/><path d="M230 208v47m13-37c-8-11-27-8-27 3 0 15 28 8 28 23 0 11-19 15-28 5" fill="none" stroke="#78531E" stroke-width="5"/>',
    ]
    kind_badge = {
        "sales": 0, "profit": 0, "report": 0,
        "customers": 1, "users": 1,
        "warehouse": 2, "basket": 2, "products": 2,
        "visitor_work": 3, "visitors": 3,
        "assistant": 4,
        "cash": 5, "cash_in": 5, "cash_out": 5, "cheque": 5,
    }
    badge_index = kind_badge.get(kind, (seed >> 8) % len(badges))
    central = badges[badge_index]
    # Shift the detail badge subtly by report id while keeping the section motif.
    if seed & 0x1000:
        central = central.replace("stroke-width=\"6\"", "stroke-width=\"7\"")
    accent = "#0A7657" if (seed & 1) else "#B98436"
    return f'''<g stroke-linejoin="round" stroke-linecap="round">
      <path d="M145 89h199l27 29v271H145Z" fill="url(#porcelain)" stroke="url(#goldEdge)" stroke-width="8"/>
      <path d="M344 89v34h27" fill="#E7D4A8" stroke="#B98436" stroke-width="6"/>
      <path d="M177 150h143M177 174h90" stroke="#BE9655" stroke-width="6"/>
      {central}
      <path d="M165 319h183" stroke="#D9C69A" stroke-width="5"/>
      {''.join(bars)}
      <circle cx="343" cy="354" r="24" fill="url(#gold)" stroke="#FFF0C2" stroke-width="5"/>
      <path d="m333 354 7 8 14-17" fill="none" stroke="{accent}" stroke-width="5"/>
      <path d="M175 393h116" stroke="#C6A15A" stroke-width="5"/>
      <path d="M304 386h25" stroke="#C6A15A" stroke-width="5"/>
      <path d="M315 380v13" stroke="#C6A15A" stroke-width="5"/>
      <circle cx="{188 + (badge_value * 13)}" cy="140" r="5" fill="#D0A34E" opacity=".9"/>
    </g>'''


def halo_ornament(seed: int) -> str:
    ornaments = [
        '<path d="M125 317A166 166 0 0 1 382 150" fill="none" stroke="#EAC66F" stroke-width="8" stroke-dasharray="3 16" opacity=".42"/>',
        '<path d="m256 77 143 82v164l-143 83-143-83V159Z" fill="none" stroke="#75CDA2" stroke-width="7" opacity=".26"/>',
        '<ellipse cx="256" cy="244" rx="165" ry="175" fill="none" stroke="#E5BF67" stroke-width="6" stroke-dasharray="2 18" opacity=".4"/>',
        '<path d="M144 142h224v217H144Z" rx="42" fill="none" stroke="#73C99B" stroke-width="8" opacity=".24"/>',
        '<path d="M117 215q62-93 139-92t139 92M123 279q59 92 133 93t133-93" fill="none" stroke="#E9C46C" stroke-width="7" opacity=".29"/>',
        '<path d="M256 74v50m0 238v50M86 244h48m244 0h48M136 124l35 35m170 170 35 35m0-240-35 35m-170 170-35 35" stroke="#E6C16C" stroke-width="7" stroke-linecap="round" opacity=".34"/>',
        '<path d="M128 340c0-122 57-214 128-214s128 92 128 214" fill="none" stroke="#67C398" stroke-width="9" opacity=".28"/>',
        '<path d="M161 116c36-24 78-36 121-36s85 12 121 36M161 367c36 24 78 36 121 36s85-12 121-36" fill="none" stroke="#EAC66F" stroke-width="7" opacity=".32"/>',
    ]
    return ornaments[seed % len(ornaments)]


def plinth_engraving(seed: int) -> str:
    emblems = [
        '<path d="m370 393 14 13-14 13-14-13Z" fill="url(#jadeLight)" stroke="#FFF0C1" stroke-width="3"/>',
        '<path d="m360 406 7 7 14-16" fill="none" stroke="#0A684D" stroke-width="5"/>',
        '<path d="M359 412v-10h6v10m8 0v-15h6v15" fill="none" stroke="#0A684D" stroke-width="4"/>',
        '<path d="M370 397c-9 0-14 7-14 14 0 10 14 21 14 21s14-11 14-21c0-7-5-14-14-14Z" fill="url(#jadeLight)" stroke="#FFF0C1" stroke-width="3"/><circle cx="370" cy="411" r="4" fill="url(#gold)"/>',
        '<path d="m370 396 5 9 10 2-7 7 2 10-10-5-9 5 2-10-7-7 10-2Z" fill="url(#jadeLight)" stroke="#FFF0C1" stroke-width="3"/>',
        '<circle cx="370" cy="406" r="9" fill="url(#jadeLight)" stroke="#FFF0C1" stroke-width="3"/><path d="M370 400v12m4-9c-2-3-8-2-8 1 0 4 8 2 8 5 0 3-6 4-8 1" fill="none" stroke="#0A684D" stroke-width="2"/>',
        '<path d="M360 411q10-20 20 0-10 18-20 0Zm10-10v22" fill="url(#jadeLight)" stroke="#FFF0C1" stroke-width="3"/>',
        '<path d="M360 405h20m-7-7 7 7-7 7" fill="none" stroke="#0A684D" stroke-width="4"/>',
    ]
    code = []
    for i in range(5):
        x = 350 + i * 10
        height = 4 + ((seed >> (i * 3)) & 7)
        code.append(f'<path d="M{x} 420v-{height}" stroke="#FFF0C1" stroke-width="2" opacity=".9"/>')
    return ('<circle cx="370" cy="406" r="23" fill="url(#gold)" stroke="#FFF1C8" stroke-width="4"/>'
            '<circle cx="370" cy="406" r="18" fill="url(#jade)" stroke="#906322" stroke-width="3"/>'
            + emblems[seed % len(emblems)] + ''.join(code))


def svg_document(motif: str, seed: int = 0) -> str:
    # A resource-keyed halo and small engraved hallmark keep sibling pages
    # individually recognizable while sharing one luxury family system.
    return f'''<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 512 512">
  <defs>
    <linearGradient id="gold" x1="0" y1="0" x2="0.15" y2="1"><stop offset="0" stop-color="#FFF1C6"/><stop offset=".24" stop-color="#E9C16A"/><stop offset=".55" stop-color="#B77A28"/><stop offset=".78" stop-color="#F5D783"/><stop offset="1" stop-color="#9B6723"/></linearGradient>
    <linearGradient id="goldDeep" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#D8A84D"/><stop offset=".5" stop-color="#996522"/><stop offset="1" stop-color="#EAC56F"/></linearGradient>
    <linearGradient id="goldEdge" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#FFF0BC"/><stop offset=".42" stop-color="#D9AE58"/><stop offset="1" stop-color="#80561D"/></linearGradient>
    <linearGradient id="jade" x1="0" y1="0" x2=".82" y2="1"><stop offset="0" stop-color="#91E1BE"/><stop offset=".16" stop-color="#168362"/><stop offset=".48" stop-color="#07513D"/><stop offset=".78" stop-color="#0D7656"/><stop offset="1" stop-color="#06372D"/></linearGradient>
    <linearGradient id="jadeLight" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#D4F2D7"/><stop offset=".2" stop-color="#56B88B"/><stop offset=".55" stop-color="#0A6A4E"/><stop offset="1" stop-color="#C7A45B"/></linearGradient>
    <linearGradient id="porcelain" x1="0" y1="0" x2=".18" y2="1"><stop offset="0" stop-color="#FFFDF5"/><stop offset=".5" stop-color="#F1E6CE"/><stop offset="1" stop-color="#D6C39D"/></linearGradient>
    <radialGradient id="aura"><stop offset="0" stop-color="#54C89A" stop-opacity=".2"/><stop offset=".65" stop-color="#2E9A75" stop-opacity=".07"/><stop offset="1" stop-color="#2E9A75" stop-opacity="0"/></radialGradient>
  </defs>
  <ellipse cx="256" cy="239" rx="194" ry="209" fill="url(#aura)" opacity="{0.72 if seed % 2 else 0.9}"/>
  <ellipse cx="256" cy="431" rx="135" ry="13" fill="#042A22" opacity=".12"/>
  {halo_ornament(seed)}
  {motif}
  <path d="M109 387q147 46 294 0v32q-147 53-294 0Z" fill="url(#goldDeep)" stroke="#B5802F" stroke-width="5"/>
  <ellipse cx="256" cy="389" rx="149" ry="27" fill="url(#gold)" stroke="#F6D98B" stroke-width="5"/>
  <ellipse cx="256" cy="384" rx="118" ry="18" fill="url(#jade)" stroke="#D3AC5C" stroke-width="4"/>
  <path d="M150 386q106 27 212 0" fill="none" stroke="#FFF0C5" stroke-width="4" opacity=".72"/>
  {plinth_engraving(seed)}
  <path d="M105 147l6 16 16 6-16 6-6 16-6-16-16-6 16-6Zm304 75 5 13 13 5-13 5-5 13-5-13-13-5 13-5Zm-25-121 4 10 10 4-10 4-4 10-4-10-10-4 10-4Z" fill="#EAC66F" opacity=".76"/>
</svg>'''


def get_convert():
    binary = shutil.which("magick") or shutil.which("convert")
    if not binary:
        raise RuntimeError("ImageMagick `convert` (or `magick`) is required to encode WebP artwork")
    return binary


def get_svg_renderer():
    rsvg = shutil.which("rsvg-convert")
    if rsvg:
        return ("rsvg", rsvg)
    node = shutil.which("node")
    module = ROOT / "node_modules/@resvg/resvg-js"
    if node and module.exists():
        return ("resvg", node)
    raise RuntimeError("Install rsvg-convert or run `npm install --no-save --no-package-lock @resvg/resvg-js` to rasterize SVG artwork")


def rasterize_svg(renderer, source: Path, target: Path):
    kind, binary = renderer
    if kind == "rsvg":
        command = [binary, "--width", "512", "--height", "512", "--output", str(target), str(source)]
    else:
        js = ("const fs=require('fs');"
              "const{Resvg}=require(require.resolve('@resvg/resvg-js',{paths:[process.cwd()]}));"
              "const svg=fs.readFileSync(process.argv[1],'utf8');"
              "const png=new Resvg(svg,{fitTo:{mode:'width',value:512}}).render().asPng();"
              "fs.writeFileSync(process.argv[2],png);")
        command = [binary, "-e", js, str(source), str(target)]
    result = subprocess.run(command, cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
    if result.returncode:
        raise RuntimeError(f"Could not rasterize {source.name}: {result.stderr.strip()}")


def encode_webp(convert: str, png: Path, target: Path):
    command = [convert, str(png), "-strip", "-define", "webp:method=6", "-quality", "88", str(target)]
    result = subprocess.run(command, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
    if result.returncode:
        raise RuntimeError(f"Could not encode {target.name}: {result.stderr.strip()}")


def render_one(convert: str, renderer, name: str, motif: str, seed: int, temp: Path):
    filename = f"art_{name}.webp"
    target = RES / filename
    if filename in PRESERVE and target.exists():
        return False
    source = temp / f"{name}.svg"
    png = temp / f"{name}.png"
    source.write_text(svg_document(motif, seed), encoding="utf-8")
    rasterize_svg(renderer, source, png)
    encode_webp(convert, png, target)
    return True


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="report missing expected assets without rendering")
    parser.add_argument("--missing-only", action="store_true",
                        help="render only expected images that do not exist yet")
    args = parser.parse_args()

    reports, first_by_section = read_report_catalog()
    registered = registered_route_ids()
    unillustrated = sorted(registered - set(SCREEN_ART))
    if unillustrated:
        raise RuntimeError("Registered routes lack a hero motif: " + ", ".join(unillustrated))
    motifs = {}
    motifs.update(SCREEN_ART)
    motifs.update(SUBPAGE_ART)
    # Give internal reports their own illustrations, plus a unique illustration
    # for every section landing page and the combined treasury shelf.
    for section, first_id in first_by_section.items():
        motifs[f"report_group_{first_id}"] = REPORT_KIND.get(section, "report")
    motifs["report_group_treasury"] = "cash"

    expected = set(f"art_{name}.webp" for name in motifs)
    expected.update(f"art_report_{report_id}.webp" for report_id, _ in reports)
    missing = sorted(name for name in expected if not (RES / name).is_file())
    if args.check:
        print(f"Expected artwork: {len(expected)} files; missing: {len(missing)}")
        for name in missing:
            print(name)
        raise SystemExit(1 if missing else 0)

    RES.mkdir(parents=True, exist_ok=True)
    convert = get_convert()
    renderer = get_svg_renderer()
    generated = 0
    skipped = sum(1 for name in expected if (RES / name).is_file()
                  and (args.missing_only or name in PRESERVE))
    with tempfile.TemporaryDirectory(prefix="manager-hero-svg-") as td:
        temp = Path(td)
        for name, kind in sorted(motifs.items()):
            if args.missing_only and (RES / f"art_{name}.webp").is_file():
                continue
            if render_one(convert, renderer, name, MOTIFS.get(kind, MOTIFS["report"]), stable_seed(name), temp):
                generated += 1
        for report_id, section in reports:
            name = f"report_{report_id}"
            seed = stable_seed(report_id)
            target = RES / f"art_{name}.webp"
            if args.missing_only and target.is_file():
                continue
            source = temp / f"{name}.svg"
            png = temp / f"{name}.png"
            source.write_text(svg_document(report_detail_motif(REPORT_KIND.get(section, "report"), seed), seed), encoding="utf-8")
            rasterize_svg(renderer, source, png)
            encode_webp(convert, png, target)
            generated += 1

    # Validate the canonical three AI files too; they are retained as part of the set.
    missing = sorted(name for name in expected if not (RES / name).is_file())
    if missing:
        raise RuntimeError("Artwork generation incomplete: " + ", ".join(missing))
    print(f"Generated {generated} illustrations; preserved {skipped} existing hero assets; total catalog {len(expected)}.")


if __name__ == "__main__":
    main()
