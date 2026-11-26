#!/usr/bin/env python3
"""Writes the built-in Overgeared compatibility data pack (common/src/main/resources/resourcepacks/overgeared/) and the
blueprint type names in the mod's lang files.

    python3 -I tools/gen_overgeared.py

Overgeared (MIT, github.com/phuccom000/Overgeared-1.20.1) takes the crafting of metal tools away from the crafting
table: they are forged on its smithing anvil, the anvil mini-game gives the result a quality. It does that by
overriding the vanilla recipes with the same id. This pack does the same with the weapons of this mod: every metal
melee and throwing weapon recipe becomes an `overgeared:forging` recipe with the same id, pattern and conditions.
The metal becomes Overgeared's heated ingot (iron, copper, steel, silver: heat it in a furnace, quench the result) or
stays a cold ingot like Overgeared's gold (the metals Overgeared cannot heat). Diamond weapons are made like
Overgeared's diamond tools: the steel weapon, a diamond and Overgeared's diamond upgrade template on a smithing table.
Netherite stays the vanilla smithing upgrade (both keep the quality). Wooden, stone and leather weapons, longbows,
heavy crossbows and ammunition keep their crafting recipes (Overgeared leaves the bow and the crossbow alone too).

The pack is only enabled with Overgeared installed (ModOvergeared on NeoForge, the Fabric entry point).
"""
import json
import os
import re
import shutil
import sys

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
RES = os.path.join(ROOT, 'common', 'src', 'main', 'resources')
RECIPES = os.path.join(RES, 'data', 'spartanweaponry', 'recipe')
PACK = os.path.join(RES, 'resourcepacks', 'overgeared')
LANG = os.path.join(RES, 'assets', 'spartanweaponry', 'lang')

# Weapon types forged on the anvil (also the blueprint types); the ranged ones stay at the crafting table
MELEE = ['dagger', 'parrying_dagger', 'longsword', 'katana', 'saber', 'rapier', 'greatsword', 'battle_hammer',
         'warhammer', 'spear', 'halberd', 'pike', 'lance', 'battleaxe', 'flanged_mace', 'glaive', 'quarterstaff',
         'scythe']
THROWING = ['throwing_knife', 'tomahawk', 'javelin', 'boomerang']
TYPES = MELEE + THROWING

# Metal ingredient (as in our recipes) → (forging ingredient, anvil tier, base hammering, needs quenching)
# Tiers and hammering as Overgeared's own tool heads: stone anvil, 3 hits for iron, copper and gold, iron anvil and
# 4 hits for steel. Harder modded metals (invar, nickel, platinum, constantan) are treated like steel.
HEATED = lambda item: {'item': item}
METALS = {
    'c:ingots/iron': (HEATED('overgeared:heated_iron_ingot'), 'stone', 3, True),
    'c:ingots/copper': (HEATED('overgeared:heated_copper_ingot'), 'stone', 3, True),
    'c:ingots/steel': (HEATED('overgeared:heated_steel_ingot'), 'iron', 4, True),
    'c:ingots/silver': (HEATED('overgeared:heated_silver_ingot'), 'stone', 3, True),
    'c:ingots/gold': ({'tag': 'c:ingots/gold'}, 'stone', 3, False),
    'c:ingots/tin': ({'tag': 'c:ingots/tin'}, 'stone', 3, False),
    'c:ingots/lead': ({'tag': 'c:ingots/lead'}, 'stone', 3, False),
    'c:ingots/bronze': ({'tag': 'c:ingots/bronze'}, 'stone', 3, False),
    'c:ingots/electrum': ({'tag': 'c:ingots/electrum'}, 'stone', 3, False),
    'spartanweaponry:ingots/aluminum': ({'tag': 'spartanweaponry:ingots/aluminum'}, 'stone', 3, False),
    'c:ingots/invar': ({'tag': 'c:ingots/invar'}, 'iron', 4, False),
    'c:ingots/nickel': ({'tag': 'c:ingots/nickel'}, 'iron', 4, False),
    'c:ingots/platinum': ({'tag': 'c:ingots/platinum'}, 'iron', 4, False),
    'c:ingots/constantan': ({'tag': 'c:ingots/constantan'}, 'iron', 4, False),
}

# Quality modifiers as Overgeared's weapon_attack_damage / weapon_attack_speed. Its "weapon" target is TieredItem or
# ProjectileWeaponItem; our swords are TieredItems, the throwing weapons are not, so they get these files.
QUALITY = {
    'attack_damage': ('minecraft:generic.attack_damage', [-1.0, 0.0, 1.5, 2.0, 3.0]),
    'attack_speed': ('minecraft:generic.attack_speed', [-0.5, 0.0, 0.25, 0.5, 1.0]),
}
QUALITIES = ['poor', 'well', 'expert', 'perfect', 'master']

LANGS = ['en_us', 'ru_ru', 'uk_ua', 'de_de', 'es_es', 'pt_br']


def load(path):
    with open(path, encoding='utf-8') as f:
        return json.load(f)


def save(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write('\n')


def hammering(base, ingots):
    """Overgeared's heads take 1-3 ingots and the base number of hits; bigger weapons take more."""
    return base + (0 if ingots <= 3 else 1 if ingots <= 5 else 2)


def forging(recipe, weapon_type):
    """The forging recipe for a metal crafting recipe, or None if the recipe has no metal from METALS."""
    metal_keys = [k for k, v in recipe['key'].items() if v.get('tag') in METALS]
    if len(metal_keys) != 1:
        return None
    mk = metal_keys[0]
    ingredient, tier, base, quench = METALS[recipe['key'][mk]['tag']]
    key = dict(recipe['key'])
    key[mk] = ingredient
    ingots = sum(row.count(mk) for row in recipe['pattern'])
    out = {'type': 'overgeared:forging'}
    for cond in ('neoforge:conditions', 'fabric:load_conditions'):
        if cond in recipe:
            out[cond] = recipe[cond]
    out.update({
        'category': 'tool_heads',
        'group': recipe.get('group', ''),
        'blueprint': [weapon_type],
        'tier': tier,
        'hammering': hammering(base, ingots),
        'has_quality': True,
        'has_polishing': True,
        'need_quenching': quench,
        'show_notification': True,
        'pattern': recipe['pattern'],
        'key': key,
        'result': recipe['result'],
    })
    return out


def diamond(recipe, weapon_type):
    """Diamond weapon: the steel one upgraded on a smithing table, like Overgeared's diamond tools."""
    out = {'type': 'minecraft:smithing_transform'}
    conds_neo = list(recipe.get('neoforge:conditions', []))
    conds_fab = list(recipe.get('fabric:load_conditions', []))
    # The steel weapon must exist (Overgeared adds steel, but the type can be disabled in our config)
    for c in conds_neo:
        if c.get('type') == 'spartanweaponry:type_disabled' and 'steel' not in c['disabled']:
            c['disabled'] = c['disabled'] + ['steel']
    for c in conds_fab:
        if c.get('condition') == 'spartanweaponry:type_disabled' and 'steel' not in c['disabled']:
            c['disabled'] = c['disabled'] + ['steel']
    if conds_neo:
        out['neoforge:conditions'] = conds_neo
    if conds_fab:
        out['fabric:load_conditions'] = conds_fab
    out.update({
        'template': {'item': 'overgeared:diamond_upgrade_smithing_template'},
        'base': {'item': 'spartanweaponry:steel_' + weapon_type},
        'addition': {'tag': 'c:gems/diamond'},
        'result': recipe['result'],
    })
    return out


def tooltype_name(lang, text):
    """'%s Longsword' / 'Півтораручний меч (%s)' / '%s-Langschwert' / 'Espada Larga de %s' → the bare weapon word."""
    name = text.replace('(%s)', '').replace('%s-', '').replace(' de %s', '').replace('%s', '').strip()
    return name[0].upper() + name[1:]


def main():
    if os.path.isdir(PACK):
        shutil.rmtree(PACK)
    data = os.path.join(PACK, 'data')
    count = {'forging': 0, 'diamond': 0}
    throwing_items = []
    for name in sorted(os.listdir(RECIPES)):
        m = re.fullmatch(r'([a-z]+)_(%s)\.json' % '|'.join(TYPES), name)
        if not m:
            continue
        material, weapon_type = m.groups()
        recipe = load(os.path.join(RECIPES, name))
        if weapon_type in THROWING:
            throwing_items.append(recipe['result']['id'])
        if recipe['type'] != 'minecraft:crafting_shaped':
            continue
        target = os.path.join(data, 'spartanweaponry', 'recipe', name)
        if material == 'diamond':
            save(target, diamond(recipe, weapon_type))
            count['diamond'] += 1
            continue
        out = forging(recipe, weapon_type)
        if out:
            save(target, out)
            count['forging'] += 1
    # Netherite weapons (smithing recipes, no crafting recipe of their own) are throwing items too
    for name in sorted(os.listdir(RECIPES)):
        m = re.fullmatch(r'netherite_(%s)_smithing\.json' % '|'.join(THROWING), name)
        if m:
            throwing_items.append(load(os.path.join(RECIPES, name))['result']['id'])

    for suffix, (attribute, amounts) in QUALITY.items():
        save(os.path.join(data, 'spartanweaponry', 'quality_attributes', 'throwing_weapon_' + suffix + '.json'), {
            'attribute': attribute,
            'targets': [{'type': 'item', 'id': i} for i in sorted(set(throwing_items))],
            'qualities': {q: {'operation': 'add', 'amount': a} for q, a in zip(QUALITIES, amounts)},
        })
    save(os.path.join(data, 'spartanweaponry', 'blueprint_tooltypes', 'weapons.json'), {'tooltypes': TYPES})
    save(os.path.join(PACK, 'pack.mcmeta'), {'pack': {
        'description': 'Spartan Weaponry: weapons forged on the Overgeared smithing anvil', 'pack_format': 48}})

    # Blueprint type names: tooltype.overgeared.<type>, the weapon word of our own translations
    for lang in LANGS:
        path = os.path.join(LANG, lang + '.json')
        table = load(path)
        table = {k: v for k, v in table.items() if not k.startswith('tooltype.overgeared.')}
        for t in TYPES:
            table['tooltype.overgeared.' + t] = tooltype_name(lang, table['item.spartanweaponry.custom_' + t])
        save(path, table)

    print('forging recipes: %(forging)d, diamond upgrades: %(diamond)d' % count,
          'throwing items with quality: %d' % len(set(throwing_items)))


if __name__ == '__main__':
    sys.exit(main())
