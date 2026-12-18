"""Controlled trigger fixtures. Never grant advancements or modify the score."""
import json
import time
import zipfile


def check_route(root, cmd, save, progress):
    with zipfile.ZipFile(root / 'world/datapacks/bacap.zip') as archive:
        ids = {p.split('/')[1] + ':' + p.split('/advancement/')[1][:-5]
               for p in archive.namelist() if '/advancement/' in p and '/technical/' not in p
               and p.endswith('.json') and 'display' in json.loads(archive.read(p).decode('utf-8-sig'))}
    team = save()['teams'][0]['members']
    players = {p.stem for p in (root / 'world/players/advancements').glob('*.json')}
    solo, = players - set(team)
    previous = set()

    def checkpoint(threshold):
        time.sleep(1.3)
        save()
        scores = [{k for k, v in progress(uid).items() if k in ids and v.get('done')}
                  for uid in [solo, *team]]
        nonlocal previous
        shared = set.intersection(*scores)
        print('ROUTE', threshold, [len(s) for s in scores], sorted(shared - previous), flush=True)
        assert scores[1] == scores[2] and previous <= shared and len(shared) >= threshold
        previous = shared

    # Separate the actors so drops cannot cross between the solo run and the team.
    for i, name in enumerate(['FoxSolo', 'FoxAlpha', 'FoxBeta']):
        cmd(f'tp {name} {i*12} 64 0')
    cmd('gamerule minecraft:spawn_mobs false')
    cmd('time set midnight')
    cmd('tag FoxSolo add actor')
    cmd('tag FoxAlpha add actor')

    def kills(names):
        for mob in names.split():
            cmd('execute at @a[tag=actor] run summon ' + mob + ' ~ ~ ~1 {NoAI:1b,Health:0.1f,Size:0,Tags:["fixture"]}')
            cmd('execute as @a[tag=actor] at @s run damage @e[tag=fixture,limit=1,sort=nearest,distance=..3] 1 minecraft:player_attack by @s')
            cmd('kill @e[tag=fixture]')

    def items(names):
        # Reproduce loot and crafting outputs, independent of drop rates.
        for item in names.split():
            cmd('give @a[tag=actor] ' + item.replace('*', ' '))

    kills('pig')
    checkpoint(4)
    kills('sheep zombie skeleton spider creeper')
    checkpoint(10)
    cmd('tag FoxAlpha remove actor')
    cmd('tag FoxBeta add actor')
    kills('tropical_fish goat drowned husk stray bogged slime zombie_villager witch enderman polar_bear glow_squid turtle')
    items('leather feather egg ink_sac rabbit_foot goat_horn turtle_scute redstone iron_ingot copper_ingot trident rotten_flesh*64 bone*64 slime_ball*64')
    checkpoint(32)
    cmd('clear @a')
    items('oak_log crafting_table oak_wood sand clay_ball bamboo sea_pickle open_eyeblossom cactus cocoa_beans kelp pumpkin sugar_cane red_mushroom brown_mushroom flint rooted_dirt azalea')
    checkpoint(50)
    cmd('clear @a')
    items('wooden_sword wooden_hoe wooden_pickaxe oak_slab oak_stairs oak_door loom item_frame bread bundle oak_boat bow fishing_rod black_banner white_bed painting shield leather_horse_armor ladder chest barrel')
    items('wooden_spear fletching_table cartography_table map note_block tnt firework_rocket crossbow')
    checkpoint(71)
    cmd('clear @a')
    items('cobblestone stone_pickaxe furnace grindstone coal pointed_dripstone')
    items('lever dropper dispenser piston sticky_piston crafter hopper composter rail')
    items('iron_pickaxe iron_bars iron_chain iron_nugget smithing_table compass brush bucket')
    items('heavy_weighted_pressure_plate hopper_minecart chest_minecart tnt_minecart detector_rail')
    items('smoker copper_pickaxe')
    cmd('clear @a')
    items('gunpowder*64 string*64 porkchop*64 ink_sac*64 white_wool*64')
    items('ender_pearl*16 slime_block*64 flint*64 coal*64 coal_block*64 melon*64')
    checkpoint(104)
    cmd('clear @a')
    items('stone smooth_stone stonecutter armor_stand bricks glass blast_furnace chiseled_sandstone chiseled_red_sandstone')
    items('flower_pot decorated_pot white_glazed_terracotta glass_bottle clock gold_ingot')
    items('light_weighted_pressure_plate powered_rail golden_apple golden_helmet')
    checkpoint(116)
    cmd('clear @a')
    items('lapis_lazuli calcite amethyst_shard bone_block*64')
    items('raw_iron*64 iron_block*64 copper_block*64 raw_copper*64 lapis_block*64')
    items('hay_block*64 dried_kelp_block*64 phantom_membrane*64 redstone_block*64')
    # Diamonds from buried treasure (110) and shipwreck maps, no iron pick usage.
    items('diamond diamond_pickaxe diamond_sword enchanted_golden_apple')
    items('zombie_head skeleton_skull creeper_head')
    checkpoint(140)
    print('PASS BACAP checkpoints through iron tools')
