"""Read the local sample windows and JFR after server shutdown. No uploads."""
import os
from datetime import datetime
from collections import Counter
import json
from pathlib import Path
import re
import subprocess
import sys


def seconds(clock):
    h, m, s = clock.split(':')
    return int(h) * 3600 + int(m) * 60 + float(s)


def report(root):
    stats = json.loads((root / 'results.json').read_text())
    profile = (root / 'profile.txt').read_text().strip()
    log = (root / 'logs/latest.log').read_text(encoding='utf-8', errors='replace')
    phases = {'idle', 'connected', 'cows', 'awards', 'flush'}
    if profile.startswith('ai-'):
        phases = {f'cows_{n}_{i}' for n in (100, 300, 500) for i in range(2)}
        pursuit = json.loads((root / 'pursuit.json').read_text())
        if set(stats) != phases or any(v['players'] != 5 for v in stats.values()):
            raise ValueError(f'Incomplete AI benchmark in {root}')
        print(profile, 'pursuit near/far', pursuit['-32'], pursuit['28'])
        delayed = root / 'delayed.json'
        if delayed.exists():
            reached = json.loads(delayed.read_text())
            print(profile, 'delayed pursuit near/far', reached['-38'], reached['22'])
        for n in (100, 300, 500):
            windows = [stats[f'cows_{n}_{i}'] for i in range(2)]
            print(profile, n, 'mean', sum(w['mean'] for w in windows)/2,
                  'worst window p95', max(w['p95'] for w in windows),
                  'max', max(w['max'] for w in windows),
                  'ticks > 50ms', sum(w['over50'] for w in windows))
    elif set(stats) != phases or log.count('Team Foxes completed blazeandcave:probe/step') != 40:
        raise ValueError(f'Incomplete benchmark in {root}')
    jfr = str(Path(os.environ['JAVA_HOME']) / 'bin' / 'jfr') if 'JAVA_HOME' in os.environ else 'jfr'
    data = subprocess.check_output([jfr, 'print', '--events', 'jdk.ExecutionSample',
                                    '--stack-depth', '64', str(root / 'bench.jfr')],
                                   encoding='utf-8', errors='replace')
    events = []
    for event in data.split('jdk.ExecutionSample {'):
        if 'sampledThread = "Server thread"' not in event:
            continue
        clock = re.search(r'startTime = ([0-9:.]+)', event)
        frames = re.findall(r'^    ([^ (]+)\(', event, re.M)
        if clock and frames:
            events.append((seconds(clock[1]), frames))
    for phase, row in stats.items():
        start = seconds(datetime.fromtimestamp(row.pop('start')).strftime('%H:%M:%S.%f'))
        samples = [stack for ts, stack in events if 0.25 < (ts - start) % 86400 <= 9.75]
        together = sum(any('achievetodo.together.' in f for f in stack) for stack in samples)
        top = Counter(stack[0] for stack in samples).most_common(3)
        print(profile, phase, row, 'Together stacks', together, '/', len(samples), top)


if __name__ == '__main__':
    for folder in sys.argv[1:]:
        report(Path(folder))
