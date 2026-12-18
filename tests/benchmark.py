"""Local-only Minecraft 26.3 benchmark. Invoked by duo.py."""
import hashlib
import json
from pathlib import Path
import time
import urllib.request

CORE = ('lithium', 'ferrite-core')
PROFILES = {'base': (), 'core': CORE, 'ai-control': CORE,
            'ai-servercore': CORE + ('servercore',), 'ai-lazy': CORE + ('lazyai',),
            'ai-range': CORE + ('servercore',)}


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
    if profile == 'ai-range':
        config = root / 'config/servercore/config.yml'
        config.parent.mkdir(parents=True, exist_ok=True)
        config.write_text('activation-range:\n  enabled: true\n')
    (root / 'profile.txt').write_text(profile)


def measure(root, bot, cmd, wait, save, behavior_only=False):
    profile = (root / 'profile.txt').read_text()
    if behavior_only and not profile.startswith('ai-'):
        raise ValueError('--behavior-only requires an ai- profile')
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
    if not profile.startswith('ai-'):
        sample('idle', 0)
    bots = [bot(name) for name in ('FoxAlpha', 'FoxBeta', 'FoxGamma', 'FoxDelta', 'FoxSolo')]
    bots[0].cmd('create Foxes')
    for member in bots[1:4]:
        cmd('together admin add Foxes ' + member.name)
    assert len(save()['teams'][0]['members']) == 4
    if profile.startswith('ai-'):
        measure_ai(root, cmd, wait, None if behavior_only else sample)
        print('PASS AI benchmark', profile, root, flush=True)
        return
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


def measure_ai(root, cmd, wait, sample):
    # All pens fit within simulation distance 5. Keep players above the central pen.
    centers = [-32, -62, -2, -92, 28]
    cmd('fill -36 205 -4 -28 205 4 minecraft:stone')
    cmd('tp @a -31.5 206 0.5')
    cmd('gamerule minecraft:advance_time false')
    time.sleep(4)
    for x in centers:
        cmd(f'fill {x-11} 199 -11 {x+11} 202 11 minecraft:stone')
        cmd(f'fill {x-10} 200 -10 {x+10} 202 10 minecraft:air')
    cmd('scoreboard objectives add mobs dummy')

    def count(selector):
        cmd('execute store result score found mobs run execute if entity ' + selector)
        cmd('scoreboard players get found mobs')
        line = wait('found has ', 8)
        return int(line.split('found has ')[1].split()[0])

    if sample is None:
        cmd('time set midnight')
        delayed_pursuit(root, cmd, count)
        return
    previous = 0
    for total in (100, 300, 500):
        for i in range(previous, total // len(centers)):
            for center in centers:
                x = center - 9 + (i % 10)*2
                z = -9 + (i // 10)*2
                cmd(f'summon cow {x+0.5} 200 {z+0.5} ' +
                    '{Tags:["bench"],PersistenceRequired:1b}')
        previous = total // len(centers)
        time.sleep(4)
        assert count('@e[tag=bench]') == total
        for repeat in range(2):
            sample(f'cows_{total}_{repeat}', 5)
        assert count('@e[tag=bench]') == total

    pursuit(root, cmd, count)
    delayed_pursuit(root, cmd, count)


def pursuit(root, cmd, count):
    # Ten independent covered lanes. Test whether a zombie walks to a stationary villager.
    cmd('kill @e[tag=bench]')
    cmd('time set midnight')
    for center in (-32, 28):
        cmd(f'fill {center-1} 199 17 {center+15} 203 32 minecraft:stone')
        for i in range(5):
            x = center + 3*i
            cmd(f'fill {x} 200 18 {x+1} 202 31 minecraft:air')
            cmd(f'summon villager {x+0.5} 200 30.5 ' +
                '{Tags:["lure"],NoAI:1b,PersistenceRequired:1b}')
    # Invulnerable villagers cannot be targeted. Resistance prevents deaths without hiding them.
    cmd('effect give @e[tag=lure] minecraft:resistance 60 4 true')
    for i in range(5):
        for center in (-32, 28):
            cmd(f'summon zombie {center+3*i+0.5} 200 19.5 ' +
                '{Tags:["runner"],PersistenceRequired:1b,IsBaby:0b}')
    time.sleep(10)
    assert count('@e[tag=runner]') == 10 and count('@e[tag=lure]') == 10
    reached = {str(c): count(f'@e[tag=runner,x={c},y=200,z=28,dx=14,dy=2,dz=3]')
               for c in (-32, 28)}
    print('AI pursuit near/far', reached, flush=True)
    (root / 'pursuit.json').write_text(json.dumps(reached))


def delayed_pursuit(root, cmd, count):
    # Hold mobs behind a partition beyond ServerCore's new-entity grace period.
    cmd('kill @e[tag=runner]')
    cmd('kill @e[tag=lure]')
    for x in (-38, 22):
        cmd(f'fill {x-1} 199 1 {x+15} 203 16 minecraft:stone')
        for i in range(5):
            lane = x + 3*i
            cmd(f'fill {lane} 200 2 {lane+1} 202 15 minecraft:air')
            cmd(f'fill {lane} 200 5 {lane+1} 202 5 minecraft:stone')
            cmd(f'summon villager {lane+0.5} 200 14.5 ' +
                '{Tags:["bait"],NoAI:1b,PersistenceRequired:1b}')
    cmd('effect give @e[tag=bait] minecraft:resistance 90 4 true')
    for i in range(5):
        for x in (-38, 22):
            cmd(f'summon zombie {x+3*i+0.5} 200 3.5 ' +
                '{Tags:["chaser"],PersistenceRequired:1b,IsBaby:0b}')
    time.sleep(12)
    for i in range(5):
        for x in (-38, 22):
            lane = x + 3*i
            cmd(f'fill {lane} 200 5 {lane+1} 202 5 minecraft:air')
    time.sleep(10)
    assert count('@e[tag=chaser]') == 10 and count('@e[tag=bait]') == 10
    reached = {str(c): count(f'@e[tag=chaser,x={c},y=200,z=12,dx=14,dy=2,dz=3]')
               for c in (-38, 22)}
    print('AI delayed pursuit near/far', reached, flush=True)
    (root / 'delayed.json').write_text(json.dumps(reached))
