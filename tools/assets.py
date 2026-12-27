"""Generates the original textures, models and demo loops."""
import json, os, random, struct, subprocess, wave, zlib, math
R = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'pack')
for d in ('textures', 'models', 'sounds'): os.makedirs(f'{R}/{d}', exist_ok=True)
def png(path, px):
    raw = b''.join(b'\0' + b''.join(bytes(px(x, y)) for x in range(16)) for y in range(16))
    ch = lambda t, d: struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d))
    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + ch(b'IHDR', struct.pack('>IIBBBBB', 16, 16, 8, 2, 0, 0, 0)) + ch(b'IDAT', zlib.compress(raw)) + ch(b'IEND', b''))
body, rim, cone = (22, 22, 26), (70, 72, 80), (45, 46, 52)
ring = lambda x, y, cx, cy, r: (rim if r - 1.2 < math.dist((x, y), (cx, cy)) <= r else cone if math.dist((x, y), (cx, cy)) <= r else None)
edge = lambda x, y: x in (0, 15) or y in (0, 15)
art = {
 'line_array': lambda x, y: rim if edge(x, y) or y in (5, 10) else (cone if x % 2 else body),
 'subwoofer': lambda x, y: rim if edge(x, y) else ring(x, y, 7.5, 7.5, 6) or body,
 'amplifier': lambda x, y: (40, 220, 90) if y == 4 and x in (3, 5, 7) else rim if edge(x, y) or (y == 10 and 3 <= x <= 12) else body,
 'mixer': lambda x, y: (220, 220, 225) if x % 3 == 2 and y == 4 + (x % 5) else rim if edge(x, y) or x % 3 == 2 and 2 < y < 13 else body,
 'dj_controller': lambda x, y: ring(x, y, 4, 8, 3.5) or ring(x, y, 11, 8, 3.5) or (rim if edge(x, y) else body),
 'par_light': lambda x, y: (120, 190, 255) if math.dist((x, y), (7.5, 7.5)) < 4 else ring(x, y, 7.5, 7.5, 6) or body,
}
size = {'line_array': (1, 4, 3, 15, 12, 13), 'subwoofer': (1, 0, 1, 15, 14, 15), 'amplifier': (1, 2, 3, 15, 9, 13),
        'mixer': (1, 6, 2, 15, 9, 14), 'dj_controller': (0, 6, 3, 16, 8, 13), 'par_light': (4, 2, 4, 12, 10, 12)}
for name, f in art.items():
    png(f'{R}/textures/{name}.png', f)
    b = size[name]
    face = {'uv': [0, 0, 16, 16], 'texture': '#t'}
    json.dump({'textures': {'t': f'realsound:block/{name}', 'particle': f'realsound:block/{name}'},
               'elements': [{'from': list(b[:3]), 'to': list(b[3:]), 'faces': {k: face for k in ('north','south','east','west','up','down')}}]},
              open(f'{R}/models/{name}.json', 'w'))
SR = 32000
def write(name, samples):
    with wave.open('/tmp/t.wav', 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes(b''.join(struct.pack('<h', int(max(-1, min(1, s)) * 30000)) for s in samples))
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', '/tmp/t.wav', '-c:a', 'libvorbis', '-q:a', '3', f'{R}/sounds/{name}.ogg'], check=True)
random.seed(1)
tracks = {'house': ([220, 262, 330, 262], 55), 'breaks': ([294, 247, 220, 330], 62), 'dub': ([196, 196, 233, 175], 49)}
for name, (notes, root) in tracks.items():
    main, sub = [], []
    for i in range(SR * 4):
        t = i / SR; beat = t % 0.5; half = (t + 0.25) % 0.5
        n = notes[int(t) % 4]
        lead = 0.22 * math.copysign(1, math.sin(2*math.pi*n*t)) * math.exp(-6 * (t % 0.25))
        hat = 0.25 * random.uniform(-1, 1) * math.exp(-40 * half)
        click = 0.4 * math.sin(2*math.pi*150*beat) * math.exp(-25 * beat)
        main.append(lead + hat + click)
        kick = 0.7 * math.sin(2*math.pi*(50*beat + 3*(1 - math.exp(-30*beat)))) * math.exp(-9 * beat)
        sub.append(kick + 0.25 * math.sin(2*math.pi*root*t) * min(1, beat * 8))
    write(name + '_main', main); write(name + '_sub', sub)
