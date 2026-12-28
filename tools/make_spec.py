"""Builds docs/SPEC.md and docs/CHARACTERS.md from data/*.json, so the documents always match the data. Run: python tools/make_spec.py"""
import json, os
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
D = lambda n: json.load(open(os.path.join(R, 'data', n), encoding='utf-8'))
camp, weap, ups, cars, lo, tr, strip, rules, ch = (D(n + '.json') for n in ('campaign', 'weapons', 'upgrades', 'cars', 'loadouts', 'tracks', 'strip', 'rules', 'characters'))
talk = D('dialogue.json')
RN = {r['id']: r['name'] for r in ch['rivals']}; ALL = {c['id']: c for c in ch['cars']}; CN = {k: ALL[k]['suggested_name'] for k in ('car_truck', 'car_muscle')}; LN = ch['layouts']; T = ch['tiers']
MODE = {'race': 'Race', 'battle': 'Battle', 'battle_race': 'Battle Race'}
WEAPON = {'short_range': 'a short-range weapon', 'medium_range': 'a medium-range weapon', 'long_range': 'a long-range weapon', 'area': 'an area weapon'}
UNIT = {'race': 'laps', 'battle_race': 'laps', 'battle': 'knockouts'}
def iname(i):
    k = 'starter' if i['starter'] and i['bay'] == 'attack' else 'starter_gadget' if i['starter'] else i['kind']
    return ch['weapons'][i['car']][k][0]
IT = {i['id']: i for i in weap['items']}
def goal(g):
    s = f"Win a {MODE[g['win']]}"
    if g['you_drive']: s += f" driving {CN[g['you_drive']]}"
    if g['rival_drives']: s += f" while the rival drives {CN[g['rival_drives']]}"
    if g['weapon']: s += f" using {WEAPON[g['weapon']]}"
    if g['track']: s += f" on {LN[g['track']]}"
    if g['under_s']: s += f" in under {g['under_s']} s"
    return s
o = []; w = o.append
def table(head, rows):
    w('| ' + ' | '.join(head) + ' |'); w('|' + '---|' * len(head)); [w('| ' + ' | '.join('' if c is None else str(c) for c in r) + ' |') for r in rows]; w('')

w('# Crashborn: game spec\n')
w('Built by `tools/make_spec.py` from the files in `data/`. Edit the data, not this page. The names were approved on 26 December 2026 (see [CHARACTERS.md](CHARACTERS.md)).\n')
w('## Where values come from\n'); table(['Label', 'Meaning'], [(f'`{k}`', v) for k, v in camp['labels'].items()])
w('## Still open\n')
for s in ['**How a rival picks from its loadout** when a car lacks an item or level, and in what order it fills upgrade slots: my estimate.',
          '**What prize boxes give your two cars, and when**: the boxes in the old app hold items only for other cars, so your two cars earned upgrades with coins. Here a box opens the first time you win a match and gives one item of the kind and level shown, or a lower level, that the car you raced can use. If it has them all, it gives 500 coins.',
          '**The order in the workshop**: that level 2 of something needs level 1 first is my estimate. So is one level and one set of parts for each car model, shared by practice and real cars.',
          '**How the scan reads a track**: on 26 December 2026 the wheels of four real cars counted 34 cm on piece 34 and 22 cm on piece 33, and differed by 4 cm or more on 113 of 115 curves and by 2 cm or less on 178 of 180 straights (`observed`). That these pieces are driven from 34 to 33 is `observed` too: two scans that way round, and one the other way that you called the wrong way.',
          '**How many cars**: at most four in a race, one for each lane, and at most six connected: my estimate. The others sit out until you give them a seat in the Garage.',
          '**How close the three fastest kinds of rival get to the top speed** (88, 97 and 100 %): estimated. The two slow kinds have their own speed in the old app.',
          '**When a rival uses a boost, brakes or turns round**: the old app has no timing for these, so it is mine.',
          '**Rage moves of the big trucks**: left out. Their rules are not in the data I could read, and the campaign does not use big trucks.',
          '**Turning round on the track** (one gadget, only on some models you may buy later): the command follows the published car protocol, but no real car has been asked to do it yet.',
          '**Does a strip hit count as a knockout in Battle?** The old app gives it knockout damage, so I assume yes.',
          '**How each weapon and gadget looks and feels in play**: the numbers are known, but timing against real cars is not tested.',
          '**One goal contradicted itself in the old app** (match 5, goal 2): its text said short range but its rule checked for medium range. I follow the rule.']: w('- ' + s)
w('\n## Modes\n'); table(['Mode', 'You win by', 'Weapons'], [('Race', 'Laps', 'No'), ('Battle Race', 'Laps', 'Yes'), ('Battle', 'Knockouts', 'Yes')])
w('The old app also had Hold the Lead and Time Trial. Their settings are in `data/rules.json`; the campaign does not use them.\n')
w('## Campaign: 9 rivals, 3 tiers, 3 goals each (81 goals)\n')
w('Each goal earns one star. A match opens when you have the total number of stars shown. All `extracted`.\n')
for ti in (1, 2, 3):
    w(f'### {T[str(ti)]}\n'); rows = []
    for m in [m for m in camp['matches'] if m['tier'] == ti]:
        gs = [g for g in camp['goals'] if g['match'] == m['match']]
        rows.append((m['match'], RN[m['rival']], MODE[m['mode']], f"{m['score_to_win']} {UNIT[m['mode']]}", m['car_level'], m['chapter'], m['unlock_total_stars'],
                     *(goal(g) + f" ({g['coins']})" for g in gs)))
    table(['#', 'Rival', 'Mode', 'First to', 'Car level', 'Chapter', 'Opens at stars', 'Goal 1 (coins)', 'Goal 2 (coins)', 'Goal 3 (coins)'], rows)
w('## How each rival behaves (`extracted`)\n')
table(['#', 'Rival', 'Loadout', 'Aggression', 'Speed', 'Dodging', 'Driving skill', 'Weapon style', 'Gadget style', 'Strip style', 'Prize box'],
      [(m['match'], RN[m['rival']], m['loadout'][8:], *(m['traits'][k] for k in ('aggressive', 'speedy', 'evasive', 'skilled')), m['weapon_style'], m['gadget_style'], m['strip_style'], m['prize_box']) for m in camp['matches']])
w('What each trait word means in numbers is in `data/rules.json` under `rival_traits`.\n')
w('### Timing of weapons and gadgets (`extracted`)\n'); w('Seconds between two uses, and in brackets how much further than its real reach the rival thinks the weapon goes: above 1 it wastes shots.\n')
kinds = ['short_range', 'medium_range', 'long_range', 'long_range_charged', 'area', 'mine', 'tractor', 'shield', 'scrambler']
sec = lambda s: f"{s['pause_s']:g}" + (f" ± {s['pause_varies_s']:g}" if s['pause_varies_s'] else '') + (f" ({s['aim_scale']:g})" if s['aim_scale'] != 1 else '')
table(['Style', *(k.replace('_', ' ') for k in kinds)], [(n, *(sec(st[k]) for k in kinds)) for n, st in rules['item_styles'].items()])
w('### The strip (`extracted`)\n'); table(['Style', 'Goes for it, per 10 s', 'Keeps away, per 10 s', 'Crosses on purpose beside you'], [(n, f"{x['go_for_it']:.0%}", f"{x['keep_away']:.0%}", 'yes' if x['times_it'] else 'no') for n, x in rules['strip_styles'].items()])
w('## Rival loadouts on your two cars (`estimated` fit of `extracted` priority lists)\n')
f = lambda ids: ', '.join(f"{iname(IT[i])} {IT[i]['level']}" for i in ids)
table(['Loadout', 'Car', 'Weapons, best first', 'Gadgets, best first', 'Upgrades the car has, first to last'],
      [(l['id'][8:], CN[c], f(l['by_car'][c]['attack']), f(l['by_car'][c]['support']), ', '.join(u.replace(c[4:] + '_', '').replace('_', ' ') for u in l['by_car'][c]['upgrades'])) for l in lo['loadouts'] for c in CN])
w('`data/loadouts.json` has the same for all 16 normal car models, so a rival is ready for any car you add.\n')
w('## Weapons and gadgets (`extracted`)\n')
w('Energy is both health and ammunition: 10 to start, refilling at 1.5 per second. Reach is in metres.\n')
def dmg(i):
    p = []
    if 'damage_per_target' in i: p.append(f"{i['damage_per_target']} per hit")
    if 'damage_per_target_per_s' in i: p.append(f"{i['damage_per_target_per_s']} per s")
    if 'damage_per_target_per_second_charged' in i: p.append(f"{i['damage_per_target_per_second_charged']} per s charged")
    if 'splash_damage_per_target' in i: p.append(f"{i['splash_damage_per_target']} to cars nearby")
    if 'boost_speed_addition' in i: p.append(f"+{i['boost_speed_addition']} m/s")
    if i.get('shield_reflected_damage_percent'): p.append(f"reflects {i['shield_reflected_damage_percent']:.0%}")
    if 'disables' in i: p.append(f"slows for {i['disables']['disabled_duration_s']} s")
    if i.get('scramble_time'): p.append(f"scrambles for {i['scramble_time']} s")
    return ', '.join(p)
def cost(i):
    p = [f"{i['base_energy_cost']} per use"] if i.get('base_energy_cost') else []
    p += [f"{i[k]} per s" for k in ('energy_use_per_s', 'energy_use_in_charge_mode_per_s') if i.get(k)]
    return ', '.join(p)
reach = lambda t: t.get('length') or t.get('radius') or t.get('max_distance')
table(['Car', 'Name', 'Kind', 'Level', 'Effect', 'Energy', 'Reach', 'Coins'], [(CN[i['car']], iname(i), ('starter ' if i['starter'] else '') + i['kind'].replace('_', ' '), i['level'], dmg(i), cost(i), reach(i.get('targeter', {})), i['cost']) for i in weap['items'] if i['car'] in CN])
w('Weapons for the other car models are in `data/weapons.json`.\n')
w('## Upgrades (`extracted`)\n')
table(['Car', 'Upgrade', 'Level', 'Change', 'Slots', 'Coins', 'Worked in old app'], [(CN[u['car']], u['stat'].replace('_', ' '), u['level'], f"{u['value']:+g}{'%' if u['how'] == 'percent' else ''}", u['slots'], u['cost'], 'yes' if u['worked_in_old_app'] else 'no') for u in ups['upgrades'] if u['car'] in CN])
w('Upgrades for the other car models are in `data/upgrades.json`.\n')
w('## Cars\n'); w('Every model has its own picture and is recognised over Bluetooth ([how](CARS.md)). Names are suggestions you can change.\n')
w('### Your two cars (`extracted`)\n'); s = cars['shared']
table(['Car', 'Model byte', 'Default weapon', 'Default gadget', 'Weapon slots', 'Gadget slots'], [(CN[c['id']], c['model_byte'], iname(IT[c['default_weapon']]), iname(IT[c['default_gadget']]), f"{c['slots']['attack']['start']} to {c['slots']['attack']['max']}", f"{c['slots']['support']['start']} to {c['slots']['support']['max']}") for c in cars['cars'] if c['id'] in CN])
w(f"Knocked out for {s['knocked_out_s']} s. Upgrade slots: {s['upgrade_slots_at_start']}, plus {s['extra_upgrade_slots_per_level']} per car level. All normal cars have the same speed and energy; they differ in weapons, upgrades and size.\n")
w('### Models you can add later (`extracted`)\n')
nk = lambda c, b: ', '.join(sorted({i['kind'].replace('_', ' ') for i in weap['items'] if i['car'] == c['item_set'] and i['bay'] == b and not i['starter']}))
table(['Model byte', 'Type', 'Length x width (mm)', 'Weapons', 'Gadgets', 'In campaign'], [(c['model_byte'], c['class'].replace('_', ' '), f"{c['dimensions_m']['length'] * 1000:.0f} x {c['dimensions_m']['width'] * 1000:.0f}", nk(c, 'attack'), nk(c, 'support'), 'yes' if c['in_campaign'] else 'not yet') for c in sorted(cars['cars'], key=lambda c: c['model_byte']) if c['id'] not in CN])
w('### Top speed by tier (m/s, `extracted`)\n'); table(['Mode', *T.values()], [(MODE[k], *(rules['speeds'][k][f'tier_{t}']['top_speed_mps'] for t in (1, 2, 3))) for k in MODE])
w('## Coins for a match against one rival (`extracted`)\n'); c = rules['match_coins_one_opponent']
table(['Car level', 'Win', 'Lose'], [(a['up_to_car_level'] if a['up_to_car_level'] < 255 else '21+', f"{a['min']} to {a['max']}", f"{b['min']} to {b['max']}") for a, b in zip(c['win'], c['lose'])])
w('## Experience and car levels (`extracted`)\n'); w('A car starts at level 0 with one place for upgrades. Each level adds one.\n'); c = rules['match_xp_one_opponent']; need = cars['xp_for_level']
table(['Car level', 'Points for a win', 'Points for a loss', 'Points in all for the next level'], [(a['up_to_car_level'], f"{a['min']} to {a['max']}", f"{b['min']} to {b['max']}", need.get(str(a['up_to_car_level'] + 1))) for a, b in zip(c['win'], c['lose']) if a['up_to_car_level'] <= 20])
w(f"## The speed strip: {ch['strip']['name']}\n"); z = strip['strip']
table(['Rule', 'Value', 'Label'], [('What it does', z['effect'], z['label']), ('Changes the crossing car\'s speed', 'No', z['label']), ('Reach', f"{z['reach']['length_m']} m long, {z['reach']['half_width_m']} m to each side", z['label']), ('Cooldown', f"{z['cooldown_s']} s", z['label']),
      ('Protected after a hit', f"{z['protected_after_hit_s']} s", z['label']), ('Who is protected', z['who_is_protected'], z['who_is_protected_label']), ('Protection starts', z['protection_starts'] + '. Counted from the hit itself, two cars on a short track knock each other out on every lap.', z['protection_starts_label']), ('Set off by a car that is knocked out and still rolling', 'Yes' if z['knocked_out_car_sets_it_off'] else 'No', z['knocked_out_car_label']), ('Counts as a knockout in Battle', 'Yes' if z['counts_as_knockout_in_battle'] else 'No', z['counts_label']), ('Unlock', z['unlock'], 'your requirement')])
w('## Track layouts\n'); w('Read each shape from the start piece in the driving direction: S straight, L left curve, R right curve. The speed strip can replace any straight except the start piece. For The Kink, the old app does not show which straight is the start.\n')
table(['Layout', 'Shape', 'Curves', 'Straights + start', 'Size in m (approx.)', 'Goals', 'Label'], [(LN[t['id']], t['shape'] or '?', t.get('curves'), None if not t['shape'] else f"{t['straights_besides_start']} + 1", None if not t['shape'] else ' x '.join(map(str, t['size_m'])), len(t['goals']), f"`{t['label']}`") for t in tr['layouts']])
sh = json.load(open(os.path.join(R, 'data', 'shapes.json'), encoding='utf-8'))
w('## More shapes to build\n'); w('Not from the old app: shapes for the parts of both boxes together, shown in the game under Track, Shapes to build. ' + ' '.join(sh['notes'][1:]) + '\n')
table(['Shape', 'Road', 'Curves', 'Straights with start', 'Risers', 'Size in m', 'Label'], [(x['name'], x['shape'], x['curves'], x['straights'], x['risers'] or 'none', ' x '.join(map(str, x['size_m'])), '`' + sh['label'] + '`') for x in sh['shapes'] if not x['campaign']])
open(os.path.join(R, 'docs', 'SPEC.md'), 'w', encoding='utf-8', newline='\n').write('\n'.join(o))

o = []; w = o.append
w('# New characters, cars and weapons\n'); w('**Approved on 26 December 2026.** All original. Any name or idea can still change.\n'); w('## Rivals\n')
mm = {r: ', '.join(MODE[m['mode']] for m in camp['matches'] if m['rival'] == r) for r in RN}
table(['#', 'Name', 'Who they are', 'Look', 'Colour', 'Says', 'Bronze, Silver, Gold'], [(r['id'][6:], f"**{r['name']}**", r['who'], r['look'], r['colour'], r['line'], mm[r['id']]) for r in ch['rivals']])
w('## Cars\n'); w('The game has a picture for every model and shows it as soon as the car connects ([how](CARS.md)). You can type any name; these are only suggestions.\n')
LOOKS = {'car_truck': 'The camouflage truck', 'car_muscle': 'The grey muscle car', 'car_model_09': 'Black with orange stripes (model 9)', 'car_model_08': 'Royal blue (model 8)', 'car_model_10': 'Dark red, black and gold (model 10)'}
table(['Car', 'Suggested name', 'In the story'], [(LOOKS[c], f"**{x['suggested_name']}**", x['whose'][0].upper() + x['whose'][1:]) for c, x in ALL.items()])
for c in ch['weapons']:
    w(f"## Weapons and gadgets: {CN.get(c, 'any car you add later')}\n"); table(['Name', 'Kind', 'What it does'], [(f'**{n}**', k.replace('_', ' '), d) for k, (n, d) in ch['weapons'][c].items()])
w('## Upgrades\n'); table(['Name', 'What it does'], [(f"**{n.replace('%s', '(weapon)')}**", d) for n, d in ch['upgrades'].values()])
w('## What they say\n'); w('Written for this game, in `data/dialogue.json`.\n')
MOM = {'intro': 'Before the start', 'beaten': 'You win', 'wins': 'The rival wins'}; MORE = {'start': 'At the lights', 'passes_you': 'Passes you', 'you_pass': 'Is passed', 'hits_you': 'Knocks you out', 'gets_hit': 'Is knocked out', 'strip': 'Caught by the strip', 'close': 'At the end', 'again': 'After beating you', 'back': 'When you come back', 'lost': 'Loses a quick race', 'won': 'Wins a quick race'}
for r, v in talk['rivals'].items():
    w(f'### {RN[r]}\n'); table(['Moment', *T.values()], [(n, *v[k]) for k, n in MOM.items()]); w(' '.join(f"{n}: {' / '.join(v[k])}" + '  ' for k, n in MORE.items()) + '\n')
HM = {'start': 'At the lights', 'hit': 'Knocked out', 'knockout': 'Knocks somebody out', 'lead': 'Passes somebody', 'behind': 'Is passed', 'close': 'At the end', 'win': 'You win', 'lose': 'You lose'}
w(f"### {ch['hero']['name']}, only thinking\n"); w(' '.join(f"{n}: {' / '.join(talk['hero'][k])}" + '  ' for k, n in HM.items()) + '\n')
w('## Tracks and strip\n'); w(f"The speed strip is the **{ch['strip']['name']}**. The tiers are {', '.join(T.values())}.\n"); table(['Layout', 'New name'], LN.items())
open(os.path.join(R, 'docs', 'CHARACTERS.md'), 'w', encoding='utf-8', newline='\n').write('\n'.join(o))

st = D('story.json'); o = []; w = o.append
NAME = {**RN, 'hero': ch['hero']['name'], 'nobody': '', 'car': ''}
def scene(title, s):
    w(f'### {title}\n')
    for p in s['panels']:
        if 'says' in p: w(f"- **{NAME[p['who']]}:** {p['says']}" + (f"  \n  *{p['cap']}*" if 'cap' in p else ''))
        else: w(f"- *{p['cap']}*")
    w('')
w('# The story\n'); w('Written for this game, in `data/story.json`. **This page gives everything away.** Words in italics are what Dent thinks. Dent says nothing out loud until the last picture of the last match.\n')
w('The place is an old crash test lab. Vesper Crane did the countdowns there when she was eighteen, and said sorry before every one. In the fifteenth test Dent turned to see who was saying it. She cancelled the sixteenth, opened the belts, and bent the road into a loop.\n')
for c in st['chapters']:
    w(f"## Chapter {c['chapter']}: {c['title']}\n"); scene('Opening', c)
    for m in camp['matches']:
        if m['chapter'] == c['chapter']: s = next(x for x in st['scenes'] if x['match'] == m['match']); scene(f"{s['title']} ({RN[m['rival']]}, {list(T.values())[m['tier'] - 1]})", s)
w('## The cars\n')
w('Every car has its people. Ironhorn is Dent\'s own. Redback is in the story whether or not the real car is on the track. None of these scenes is needed for a star, a match or the ending.\n')
def opens(r):
    won = f"win against {RN[camp['matches'][r['after'] - 1]['rival']]} in {list(T.values())[camp['matches'][r['after'] - 1]['tier'] - 1].lower()}" if 'after' in r else ''
    if r['car'] == 'new': return 'the first real car that is none of these five connects' if r['place'] == 1 else 'a second one connects'
    n = ALL[r['car']]['suggested_name']
    return {'driven': f'finish a match in {n}' + (f', and {won}' if won else ''), 'here': f'the real {n} connects', 'nothing': f'{won}, or connect {n}'}[r.get('needs', 'driven')]
for r in st['rides']: scene(f"{r['title']} ({opens(r)})" if r['car'] == 'new' else f"{ALL[r['car']]['suggested_name']}{'' if r['title'] == ALL[r['car']]['suggested_name'] else ': ' + r['title']} ({opens(r)})", r)
w('## After all 81 stars\n'); scene(st['epilogue']['title'], st['epilogue'])
w('## Fifteen walls\n'); w('A mark for driving in a certain way. Label: my own idea, not from the old app. Marks give no coins, stars or experience.\n')
table(['#', 'Mark', 'How', 'What Dent remembers'], [(i + 1, f"**{x['name']}**", x['how'], x['page']) for i, x in enumerate(st['walls'])] + [(16, f"**{st['sixteen']['name']}**", st['sixteen']['how'], st['sixteen']['page'])])
w('## What you find out about each rival\n'); table(['Rival', *T.values()], [(r['name'], *r['file']) for r in ch['rivals']])
open(os.path.join(R, 'docs', 'STORY.md'), 'w', encoding='utf-8', newline='\n').write('\n'.join(o))
