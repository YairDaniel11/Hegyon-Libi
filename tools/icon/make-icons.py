# Makes every icon of the app from the lines below: an open book in gold, and a heart that rises from it, on light grey.
#   pip install resvg-py; python3 tools/icon/make-icons.py [a folder for a large picture too]
# Below Android 8 the launcher gets PNGs only: an XML icon there closed the home screen of an old phone.
# So the adaptive icon stays in mipmap-anydpi-v26, and nothing but PNGs is in the other mipmap folders.
import os, re, sys
import resvg_py

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../app/src/main/res')
# The right half of each line, on the 108x108 canvas of an adaptive icon, of which phones show the middle 72x72.
HALF = [
    ('the book', 'M54,81C62,72 70,70 82,70V41'),
    ('the outer page, that closes the heart', 'M54,70.5C58,61 75,54.5 75,41C75,33.5 69.5,29.5 64.5,29.5C59.5,29.5 55.5,33 54,38'),
    ('the page inside it', 'M54,61C56.5,54.5 66.5,50 67.5,41'),
]
GOLD = [(0, '#D9A233'), (.5, '#B87C1C'), (1, '#8A5510')]
GREY = [(0, '#F1F2F5'), (1, '#D5D7DE')]
WIDTH = 2.9
# where a pixel is large the lines are a little thicker, or they fade
SIZES = {'ldpi': (36, 3.9), 'mdpi': (48, 3.4), 'hdpi': (72, 3.1), 'xhdpi': (96, WIDTH), 'xxhdpi': (144, WIDTH), 'xxxhdpi': (192, WIDTH)}


def mirror(d):
    """The left half: every x about the middle, 54."""
    d = re.sub(r'(-?[\d.]+),(-?[\d.]+)', lambda m: f'{108 - float(m[1]):g},{m[2]}', d)
    return d


def heights(d):
    ys = [float(y) for y in re.findall(r',([\d.]+)', d)] + [float(y) for y in re.findall(r'V([\d.]+)', d)]
    return min(ys), max(ys)


def svg(width, tile=True):
    grads, lines = [], []
    for i, (_, d) in enumerate(HALF):
        lo, hi = heights(d)
        grads.append(f'<linearGradient id="g{i}" gradientUnits="userSpaceOnUse" x1="0" y1="{lo}" x2="0" y2="{hi}">'
                     + ''.join(f'<stop offset="{o}" stop-color="{c}"/>' for o, c in GOLD) + '</linearGradient>')
        for h in (d, mirror(d)):
            lines.append(f'<path d="{h}" stroke="url(#g{i})"/>')
    grads.append('<linearGradient id="b" gradientUnits="userSpaceOnUse" x1="0" y1="0" x2="0" y2="108">'
                 + ''.join(f'<stop offset="{o}" stop-color="{c}"/>' for o, c in GREY) + '</linearGradient>')
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72"><defs>{"".join(grads)}</defs>'
            f'<rect x="19" y="19" width="70" height="70" rx="17" fill="url(#b)"/>'
            f'<g fill="none" stroke-width="{width}" stroke-linecap="round" stroke-linejoin="round">{"".join(lines)}</g></svg>')


def gradient(stops, lo, hi, attr):
    items = ''.join(f'                <item android:offset="{o:g}" android:color="#FF{c[1:]}" />\n' for o, c in stops)
    return (f'        <aapt:attr name="android:{attr}">\n            <gradient android:type="linear" android:startX="0" android:startY="{lo:g}"'
            f' android:endX="0" android:endY="{hi:g}">\n{items}            </gradient>\n        </aapt:attr>\n')


def vector(body, note):
    return ('<!-- Made by tools/icon/make-icons.py: ' + note + ' -->\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    xmlns:aapt="http://schemas.android.com/aapt"\n'
            '    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n' + body + '</vector>\n')


def write(path, data):
    path = os.path.join(RES, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'wb') as f:
        f.write(data if isinstance(data, bytes) else data.encode())


front = ''
for note, d in HALF:
    lo, hi = heights(d)
    front += (f'    <!-- {note} -->\n    <path android:strokeWidth="{WIDTH}" android:strokeLineCap="round" android:strokeLineJoin="round"\n'
              f'        android:pathData="{d}{mirror(d)}">\n' + gradient(GOLD, lo, hi, 'strokeColor') + '    </path>\n')
write('drawable/ic_launcher_fg.xml', vector(front, 'the lines'))
write('drawable/ic_launcher_bg.xml', vector('    <path android:pathData="M0,0h108v108h-108z">\n' + gradient(GREY, 0, 108, 'fillColor') + '    </path>\n', 'the ground'))
for name, (px, width) in SIZES.items():
    write(f'mipmap-{name}/ic_launcher.png', bytes(resvg_py.svg_to_bytes(svg_string=svg(width), width=px, height=px)))
if len(sys.argv) > 1:
    with open(os.path.join(sys.argv[1], 'icon.svg'), 'w') as f:
        f.write(svg(WIDTH))
