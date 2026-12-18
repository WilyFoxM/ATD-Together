"""Local-only Minecraft 26.3 benchmark. Invoked by duo.py."""
import hashlib
import json
from pathlib import Path
import time
import urllib.request

PROFILES = {'base': (), 'core': ('lithium', 'ferrite-core')}


def prepare(root, profile):
    files = json.loads(Path(__file__).with_name('mods-26.3.json').read_text())
    for slug in PROFILES[profile]:
        mod = files[slug]
        cache = Path('build') / (slug + '-' + mod['sha512'][:16] + '.jar')
        if not cache.exists():
            request = urllib.request.Request(mod['url'], headers={'User-Agent': 'ATD-Together/0.1.5'})
            with urllib.request.urlopen(request, timeout=30) as reply:
                data = reply.read()
        else:
            data = cache.read_bytes()
        if hashlib.sha512(data).hexdigest() != mod['sha512']:
            raise ValueError('SHA-512 mismatch: ' + slug)
        cache.write_bytes(data)
        (root / 'mods' / (slug + '.jar')).write_bytes(data)
    props = root / 'server.properties'
    props.write_text(props.read_text().replace('view-distance=2', 'view-distance=8')
                     .replace('simulation-distance=2', 'simulation-distance=5')
                     + 'level-seed=42\n')
    (root / 'profile.txt').write_text(profile)


def measure(root, bot, cmd, wait, save):
    profile = (root / 'profile.txt').read_text()
    results = {}

    def sample(label, players, action=None):
        started = time.time()
        cmd('atdmeasure')
        if action:
            action()
        line = wait('TICK_RESULT ', 45).split('TICK_RESULT ')[1]
        print(profile, label, line, flush=True)
        stats = {k: float(v) for k, v in (part.split('=') for part in line.split())}
        assert stats['players'] == players and stats['mean'] > 0
        stats['start'] = started
        results[label] = stats
        (root / 'results.json').write_text(json.dumps(results, indent=2))

    cmd('gamerule minecraft:spawn_mobs false')
    cmd('time set noon')
    sample('idle', 0)
    bots = [bot(name) for name in ('FoxAlpha', 'FoxBeta', 'FoxGamma', 'FoxDelta', 'FoxSolo')]
    bots[0].cmd('create Foxes')
    for member in bots[1:4]:
        cmd('together admin add Foxes ' + member.name)
    assert len(save()['teams'][0]['members']) == 4
    time.sleep(8)
    sample('connected', 5)
    # Four enclosed pens above the same spawn area. Keep AI active.
    cmd('fill -44 199 -16 -20 201 8 minecraft:stone')
    cmd('tp @a -31.5 202 -3.5')
    for dx in (-11, 1):
        for dz in (-11, 1):
            cmd(f'execute at FoxAlpha run fill ~{dx} 200 ~{dz} ~{dx+9} 201 ~{dz+9} minecraft:air')
            for n in range(20):
                cmd(f'execute at FoxAlpha run summon cow ~{dx+1+n%5} 200 ~{dz+1+n//5} ' +
                    '{Tags:["bench"],PersistenceRequired:1b}')
    cmd('execute if entity @e[tag=bench]')
    wait('Test passed. Count: 80', 5)
    time.sleep(4)
    sample('cows', 5)

    def awards():
        for i in range(40):
            cmd(f'advancement grant {bots[i%4].name} only blazeandcave:probe/step{i}')

    def flush():
        time.sleep(3)
        save()

    sample('awards', 5, awards)
    sample('flush', 5, flush)
    team = save()['teams'][0]
    assert all(f'blazeandcave:probe/step{i}' in team['progress'] for i in range(40))
    print('PASS local benchmark', profile, root, flush=True)
