"""
Draws Kikitori's icon: Yomitori's bird in blue, with headphones and its き.
Writes docs/immersion/icon.svg and Android's versions in app-res. き is from Noto Sans JP Bold (SIL Open Font License).
"""
import os
import re
import sys

KI, KI_BOX = 'M16.4,-71.8C23.73,-70.93 30.48,-70.42 36.65,-70.25 42.82,-70.08 48.53,-70.2 53.8,-70.6 58.4,-71 62.8,-71.6 67,-72.4 71.2,-73.2 75.33,-74.23 79.4,-75.5L81,-64C77.4,-63 73.5,-62.13 69.3,-61.4 65.1,-60.67 60.8,-60.1 56.4,-59.7 51.27,-59.3 45.35,-59.12 38.65,-59.15 31.95,-59.18 24.77,-59.57 17.1,-60.3z M14.6,-50.8C20.67,-50.27 26.47,-49.9 32,-49.7 37.53,-49.5 42.73,-49.5 47.6,-49.7 52.47,-49.9 56.9,-50.17 60.9,-50.5 66.3,-50.97 70.93,-51.65 74.8,-52.55 78.67,-53.45 82.03,-54.3 84.9,-55.1L86.9,-43.3C83.9,-42.57 80.6,-41.87 77,-41.2 73.4,-40.53 69.57,-39.97 65.5,-39.5 61.23,-39.1 56.35,-38.78 50.85,-38.55 45.35,-38.32 39.57,-38.25 33.5,-38.35 27.43,-38.45 21.37,-38.67 15.3,-39z M48,-69C47.53,-70.87 47,-72.72 46.4,-74.55 45.8,-76.38 45.13,-78.27 44.4,-80.2L57.9,-81.7C58.3,-78.57 58.82,-75.48 59.45,-72.45 60.08,-69.42 60.82,-66.5 61.65,-63.7 62.48,-60.9 63.3,-58.2 64.1,-55.6 64.9,-53.33 65.95,-50.75 67.25,-47.85 68.55,-44.95 69.97,-42.05 71.5,-39.15 73.03,-36.25 74.57,-33.63 76.1,-31.3 76.77,-30.37 77.45,-29.48 78.15,-28.65 78.85,-27.82 79.67,-27 80.6,-26.2L74.5,-17C72.63,-17.4 70.32,-17.8 67.55,-18.2 64.78,-18.6 61.92,-18.97 58.95,-19.3 55.98,-19.63 53.27,-19.93 50.8,-20.2L51.8,-29.7C53.87,-29.5 56.12,-29.3 58.55,-29.1 60.98,-28.9 62.93,-28.7 64.4,-28.5 61.73,-32.97 59.45,-37.33 57.55,-41.6 55.65,-45.87 54.07,-49.83 52.8,-53.5 52,-55.83 51.33,-57.85 50.8,-59.55 50.27,-61.25 49.78,-62.85 49.35,-64.35 48.92,-65.85 48.47,-67.4 48,-69z M33.8,-27.6C32.6,-25.93 31.57,-24.22 30.7,-22.45 29.83,-20.68 29.4,-18.7 29.4,-16.5 29.4,-12.83 31.12,-10.18 34.55,-8.55 37.98,-6.92 43,-6.1 49.6,-6.1 54.33,-6.1 58.82,-6.3 63.05,-6.7 67.28,-7.1 71.17,-7.63 74.7,-8.3L74,4.4C70.53,5 66.63,5.47 62.3,5.8 57.97,6.13 53.77,6.3 49.7,6.3 43.03,6.3 37.28,5.6 32.45,4.2 27.62,2.8 23.87,0.62 21.2,-2.35 18.53,-5.32 17.17,-9.17 17.1,-13.9 17.03,-17.1 17.45,-19.98 18.35,-22.55 19.25,-25.12 20.27,-27.6 21.4,-30z', (14.6, -81.7, 86.9, 6.3)
BLUE, MINT, YELLOW, INK, CREAM = '#1F5AA6', '#8FD6CC', '#FFC43D', '#2B2118', '#FFF6E0'


def dot(x, y, r):
    return f'M{x - r:g} {y}A{r} {r} 0 1 1 {x + r:g} {y}A{r} {r} 0 1 1 {x - r:g} {y}Z'


def box(x, y, w, h, r):
    return (f'M{x + r:g} {y}H{x + w - r:g}A{r} {r} 0 0 1 {x + w:g} {y + r:g}V{y + h - r:g}A{r} {r} 0 0 1 {x + w - r:g} {y + h:g}'
            f'H{x + r:g}A{r} {r} 0 0 1 {x} {y + h - r:g}V{y + r:g}A{r} {r} 0 0 1 {x + r:g} {y}Z')


def ki(cx, cy, height):
    x0, y0, x1, y1 = KI_BOX
    s = height / (y1 - y0)
    return re.sub(r'(-?[\d.]+),(-?[\d.]+)', lambda m: f'{cx + s * (float(m[1]) - (x0 + x1) / 2):.2f},{cy + s * (float(m[2]) - (y0 + y1) / 2):.2f}', KI)


# On Android's 108 x 108 canvas, whose middle 72 show
BEAK = 'M75.4 44.2L84 49.6L75.8 55Z'
BODY = 'M25.5 40.5C31 41 35.5 44.5 38.3 49C41 38 48.5 31 58 31C69 31 77 39.3 77 50.5C77 67.5 67 78 53 78C39 78 30 69 29.2 57C28.8 51 28 45.8 25.5 40.5Z'
BELLY = dot(52, 64.4, 11.8)
LETTER = ki(52, 64.4, 16.5)
PHONES = 'M52.2 36.1L52.3 30.8Q54.6 29.6 57.2 29.3L56.5 36.2A5.8 5.8 0 0 1 61 41.8V45.2A5.8 5.8 0 0 1 55.2 51H52.8A5.8 5.8 0 0 1 47 45.2V41.8A5.8 5.8 0 0 1 52.2 36.1Z'
CUSHION = box(50.7, 39.7, 6.6, 7.6, 3)
EYE, PUPIL = dot(68, 43.8, 3.7), dot(68.5, 43.8, 2)

COLOUR = [(BEAK, INK), (BODY, BLUE), (BELLY, CREAM), (LETTER, INK), (PHONES, INK), (CUSHION, YELLOW), (EYE, '#FFFFFF'), (PUPIL, INK)]
# One colour, for themed icons: what's inside the bird is cut out of it
ONE = [(BODY + BELLY + PHONES + CUSHION + EYE + PUPIL, '#FFFFFF'), (LETTER, '#FFFFFF'), ('M78.4 46L84 49.6L77.8 53.4C78.4 51 78.6 48.4 78.4 46Z', '#FFFFFF')]


def vector(shapes, view=108, shift=0):
    paths = ''.join(f'        <path android:fillColor="{c}" android:fillType="{'nonZero' if d == LETTER else 'evenOdd'}" android:pathData="{d}" />\n' for d, c in shapes)
    return ('<?xml version="1.0" encoding="utf-8"?>\n<!-- Made by immersion/make-icon.py -->\n<vector xmlns:android="http://schemas.android.com/apk/res/android"'
            f' android:width="{view}dp" android:height="{view}dp" android:viewportWidth="{view}" android:viewportHeight="{view}">\n'
            f'    <group android:translateX="{-shift}" android:translateY="{-shift}">\n{paths}    </group>\n</vector>\n')


def write(path, text):
    path = os.path.join(os.path.dirname(os.path.abspath(__file__)), path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write(text)


def svg(shapes, ground):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72" width="144" height="144"><path fill="{ground}" d="{box(18, 18, 72, 72, 18)}"/>'
            + ''.join(f'<path fill="{c}" fill-rule="{'nonzero' if d == LETTER else 'evenodd'}" d="{d}"/>' for d, c in shapes) + '</svg>\n')


write('../docs/immersion/icon.svg', svg(COLOUR, MINT))
write('app-res/drawable/ic_launcher_background.xml', vector([('M0 0H108V108H0Z', MINT)]))
write('app-res/drawable/ic_launcher_foreground.xml', vector(COLOUR))
write('app-res/drawable/ic_launcher_monochrome.xml', vector(ONE))
# Before Android 8 there are no layers
for name in 'app_icon', 'app_icon_alt':
    write(f'app-res/mipmap-anydpi/{name}.xml', vector([(box(18, 18, 72, 72, 18), MINT)] + COLOUR, 72, 18))
if sys.argv[1:]:  # the one-colour version, to look at
    write(sys.argv[1], svg(ONE, '#3F5F8A'))
