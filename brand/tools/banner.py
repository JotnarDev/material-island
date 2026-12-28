"""The animated header of the README: a phone whose camera lets a drop fall, which opens into the island while
the other activities pop out around it. It has its own dark background, so it reads in GitHub's light and dark themes.

    python3 brand/tools/banner.py <chrome>

Writes brand/banner.webp and brand/banner-es.webp. Everything on it is drawn here, with made-up content. Needs Pillow."""
import base64
import math
import subprocess
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
FPS, SECONDS = 20, 7.0

# Textos del banner: inglés y español (un README por idioma).
TEXT = {
    "": ("Your camera hole,", "put to work.",
         "Music, calls, timers and more, live around your camera. A dynamic island in Material You.",
         "Demo song", "Incoming call", "Timer · Pasta", "Turn right", "Tap to copy", "Charging"),
    "-es": ("Tu cámara,", "manos a la obra.",
            "Música, llamadas, temporizadores y más, alrededor de tu cámara. Una isla dinámica en Material You.",
            "Canción demo", "Llamada", "Temporizador", "A la derecha", "Toca y copia", "Cargando"),
}


def uri(p, m):
    return f"data:{m};base64,{base64.b64encode(p.read_bytes()).decode()}"


def icon(d, c, s=20, fill=True):
    a = f'fill="{c}"' if fill else f'fill="none" stroke="{c}" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"'
    return f'<svg width="{s}" height="{s}" viewBox="0 0 24 24" {a}><path d="{d}"/></svg>'
CALL = 'M6.6 10.8a15 15 0 0 0 6.6 6.6l2.2-2.2a1 1 0 0 1 1-.25 11 11 0 0 0 3.6.6 1 1 0 0 1 1 1V20a1 1 0 0 1-1 1A17 17 0 0 1 3 4a1 1 0 0 1 1-1h3.5a1 1 0 0 1 1 1 11 11 0 0 0 .6 3.6 1 1 0 0 1-.25 1z'
TIMER = 'M12 6a8 8 0 1 0 0 16 8 8 0 0 0 0-16zM12 10v4M9 2h6'
TURN = 'M8 20v-8a4 4 0 0 1 4-4h6M14 4l4 4-4 4'
BOLT = 'M13 2 4 14h6l-1 8 9-12h-6z'
CHAT = 'M4 4h16a1 1 0 0 1 1 1v11a1 1 0 0 1-1 1H8l-5 4V5a1 1 0 0 1 1-1z'
def act(x, y, bg, fg, ic, title, sub):
    return (f'<div class="act" style="left:{x}px;top:{y}px"><i style="background:{bg}">{ic}</i>'
            f'<div><b style="color:{fg}">{title}</b><span>{sub}</span></div></div>')
def cookie(cx, cy, r, amp, n=9):
    pts = []
    for i in range(360):
        t = math.radians(i); k = r*(1+amp*math.cos(n*t))
        pts.append(f'{cx+k*math.cos(t):.1f},{cy+k*math.sin(t):.1f}')
    return f'<polygon points="{" ".join(pts)}"/>'
SCRIPT = r"""<script>
const t = parseFloat(location.hash.slice(1)||'3');
const clamp = x => Math.max(0, Math.min(1, x)), p = (a,b) => clamp((t-a)/(b-a));
const ease = x => x*x*(3-2*x), lerp = (a,b,k) => a+(b-a)*k;
const spring = x => x<=0?0:x>=1?1:1-Math.exp(-6*x)*Math.cos(9*x);
const q = s => document.querySelector(s), all = s => [...document.querySelectorAll(s)];
// Gota: cae (0.4-1.0), se abre (1.0-1.7); al final se cierra (5.9-6.4) y vuelve a la cámara (6.4-6.8).
const fall = t<5.9 ? ease(p(.4,1.0)) : 1-ease(p(6.4,6.8));
const soft = x => x<=0?0:x>=1?1:1-Math.exp(-7*x)*Math.cos(6*x);
const open = t<5.9 ? soft(p(1.0,1.8)) : 1-ease(p(5.9,6.4));
const cy = lerp(26, 88, fall), d = 44;
const w = Math.min(334, lerp(d, 330, open)), h = lerp(d, 222, open), ty = lerp(cy-d/2, 66, open);
const isl = q('.island');
isl.style.width = w+'px'; isl.style.height = h+'px'; isl.style.left = (175-w/2)+'px'; isl.style.top = ty+'px';
isl.style.borderRadius = Math.min(42, h/2)+'px';
const mix = clamp(open), c = (a,b) => Math.round(lerp(a,b,mix));
isl.style.background = `rgb(${c(0,46)},${c(0,22)},${c(0,16)})`;
isl.style.display = fall < .02 ? 'none' : 'block';
isl.style.overflow = 'hidden';
const inner = t<5.9 ? p(1.35,1.85) : 1-p(5.85,6.05);
[...isl.children].forEach(e => { e.style.opacity = inner; });
// El contenido queda centrado mientras la tarjeta crece.
[...isl.children].forEach(e => { e.style.translate = `${(w-330)/2}px 0`; });
// Cuello líquido: cintura que se afina hasta cortarse.
const neck = q('.neck'), gap = cy-26, waist = 15*(1-gap/62);
if (fall > .02 && waist > 1.2 && open < .08) {
  const x = 175, mid = (26+cy)/2;
  neck.innerHTML = `<path d="M${x-16} 30C${x-13} ${mid-6} ${x-waist} ${mid-6} ${x-waist} ${mid}C${x-waist} ${mid+6} ${x-13} ${mid+6} ${x-18} ${cy-10}H${x+18}C${x+13} ${mid+6} ${x+waist} ${mid+6} ${x+waist} ${mid}C${x+waist} ${mid-6} ${x+13} ${mid-6} ${x+16} 30Z"/><circle cx="${x}" cy="26" r="17"/>`;
} else neck.innerHTML = fall>.02 ? '<circle cx="175" cy="26" r="17"/>' : '';
// Actividades: salen una a una y se recogen antes de cerrar.
const order = [0,3,1,4,2];
all('.act').forEach((a,i) => {
  const n = order.indexOf(i), s0 = 1.8+n*.22;
  const k = t<5.6 ? spring(p(s0, s0+.7)) : 1-ease(p(5.6+n*.04, 5.95+n*.04));
  const dir = i<3 ? 1 : -1;
  a.style.opacity = clamp(k*1.6);
  a.style.transform = `translateX(${dir*(1-k)*70}px) scale(${.5+.5*k})`;
  a.style.translate = `0 ${Math.sin(2*Math.PI*(t/7*2 + i*.21))*3}px`;
});
// Vida en reposo: onda, ecualizador y cuentas (ciclos enteros para que el bucle no salte).
q('.seek path').setAttribute('d', 'M0 8' + Array.from({length:11},(_,i)=>` q7 ${i%2?7:-7} 14 0`).join(''));
const shift = (t*28) % 28;
const g = q('.seek path'); g.setAttribute('transform', `translate(${36-28+shift} 2)`); g.style.clipPath = `inset(-10px ${28+shift-18}px -10px ${28-shift}px)`;
all('.eq rect').forEach((r,i) => { const hh = 14+11*Math.sin(2*Math.PI*(t*(9+i%3*2)/7 + i*.27)); r.setAttribute('height', hh); r.setAttribute('y', (26-hh)/2); });
const s = 272 - Math.floor(p(1.8,5.6)*3);
all('.act b')[1].textContent = `${Math.floor(s/60)}:${String(s%60).padStart(2,'0')}`;
all('.act b')[4].textContent = `${80+Math.floor(p(3,5)*2)} %`;
</script>"""


def html_for(lang):
    line1, line2, sub, song, calling, timer, turn, copy, charging = TEXT[lang]
    font = uri(ROOT/'brand/tools/GoogleSansFlex-variable-latin.woff2', 'font/woff2')
    logo = uri(ROOT/'brand/lockup-horizontal-color-dark.svg', 'image/svg+xml')
    acts = (act(586, 120, '#1E4D2B', '#8EE6A4', icon(CALL, '#8EE6A4'), 'Alex', calling)
          + act(572, 222, '#2F3B5C', '#B9C8FF', icon(TIMER, '#B9C8FF', fill=False), '4:32', timer)
          + act(590, 324, '#4A3C12', '#F3CF6B', icon(TURN, '#F3CF6B', fill=False), '120 m', turn)
          + act(1100, 150, '#3D2F5C', '#D6C2FF', icon(CHAT, '#D6C2FF'), '482 913', copy)
          + act(1100, 262, '#17492F', '#7FE0A8', icon(BOLT, '#7FE0A8'), '80 %', charging))
    wave = 'M0 8' + ''.join(f' q7 {-7 if i%2==0 else 7} 14 0' for i in range(9))
    eq = ''.join(f'<rect x="{i*7}" y="{(26-h)/2}" width="4" height="{h}" rx="2"/>' for i, h in enumerate((12, 24, 16, 26, 10)))
    CORAL = '#FF9B7D'
    return f"""<!doctype html><meta charset="utf-8"><style>
@font-face {{ font-family: G; src: url({font}); font-weight: 100 900; }}
html, body {{ margin:0; width:1280px; height:460px; background:transparent; overflow:hidden; }}
.card {{ position:relative; width:1280px; height:460px; border-radius:36px; overflow:hidden; background:#111318; font-family:G,sans-serif; color:#E2E2E9; }}
.big {{ position:absolute; left:0; top:0; fill:#1B2233; }}
.text {{ position:absolute; left:60px; top:66px; }}
.logo {{ display:block; height:70px; margin-left:-4px; }}
h1 {{ margin:44px 0 0; font-size:58px; line-height:1.06; letter-spacing:-.03em; font-weight:860; font-variation-settings:'ROND' 100; white-space:nowrap; }}
h1 b {{ display:block; color:#A8C7FA; font-weight:860; }}
p {{ margin:22px 0 0; font-size:21px; line-height:1.45; color:#C4C6D0; width:440px; }}
.phone {{ position:absolute; left:750px; top:26px; width:350px; height:470px; border-radius:52px; background:#05060a; padding:8px; box-shadow:0 0 0 2px #ffffff30; }}
.screen {{ position:relative; width:100%; height:100%; border-radius:44px; background:#28344F; overflow:hidden; }}
.screen .big {{ fill:#33436A; }}
.bar {{ position:absolute; top:17px; left:26px; right:24px; display:flex; justify-content:space-between; font-size:14px; font-weight:600; }}
.neck {{ position:absolute; left:0; top:0; fill:#000; }}
.cam {{ position:absolute; left:163px; top:16px; width:20px; height:20px; border-radius:50%; background:#0b0d14; box-shadow:0 0 0 3px #000, inset 0 0 0 5px #111a30; }}
.island {{ position:absolute; left:10px; top:66px; width:330px; height:222px; border-radius:42px; background:#2E1610; }}
.art {{ position:absolute; left:20px; top:20px; }}
.t {{ position:absolute; left:96px; top:30px; line-height:1.35; }} .t b {{ display:block; font-size:19px; }} .t span {{ font-size:15px; color:#D9B8AE; }}
.eq {{ position:absolute; right:24px; top:40px; fill:{CORAL}; }}
.seek {{ position:absolute; left:22px; top:102px; }}
.time {{ position:absolute; top:106px; font-size:12px; color:#D9B8AE; }}
.play {{ position:absolute; left:130px; top:140px; width:70px; height:60px; border-radius:21px; background:{CORAL}; display:flex; align-items:center; justify-content:center; }}
.skip {{ position:absolute; top:158px; }}
.act {{ position:absolute; display:flex; align-items:center; gap:11px; height:70px; width:164px; padding:0 0 0 12px; border-radius:35px; background:#000; box-shadow:0 0 0 1px #ffffff24, 0 14px 28px #0007; }}
.act i {{ width:46px; height:46px; border-radius:50%; display:flex; align-items:center; justify-content:center; flex:none; }}
.act div {{ display:flex; flex-direction:column; line-height:1.3; }} .act b {{ font-size:19px; }} .act span {{ font-size:12px; color:#C4C6D0; white-space:nowrap; }}
</style><div class="card">
<svg class="big" width="1280" height="460">{cookie(925, 215, 300, .055)}</svg>
<div class="text"><img class="logo" src="{logo}"><h1>{line1}<b>{line2}</b></h1>
<p>{sub}</p></div>
<div class="phone"><div class="screen">
<div class="bar"><span>9:41</span><svg width="44" height="14" viewBox="0 0 44 14" fill="#E2E2E9"><path d="M0 14 14 14 14 0z"/><rect x="22" y="2" width="20" height="11" rx="3"/></svg></div>
<svg class="neck" width="350" height="90"><path d="M159 30C167 40 166 52 148 68H198C180 52 179 40 187 30Z"/><circle cx="173" cy="26" r="17"/></svg>
<div class="cam"></div>
<div class="island">
<svg class="art" width="62" height="62" viewBox="0 0 62 62"><clipPath id="c">{cookie(31,31,29,.07)}</clipPath><g clip-path="url(#c)"><rect width="62" height="62" fill="#FF8A66"/><circle cx="40" cy="52" r="30" fill="#7E57C2"/><circle cx="24" cy="58" r="20" fill="#4527A0"/><circle cx="42" cy="18" r="9" fill="#FFE082"/></g></svg>
<div class="t"><b>{song}</b><span>Material Island</span></div>
<svg class="eq" width="32" height="26">{eq}</svg>
<svg class="seek" width="290" height="20" fill="none" stroke-linecap="round"><path d="{wave}" stroke="{CORAL}" stroke-width="4" transform="translate(36 2)"/><path d="M170 2V18" stroke="{CORAL}" stroke-width="4"/><path d="M180 10H246" stroke="#6A3D33" stroke-width="4"/></svg>
<span class="time" style="left:22px">1:12</span><span class="time" style="right:22px">3:35</span>
<div class="skip" style="left:72px">{icon('M6 5h2.5v14H6zM20 5v14L9.5 12z', '#fff', 24)}</div>
<div class="play">{icon('M7 5h3.5v14H7zM13.5 5H17v14h-3.5z', '#2E1610', 26)}</div>
<div class="skip" style="right:72px">{icon('M15.5 5H18v14h-2.5zM4 5l10.5 7L4 19z', '#fff', 24)}</div>
</div></div></div>
{acts}</div>""" + SCRIPT


def render(chrome, lang):
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        page = tmp / "banner.html"
        page.write_text(html_for(lang))

        def shot(i):
            # El primer fotograma es la isla abierta: es el que se ve en las vistas previas.
            t = (3.6 + i / FPS) % SECONDS
            out = tmp / f"{i:03}.png"
            subprocess.run([chrome, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--window-size=1280,460",
                            f"--user-data-dir={tmp}/profile{i}", "--default-background-color=00000000",
                            "--virtual-time-budget=1500", f"--screenshot={out}", f"{page.as_uri()}#{t:.3f}"],
                           check=True, capture_output=True, timeout=90)
            return out

        with ThreadPoolExecutor(8) as pool:
            frames = [Image.open(p).convert("RGBA") for p in pool.map(shot, range(int(FPS * SECONDS)))]
        frames[0].save(ROOT / f"brand/banner{lang}.webp", save_all=True, append_images=frames[1:],
                       duration=1000 // FPS, loop=0, quality=82, method=4)


if __name__ == "__main__":
    for lang in TEXT:
        render(sys.argv[1], lang)
