"""Screen for direct ATD dependencies in the BACAP pack actually loaded by Fabric.

This is a partial model. It does not infer crafting, mob drops, seed accessibility,
or the contents of datapack functions. A candidate is not proof of reachability.
"""
import json
import zipfile
from pathlib import Path

TRIGGERS = {
    'slept_in_bed': 'SLEEP', 'fishing_rod_hooked': 'USE_FISHING_ROD',
    'shot_crossbow': 'SHOOT_CROSSBOW', 'enchanted_item': 'OPEN_ENCHANTING_TABLE',
    'brewed_potion': 'OPEN_BREWING_STAND', 'nether_travel': 'ENTER_NETHER',
    'used_ender_eye': 'USE_ENDER_EYE', 'avoid_vibration': 'SNEAK',
}
MOVEMENT = {'jump': 'JUMP', 'sprint_one_cm': 'SPRINT', 'swim_one_cm': 'SWIM',
            'crouch_one_cm': 'SNEAK', 'boat_one_cm': 'GET_INTO_BOAT',
            'minecart_one_cm': 'GET_INTO_MINECART', 'aviate_one_cm': 'EQUIP_ELYTRA'}


def names(values):
    if isinstance(values, str):
        values = [values]
    return [v.removeprefix('minecraft:') for v in values if isinstance(v, str)]


def gate(criterion, levels):
    trigger = criterion['trigger'].removeprefix('minecraft:')
    c = criterion.get('conditions', {})
    if trigger == 'impossible':
        return float('inf')  # exclude command grants from this model
    if trigger in TRIGGERS:
        return levels[TRIGGERS[trigger]]
    if trigger == 'changed_dimension':
        return max((levels.get({'the_nether': 'ENTER_NETHER', 'the_end': 'ENTER_END'}.get(d), 0)
                    for d in names([c.get('from'), c.get('to')])), default=0)
    if trigger == 'consume_item':
        foods = names(c.get('item', {}).get('items', []))
        return min((levels.get('EAT_' + ('HONEY' if f == 'honey_bottle' else f.upper()), 0)
                    for f in foods), default=0)
    if trigger == 'player_generates_container_loot':
        # Walking into a structure is allowed. Using its chest is a separate action.
        def chest(path):
            kind = path.removeprefix('chests/').upper()
            aliases = {'SIMPLE_DUNGEON': 'MONSTER_ROOM', 'NETHER_BRIDGE': 'FORTRESS',
                       'ABANDONED_MINESHAFT': 'MINESHAFT', 'ELDER_GUARDIAN': 'MONUMENT',
                       'WOODLAND_MANSION': 'MANSION', 'BASTION': 'BASTION_REMNANT',
                       'UNDERWATER_RUIN': 'OCEAN_RUIN'}
            for key, value in aliases.items():
                if kind.startswith(key):
                    kind = value
                    break
            return max([levels['OPEN_CHEST']] + [v for k, v in levels.items()
                       if k.startswith('INTERACT_INSIDE_') and kind.startswith(k.removeprefix('INTERACT_INSIDE_'))])
        return min(map(chest, names(c.get('loot_tables', []))), default=0)
    if trigger == 'location':
        player = c.get('player', {})
        if isinstance(player, dict):
            stats = player.get('predicate', {}).get('minecraft:type_specific/player', {}).get('stats', [])
            return max((levels.get(MOVEMENT.get(s['stat'].removeprefix('minecraft:')), 0)
                        for s in stats if isinstance(s.get('stat'), str)), default=0)
    if trigger == 'started_riding':
        vehicle = c.get('player', {})
        if isinstance(vehicle, dict):
            kind = vehicle.get('predicate', {}).get('vehicle', {}).get('entity_type', '')
            if isinstance(kind, str):
                if 'boat' in kind:
                    return levels['GET_INTO_BOAT']
                if 'minecart' in kind:
                    return levels['GET_INTO_MINECART']
    return 0


def required(adv, levels):
    costs = {key: gate(c, levels) for key, c in adv['criteria'].items()}
    # Each requirements row is OR. All rows must succeed. Parent is only a display link.
    rows = adv.get('requirements', [[key] for key in costs])
    return max(min(costs[key] for key in row) for row in rows)


def filtered_cost(path, adv, levels, direct):
    # Sensitivity check: postpone entire chapters, even if some individual entries
    # (e.g. visiting a biome or picking up an item) are available earlier.
    chapter = path.split('/')[0]
    if chapter in {'challenges', 'statistics', 'bacap', 'enchanting', 'potion'} or len(adv['criteria']) > 5:
        return float('inf')
    text = json.dumps(adv['criteria'])
    gates = [direct]
    if chapter == 'nether' or any(t in text for t in ('the_nether', 'nether_', 'blaze_rod', 'ghast')):
        gates.append(levels['INTERACT_INSIDE_BASTION_REMNANT'])
    if chapter == 'end' or any(t in text for t in ('the_end', 'ender_dragon', 'shulker', 'elytra', 'chorus')):
        gates.append(levels['TELEPORT_OUTER_ISLANDS'])
    for name, value in levels.items():
        if name.startswith('INTERACT_INSIDE_') and name.removeprefix("INTERACT_INSIDE_").lower() in text:
            gates.append(value)
    return max(gates)


def audit(root):
    levels = {name: int(n) for n, name in
              (s.split() for s in (root / 'thresholds.txt').read_text().splitlines())}
    costs, filtered = {}, {}
    with zipfile.ZipFile(root / 'world/datapacks/bacap.zip') as archive:
        for key in (root / 'synced.txt').read_text().splitlines():
            namespace, path = key.split(':')
            raw = archive.read(f'data/{namespace}/advancement/{path}.json')
            adv = json.loads(raw.decode('utf-8-sig'))
            costs[key] = required(adv, levels)
            filtered[key] = filtered_cost(path, adv, levels, costs[key])
    assert costs['minecraft:nether/root'] == levels['ENTER_NETHER']
    assert costs['minecraft:end/root'] == levels['ENTER_END']
    assert costs['blazeandcave:animal/sushi'] == levels['EAT_COD']
    assert costs['minecraft:adventure/root'] == 0
    assert costs['blazeandcave:animal/bacon'] == 0
    print('BACAP', len(costs), 'direct gates', sum(0 < c < float('inf') for c in costs.values()),
          'excluded', list(costs.values()).count(float('inf')))
    rows = ['points,ability,candidates_before_unlock,filtered_candidates']
    for name, n in levels.items():
        available = sum(c < n for c in costs.values())
        strict = sum(c < n for c in filtered.values())
        rows.append(f'{n},{name},{available},{strict}')
        if strict < n:
            print('Review filtered scenario', name, n, strict)
        if available < n:
            raise AssertionError(f'Investigate {name} at {n}, only {available} candidates in model')
    (root / 'gates.csv').write_text(chr(10).join(rows) + chr(10))


if __name__ == '__main__':
    import sys
    audit(Path(sys.argv[1]))
