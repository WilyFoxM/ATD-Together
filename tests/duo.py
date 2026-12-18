"""Run from the repo root after building. Pass a prepared Fabric 26.3 server directory.
Add --menu to exercise menu packets, or omit it to use chat commands.
Use --bench base or --bench core for local profiling. AI profiles are described in the README.
Only launcher, dependencies, EULA, Fabric API and BACAP are copied into a fresh loopback world.
"""
import socket, struct, uuid, threading, subprocess, time, shutil, json, os, sys, queue, tempfile
from pathlib import Path
sys.stdout.reconfigure(encoding='utf-8')
src = Path(sys.argv[1] if len(sys.argv) > 1 else 'server').resolve()
root = Path(tempfile.mkdtemp(dir='build', prefix='duo-')).resolve()
print(root, flush=True)
for f in ['fabric-server-launch.jar', 'eula.txt', 'libraries', 'versions', '.fabric']:
    p = src / f
    if not p.exists() and f in ['libraries', 'versions', '.fabric']:
        continue
    if p.is_dir():
        shutil.copytree(p, root / f)
    else:
        shutil.copy(p, root)
(root / 'mods').mkdir()
for p in [*Path('build/libs').glob('*.jar'), *src.glob('mods/fabric-api*.jar')]:
    shutil.copy(p, root / 'mods')
# Build with gradlew build abilityProbeJar and pass --probe after the server directory.
bench = '--bench' in sys.argv[2:]
menu = '--menu' in sys.argv[2:]
route = '--route' in sys.argv[2:]
progression = '--progression' in sys.argv[2:] or route
probe = bench or (progression and not route) or '--probe' in sys.argv[2:]
if probe:
    shutil.copy('build/probe/ability-probe.jar', root / 'mods')
from datetime import datetime, timedelta, timezone
schedule = root / 'world/atd-together/event.properties'
schedule.parent.mkdir(parents=True)
moscow = datetime.now(timezone(timedelta(hours=3)))
def set_timer(start, end):
    schedule.write_text(f'start={start:%Y-%m-%d %H:%M}\nend={end:%Y-%m-%d %H:%M}\n')
set_timer(moscow - timedelta(minutes=5), moscow + timedelta(hours=48))
packs = root / 'world/datapacks'
packs.mkdir(parents=True)
shutil.copy(src / 'world/datapacks/bacap.zip', packs)
pack = packs / 'probe'

def put(path, obj):
    f = pack / path
    f.parent.mkdir(parents=True, exist_ok=True)
    f.write_text(json.dumps(obj) if not isinstance(obj, str) else obj)
if not route:
    put('pack.mcmeta', dict(pack=dict(min_format=[121, 0], max_format=[121, 0], description='probe')))
    # A reward-free tree lets one server command cross a milestone in a single tick.
    for i in range(730 if progression else 100):
        node = dict(display=dict(background='minecraft:block/stone', icon=dict(id='minecraft:stone'),
                    title='step', description='step', announce_to_chat=False),
                    criteria=dict(done=dict(trigger='minecraft:impossible')))
        if i:
            del node['display']['background']
            node['parent'] = 'blazeandcave:probe/step0'
        put(f'data/blazeandcave/advancement/probe/step{i}.json', node)
    for adv in ['duo', 'later', 'solo']:
        put('data/blazeandcave/advancement/probe/' + adv + '.json', dict(display=dict(background='minecraft:block/stone', icon=dict(id='minecraft:stone'), title=adv, description=adv, announce_to_chat=False), criteria={k: dict(trigger='minecraft:impossible') for k in ['a', 'b']}, rewards=dict(experience=7, function='probe:paid')))
    put('data/probe/function/paid.mcfunction', 'scoreboard players add @s probe 1\ngive @s minecraft:emerald 1\n')
with socket.socket() as sock:
    sock.bind(('127.0.0.1', 0))
    port = sock.getsockname()[1]
(root / 'server.properties').write_text(f'server-ip=127.0.0.1\nserver-port={port}\nwhite-list=false\nonline-mode=false\nenforce-secure-profile=false\nnetwork-compression-threshold=-1\nview-distance=2\nsimulation-distance=2\nachievetodo-configName=normal\nspawn-protection=0\npause-when-empty-seconds=-1\n')

if bench:
    from benchmark import prepare
    prepare(root, sys.argv[sys.argv.index('--bench') + 1])
if route:
    with (root / 'server.properties').open('a') as props:
        settings = dict(layers=[dict(block='minecraft:stone', height=128)],
                        biome='minecraft:plains', structure_overrides=[])
        props.write('level-type=minecraft:flat\nlevel-seed=42\ngenerator-settings=' + json.dumps(settings) + '\n')

def vi(x):
    return bytes([x]) if x < 128 else bytes([128 | x & 127]) + vi(x >> 7)

def st(s):
    return vi(len(s.encode())) + s.encode()

def read(f):
    n = i = 0
    while True:
        b = f.read(1)
        if not b:
            raise EOFError
        n |= (b[0] & 127) << i
        i += 7
        if b[0] < 128:
            return n

class Bot:

    def send(self, id, b=b''):
        data = vi(id) + b
        self.s.sendall(vi(len(data)) + data)

    def cmd(self, s):
        self.send(7, st('together ' + s))
        time.sleep(0.45)

    def menu(self, action='view', value='', ok=True, team_id=None):
        import io
        actions = 'view players create invite accept decline rename transfer kick leave'.split()
        self.sequence += 1
        self.send(22, st("achievetodo:team_request") + vi(self.sequence) + vi(actions.index(action))
                  + st(self.team_id if team_id is None else team_id) + st(value))
        f = io.BytesIO(self.views.get(timeout=5))
        def string():
            return f.read(read(f)).decode()
        def people():
            result = {}
            for _ in range(read(f)):
                player_id = str(uuid.UUID(bytes=f.read(16)))
                result[player_id] = (string(), bool(read(f)), bool(read(f)))
            return result
        assert read(f) == self.sequence
        success, message = bool(read(f)), string()
        assert success == ok, (action, message)
        self.team_id, self.team_name, self.members = string(), string(), people()
        self.invitation, self.inviter, self.token = string(), string(), string()
        self.candidates = people()
        assert not f.read()

    def close(self):
        self.s.shutdown(2)
        self.s.close()
        time.sleep(0.6)

    def __init__(self, name):
        self.name = name
        self.views = queue.Queue()
        self.sequence, self.team_id = 0, ''
        self.bars = []
        self.particles = 0
        self.tags = []
        self.lock_feedback = []
        self.feedback_complete = threading.Event()
        self.sneak_message = threading.Event()
        self.msg = []
        self.s = socket.create_connection(('127.0.0.1', port))
        self.f = self.s.makefile('rb')
        self.send(0, vi(777) + st('localhost') + struct.pack('>H', port) + vi(2))
        self.send(0, st(name) + uuid.uuid4().bytes)
        threading.Thread(target=self.loop, daemon=True).start()
        wait('joined the game')
        time.sleep(1)

    def loop(self):
        import io
        phase = 0  # Minecraft 26.3 protocol 777: login, configuration, play
        try:
            while True:
                f = io.BytesIO(self.f.read(read(self.f)))
                i = read(f)
                b = f.read()
                if phase == 0:
                    if i == 2:
                        self.send(3)
                        phase = 1
                    elif i == 4:
                        self.send(2, vi(read(io.BytesIO(b))) + b'\x00')
                    else:
                        print('login', i, b[:160])
                elif phase == 1:
                    if i == 5:
                        self.send(5, b)
                    elif i == 15:
                        self.send(7, b'\x00')
                    elif i == 3:
                        self.send(3)
                        phase = 2
                    elif i == 4:
                        self.send(4, b)
                    elif i == 2:
                        print('cfg disconnect', b[:300])
                else:
                    if b'achievetodo.ability.sneak.locked_message' in b and b'achievetodo.ability.left_to_unlock' in b:
                        self.sneak_message.set()
                    if probe and b'.locked_message' in b:
                        key = re.search(rb'achievetodo\.ability\.(\w+)\.locked_message', b)
                        if key:
                            self.lock_feedback.append((key[1], b'achievetodo.ability.left_to_unlock' in b,
                                                       b'achievetodo.ability.permanently_locked' in b))
                    if probe and b'atd_probe_complete' in b:
                        self.feedback_complete.set()
                    if menu and i == 24 and b.startswith(st('achievetodo:team_view')):
                        self.views.put(b[len(st('achievetodo:team_view')):])
                    if i == 9:
                        self.bars.append(b)
                    if i == 48:
                        self.particles += 1
                    if i == 45:
                        self.send(28, b)
                    elif i == 73:
                        pos = io.BytesIO(b)
                        tid = vi(read(pos))
                        off = pos.tell()
                        self.send(0, tid + b[off:off + 24] + b[off + 48:off + 56])
                        self.send(44)
                    elif i == 32:
                        print('disconnect', b[:220])
                    elif i in (24, 111, 124):
                        self.msg.append(b)
                    if i == 111:
                        self.tags.append(b)
        except (EOFError, OSError):
            pass

def wait(token, timeout=22):
    end = time.time() + timeout
    while time.time() < end:
        try:
            line = q.get(timeout=0.3)
        except queue.Empty:
            continue
        if token in line:
            return line
    raise RuntimeError(token)

def start():
    global p, q
    q = queue.Queue()
    java = str(Path(os.environ['JAVA_HOME']) / 'bin' / 'java') if 'JAVA_HOME' in os.environ else 'java'
    flags = ['-Xmx4G', '-XX:ActiveProcessorCount=5',
             '-XX:StartFlightRecording=filename=bench.jfr,settings=profile,dumponexit=true'] if bench else ['-Xmx2G']
    p = subprocess.Popen([java, *flags, '-jar', 'fabric-server-launch.jar', 'nogui'], cwd=root, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)

    def log():
        for line in p.stdout:
            line = line.decode('utf8', 'replace').strip()
            q.put(line)
            if any((x in line for x in ('ERROR', 'Exception', 'joined', 'lost connection', 'System chat', 'Done (', 'Loaded ', 'completed probe', 'FRAME ', 'WARN] [Fabric'))):
                print(line, flush=True)
    threading.Thread(target=log, daemon=True).start()
    wait('Done (', 120 if bench else 55)
    time.sleep(2)

def cmd(s):
    p.stdin.write((s + '\n').encode())
    p.stdin.flush()
    delay = 0.06 if route else 0.18
    if bench and 'summon cow' in s:
        delay = 0.02
    time.sleep(delay)

def stop():
    if p.poll() is None:
        cmd('stop')
        try:
            p.wait(12)
        except subprocess.TimeoutExpired:
            p.kill()
            p.wait()

def save():
    cmd('save-all flush')
    wait('Saved the game')
    return json.loads((root / 'world/atd-together/teams.json').read_text())

def progress(uid):
    return json.loads((root / f'world/players/advancements/{uid}.json').read_text())

def paid(name, count):
    cmd('scoreboard players get ' + name + ' probe')
    line = wait(' [probe]', 4)
    assert f'has {count} [probe]' in line, line

def grant(name, adv):
    cmd('advancement grant ' + name + ' only blazeandcave:probe/' + adv)

def check(where, adv, criteria):
    assert set(where.get('blazeandcave:probe/' + adv, {}).get('criteria', {})) == set(criteria), adv
try:
    import re
    start()
    if bench:
        from benchmark import measure
        measure(root, Bot, cmd, wait, save, '--behavior-only' in sys.argv[2:])
        sys.exit(0)
    a = Bot('FoxAlpha')
    b = Bot('FoxBeta')
    if progression:
        solo = Bot('FoxSolo')
        a.cmd('create Foxes')
        a.cmd('invite FoxBeta')
        token = re.findall(b'/together accept ([0-9a-f-]{36})', b''.join(b.msg))[-1].decode()
        b.cmd('accept ' + token)
        assert len(save()['teams'][0]['members']) == 2
        if route:
            from route import check_route
            check_route(root, cmd, save, progress)
            sys.exit(0)
        cmd('atdsteps')
        result = wait('PROGRESSION:', 95)
        print(result)
        assert 'PASS' in result, result
        from gates import audit
        audit(root)
        sys.exit(0)
    def contains_bar(bot, text):
        return any(text.encode() in msg for msg in bot.bars)
    for bot in (a, b):
        assert contains_bar(bot, '№1'), bot.bars
    a.cmd('timer hide')
    assert a.bars[-1][16] == 1 and not any(m[16] == 1 for m in b.bars)
    a.cmd('timer show')
    assert any(m[16] == 0 for m in a.bars[1:])
    print('PASS native bossbar and per-player hide/show')
    # Protocol 777: grounded movement followed by Shift while SNEAK is still locked.
    a.send(33, bytes([1]))
    a.send(43, bytes([32]))
    assert a.sneak_message.wait(4), "No locked-sneak feedback from dedicated server"
    a.send(43, bytes([0]))
    print("PASS dedicated server returned locked-sneak message")
    if probe:
        b.lock_feedback.clear()
        cmd('atdprobe')
        print(wait('PASS landmark checks'))
        result = wait('PASS ability checks')
        print(result)
        count = int(re.search(r'PASS ability checks (\d+)', result)[1])
        cmd('say atd_probe_complete')
        assert b.feedback_complete.wait(5), 'Missing packet barrier'
        progress_keys = {key for key, left, permanent in b.lock_feedback if left and not permanent}
        blocked = {key for key, left, permanent in b.lock_feedback if permanent and not left}
        assert len(progress_keys) == count and progress_keys == blocked, (len(progress_keys), progress_keys ^ blocked)
        assert len(b.lock_feedback) == 2 * count, 'Extra feedback for silent or unlocked abilities'
        print('PASS both lock messages received for', count, 'abilities')
    cmd('scoreboard objectives add probe dummy')
    cmd('scoreboard players set @a probe 0')
    cmd('experience set @a 0 levels')
    cmd('experience set @a 0 points')
    grant('FoxAlpha', 'duo a')
    grant('FoxBeta', 'solo a')
    if menu:
        a.menu('create', 'Bad1', ok=False)
        a.menu('create', 'Foxes')
        a.menu('players')
        assert len(a.candidates) == 1 and a.team_name == 'Foxes'
        target_id = next(iter(a.candidates))
        a.menu('invite', target_id)
        b.menu()
        assert b.invitation == 'Foxes' and b.inviter == 'FoxAlpha'
        previous_token = b.token
        a.menu('invite', target_id)
        b.menu('accept', previous_token, ok=False)
        assert not b.members and b.token and b.token != previous_token
        b.menu('decline', b.token)
        assert not b.token
    else:
        a.cmd('create Foxes')
    a.cmd('invite FoxBeta')
    token = re.findall(b'/together accept ([0-9a-f-]{36})', b''.join(b.msg))[-1].decode()
    b.cmd('decline ' + token)
    b.cmd('accept ' + token)
    assert len(save()['teams'][0]['members']) == 1
    a.cmd('invite FoxBeta')
    token = re.findall(b'/together accept ([0-9a-f-]{36})', b''.join(b.msg))[-1].decode()
    if menu:
        b.menu()
        assert b.token == token
        b.menu('accept', token)
        assert len(b.members) == 2 and not b.token
        b.menu('rename', 'Nope', ok=False)
        b.menu('leave', team_id=str(uuid.uuid4()), ok=False)
        print('PASS menu create, players, invite, decline, accept, permissions and stale team')
    else:
        b.cmd('accept ' + token)
    data = save()
    team = data['teams'][0]
    (alpha, beta) = team['members']
    check(progress(beta), 'solo', '')
    check(progress(beta), 'duo', 'a')
    b.cmd('rename Nope')
    b.cmd('admin disband Foxes')
    assert save()['teams'][0]['name'] == 'Foxes'
    grant('FoxBeta', 'duo b')
    grant('FoxAlpha', 'duo')
    save()
    for uid in [alpha, beta]:
        check(progress(uid), 'duo', 'ab')
    channel = st("achievetodo:together_hud")
    assert any(msg.startswith(channel + st("invite") + st("Foxes") + st("FoxAlpha")) for msg in b.msg)
    for bot in (a, b):
        assert any(msg.startswith(channel + st("join") + st("Foxes") + st("FoxBeta")) for msg in bot.msg)
        assert any(msg.startswith(channel + st("progress") + st("Foxes") + st("FoxBeta")) and b"duo" in msg for msg in bot.msg)
    for bot in (a, b):
        assert contains_bar(bot, '[Foxes]'), bot.bars
    print("PASS HUD invite, join and attributed achievement on both clients")
    paid('FoxAlpha', 0)
    paid('FoxBeta', 1)
    for (name, n) in [('FoxAlpha', 0), ('FoxBeta', 1)]:
        cmd('experience query ' + name + ' levels')
        assert f'has {n} experience levels' in wait('experience levels', 4)
        cmd('clear ' + name + ' emerald 0')
        wait('Found 1 matching' if n else 'No items were found', 4)
    print('PASS partial, replacement, invite, permissions, item, xp, function')
    cmd('advancement revoke FoxAlpha only blazeandcave:probe/duo b')
    save()
    for uid in (alpha, beta):
        check(progress(uid), 'duo', 'a')
    grant('FoxBeta', 'duo b')
    paid('FoxBeta', 1)
    if menu:
        a.menu('rename', 'Owls')
        a.menu('transfer', beta)
        assert a.members[beta] == ('FoxBeta', True, True)
        a.menu('kick', beta, ok=False)
    else:
        a.cmd('rename Owls')
        a.cmd('transfer FoxBeta')
    b.cmd('info')
    b.cmd('list')
    assert any(b'/together info Owls' in msg for msg in b.msg)
    assert any(b'FoxAlpha' in msg and b'FoxBeta' in msg and b'[Owls]' in msg for msg in b.msg)
    team = save()['teams'][0]
    assert team['name'] == 'Owls' and team['leader'] == beta
    assert any((b'[Owls]' in msg and b'<' in msg for msg in a.tags))
    milestone = channel + st('milestone') + st('Owls')
    def check_milestone(bot, expected):
        assert sum(m.startswith(milestone) for m in bot.msg) == expected
        assert sum('достигла рубежа'.encode() in m for m in bot.msg) == expected
    for bot in (a, b):
        assert any(m.startswith(channel + st('leader') + st('Owls') + st('FoxBeta')) for m in bot.msg)
    c = Bot('FoxGamma')
    d = Bot('FoxDelta')
    for bot in (c, d):
        cmd('together admin add Owls ' + bot.name)
    squad = (a, b, c, d)
    if menu:
        for bot in squad:
            bot.menu()
            assert len(bot.members) == 4 and bot.members[beta] == ('FoxBeta', True, True)
            assert all(member[2] for member in bot.members.values())
    before = [bot.particles for bot in squad]
    cmd('advancement grant FoxAlpha from blazeandcave:probe/step0')
    time.sleep(1)
    assert save()['teams'][0]['milestone'] == 100
    for bot, packets in zip(squad, before):
        check_milestone(bot, 1)
        assert bot.particles > packets, 'Missing unlock particles'
    cmd('advancement revoke FoxAlpha from blazeandcave:probe/step0')
    time.sleep(0.5)
    save()
    for bot in (c, d):
        cmd('together admin kick Owls ' + bot.name)
        bot.close()
    assert len(save()['teams'][0]['members']) == 2
    print('PASS four members, one milestone per client, one chat announcement and unlock particles')
    cmd('give FoxAlpha minecraft:smoker')
    time.sleep(0.7)
    save()
    for uid in (alpha, beta):
        assert progress(uid)['blazeandcave:mining/smokin_hot']['done']
    assert contains_bar(b, '[Owls]')
    b.cmd('timer hide')
    b.close()
    wait('FoxBeta lost connection', 5)
    grant('FoxAlpha', 'later')
    paid('FoxAlpha', 1)
    stop()
    start()
    a = Bot('FoxAlpha')
    b = Bot('FoxBeta')
    data = save()
    assert contains_bar(a, '[Owls]') and not b.bars, (a.bars,b.bars)
    b.cmd('timer')
    assert contains_bar(b, '[Owls]')
    print('PASS timer preference and leader survived restart')
    for bot in (a, b):
        initial = next(msg for msg in bot.msg if msg.startswith(channel + st("progress")))
        assert initial.startswith(channel + st("progress") + st("Owls") + st(""))
        assert initial[-2] == 0 and initial[-1] >= 3, initial
    cmd('advancement grant FoxAlpha from blazeandcave:probe/step0')
    time.sleep(1)
    save()
    for bot in (a, b):
        check_milestone(bot, 0)
    print("PASS HUD restored and no repeated milestone after revoke, restart and re-grant")
    for uid in [alpha, beta]:
        check(progress(uid), 'duo', 'ab')
        check(progress(uid), 'later', 'ab')
    paid('FoxBeta', 1)
    paid('FoxAlpha', 1)
    print('PASS rename, transfer, tags, BACAP smoker, offline, restart')
    cmd('together admin rename Owls Bears')
    cmd('together admin transfer Bears FoxAlpha')
    assert save()['teams'][0]['leader'] == alpha
    b.close()
    wait('FoxBeta lost connection', 5)
    if menu:
        a.menu()
        assert a.members[beta] == ('FoxBeta', False, False)
        a.menu('kick', beta)
        assert beta not in a.members
    else:
        a.cmd('kick FoxBeta')
    data = save()
    assert any(m.startswith(channel + st('kick') + st('Bears') + st('FoxBeta')) for m in a.msg)
    assert beta in data['pending_reset'] and beta in data['cooldowns']
    b = Bot('FoxBeta')
    b.cmd('create New')
    data = save()
    assert len(data['teams']) == 1 and (not data['pending_reset'])
    check(progress(beta), 'duo', '')
    check(progress(alpha), 'duo', 'ab')
    grant('FoxBeta', 'duo')
    paid('FoxBeta', 1)
    cmd('together admin disband Bears')
    assert not save()['teams']
    check(progress(alpha), 'later', '')
    print('PASS offline kick, cooldown, reset, no duplicate, disband')
    stop()
    path = root / 'world/atd-together/teams.json'
    data = json.loads(path.read_text())
    # Advance only the test world's cooldowns while the server is stopped.
    data['cooldowns'] = {alpha: 1, beta: 1}
    path.write_text(json.dumps(data))
    start()
    a = Bot('FoxAlpha')
    b = Bot('FoxBeta')
    a.cmd('create Atlas')
    cmd('together admin add Atlas FoxBeta')
    assert save()['teams'][0]['members'] == [alpha, beta]
    if menu:
        a.menu()
        a.menu('leave')
        assert not a.members and not a.team_id
        print('PASS menu rename, transfer, offline kick, leave and succession')
    else:
        a.cmd('leave')
    team = save()['teams'][0]
    assert team['leader'] == beta and team['members'] == [beta]
    for kind, actor in [('leave', 'FoxAlpha'), ('leader', 'FoxBeta')]:
        assert any(m.startswith(channel + st(kind) + st('Atlas') + st(actor)) for m in b.msg)
    cmd('together admin kick Atlas FoxBeta')
    assert not save()['teams']
    print('PASS admin add, leader leave, succession, admin kick, last member cleanup')
    set_timer(moscow + timedelta(hours=2), moscow + timedelta(days=2))
    cmd('together admin reloadtimer')
    assert contains_bar(a, 'Старт')
    set_timer(moscow - timedelta(hours=3), moscow - timedelta(hours=2))
    cmd('together admin reloadtimer')
    assert a.bars[-1][16] == b.bars[-1][16] == 1
    print('PASS schedule reload, pre-start countdown, expired event hidden')
finally:
    stop()
