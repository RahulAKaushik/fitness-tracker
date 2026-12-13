"""Rebuild the offline catalogue from the checked-in, public-domain snapshot.
No network access. Curated equivalences preserve original Steady Gym IDs.
"""
import hashlib
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
# Explicit UTF-8 and LF keep the output byte-identical on every platform. Python's
# defaults follow the OS (a legacy codepage and CRLF on Windows), which made the
# checked-in catalogue look modified after a rebuild even when nothing had changed.
upstream = json.loads((ROOT / 'catalog/upstream-exercises.json').read_text(encoding='utf-8'))
plan = json.loads((ROOT / 'app/src/main/assets/starter_plan.json').read_text(encoding='utf-8'))
starter = {e['id']: e for w in plan['workouts'] for e in w['exercises']}
videos = json.loads((ROOT / 'app/src/main/assets/video_guides.json').read_text(encoding='utf-8'))
matches = {
    'Leverage_Chest_Press': 'machine_chest_press',
    'Incline_Dumbbell_Press': 'incline_dumbbell_press',
    'Triceps_Pushdown_-_Rope_Attachment': 'rope_triceps_pushdown',
    'Cable_Rope_Overhead_Triceps_Extension': 'overhead_cable_triceps_extension',
    'Seated_Cable_Rows': 'seated_cable_row',
    'Straight-Arm_Pulldown': 'straight_arm_cable_pulldown',
    'Dumbbell_Bicep_Curl': 'dumbbell_biceps_curl',
    'Hammer_Curls': 'hammer_curl',
    'Leg_Press': 'leg_press',
    'Seated_Leg_Curl': 'seated_leg_curl',
    'Leg_Extensions': 'leg_extension',
    'Dumbbell_Shoulder_Press': 'seated_dumbbell_shoulder_press',
    'Side_Lateral_Raise': 'dumbbell_lateral_raise',
    'Dumbbell_Bench_Press': 'flat_dumbbell_bench_press',
    'Leverage_Incline_Chest_Press': 'incline_chest_press_machine',
    'Butterfly': 'pec_deck_fly',
    'Triceps_Pushdown': 'straight_bar_triceps_pushdown',
    'Seated_Triceps_Press': 'overhead_dumbbell_triceps_extension',
    'Reverse_Machine_Flyes': 'reverse_pec_deck',
    'Machine_Preacher_Curls': 'preacher_curl_machine',
    'Cross_Body_Hammer_Curl': 'cross_body_hammer_curl',
    'Standing_Calf_Raises': 'standing_calf_raise',
    'Leverage_Shoulder_Press': 'machine_shoulder_press',
}
aliases = {
    'machine_chest_press': ['Seated chest press machine', 'Machine bench press'],
    'incline_dumbbell_press': ['Incline dumbbell bench press', 'Incline DB press'],
    'rope_triceps_pushdown': ['Rope tricep pushdown', 'Rope tricep extension'],
    'overhead_cable_triceps_extension': ['Overhead rope triceps extension'],
    'lat_pulldown': ['Lat pull down', 'Lat pull-down'],
    'seated_cable_row': ['Seated cable rows', 'Seated low cable row'],
    'dumbbell_biceps_curl': ['Dumbbell bicep curl', 'Standing dumbbell curl', 'DB biceps curl'],
    'hammer_curl': ['Hammer curls', 'Dumbbell hammer curl'],
    'pec_deck_fly': ['Pec deck', 'Pec dec', 'Machine chest fly', 'Pectoral fly machine'],
    'straight_bar_triceps_pushdown': ['Straight bar tricep extension', 'Cable triceps pushdown'],
    'seated_dumbbell_shoulder_press': ['Seated dumbbell press', 'Seated DB shoulder press'],
    'flat_dumbbell_bench_press': ['Dumbbell bench press', 'Flat DB press'],
    'preacher_curl_machine': ['Machine preacher curl', 'Machine preacher curls'],
    'reverse_pec_deck': ['Reverse pec deck fly', 'Machine rear delt fly', 'Rear delt machine fly'],
    'dumbbell_lateral_raise': ['Dumbbell side raise', 'DB lateral raise'],
    'dumbbell_romanian_deadlift': ['Dumbbell RDL', 'DB Romanian deadlift'],
    'cable_lateral_raise': ['Single arm cable lateral raise'],
    'cross_body_hammer_curl': ['Cross body hammer curls', 'Crossbody hammer curl'],
    'machine_shoulder_press': ['Seated shoulder press machine'],
}
extra = {
    'lat_pulldown': ('Cable', ['lats']),
    'cable_chest_fly': ('Cable', ['chest']),
    'chest_supported_row': ('Unspecified', ['middle back']),
    'neutral_grip_lat_pulldown': ('Cable', ['lats']),
    'dumbbell_romanian_deadlift': ('Dumbbell', ['hamstrings']),
    'hack_squat_or_leg_press': ('Machine', ['quadriceps']),
    'cable_lateral_raise': ('Cable', ['shoulders']),
}
common_aliases = {
    'Barbell_Bench_Press_-_Medium_Grip': ['Barbell bench press', 'Flat barbell bench press', 'Bench press'],
    'Barbell_Deadlift': ['Conventional deadlift', 'Conventional barbell deadlift'],
    'Barbell_Squat': ['Barbell back squat', 'Back squat'],
    'Front_Barbell_Squat': ['Barbell front squat', 'Front squat'],
    'Romanian_Deadlift': ['Barbell Romanian deadlift', 'Barbell RDL', 'RDL'],
    'Pullups': ['Pull-up', 'Pull up', 'Pull ups'],
    'Chin-Up': ['Chin up', 'Chin ups'],
    'Pushups': ['Push-up', 'Push ups', 'Press-up', 'Press ups'],
    'Dips_-_Triceps_Version': ['Triceps dips', 'Parallel bar triceps dips'],
    'Dips_-_Chest_Version': ['Chest dips'],
    'Face_Pull': ['Cable face pull', 'Rope face pull'],
    'Bent_Over_Barbell_Row': ['Barbell bent over row', 'Bent-over row'],
    'One-Arm_Dumbbell_Row': ['Single arm dumbbell row', 'One arm DB row'],
    'Hack_Squat': ['Machine hack squat'],
    'Stomach_Vacuum': ['Abdominal vacuum'],
}
rows = []
for e in upstream:
    stable = matches.get(e['id'])
    slug = re.sub('[^a-z0-9]+', '_', e['id'].lower()).strip('_')
    eid = stable or ('db_' + slug[:75] + '_' + hashlib.sha256(e['id'].encode()).hexdigest()[:8])
    original = starter.get(eid)
    equip = e.get('equipment') or 'Unspecified'
    equip = 'Bodyweight' if equip == 'body only' else equip.title()
    rows.append(dict(id=eid, name=original['name'] if original else e['name'],
        aliases=sorted(set(aliases.get(eid, []) + common_aliases.get(e['id'], []) + ([e['name']] if original else []))),
        equipment=equip, muscles=e['primaryMuscles'], category=e['category'],
        instructions='\n\n'.join(f'{i+1}. {s}' for i,s in enumerate(e['instructions'])),
        video_url=videos.get(eid,''), source='Free Exercise DB', upstream_id=e['id']))
present = {e['id'] for e in rows}
for eid,e in starter.items():
    if eid not in present:
        equipment,muscles=extra.get(eid, ('Unspecified', []))
        rows.append(dict(id=eid,name=e['name'],aliases=aliases.get(eid,[]),equipment=equipment,
            muscles=muscles,category='strength',instructions=e['technique_cues'],video_url=videos.get(eid,''),source='Starter plan'))
assert len({r['id'] for r in rows}) == len(rows)
assert set(matches) <= {e['id'] for e in upstream}
assert all(len(r['id']) <= 100 for r in rows)
target=ROOT / 'app/src/main/assets/exercise_catalog.json'
with open(target, 'w', encoding='utf-8', newline='\n') as out:
    out.write(json.dumps(sorted(rows,key=lambda e:e['name'].lower()),ensure_ascii=False,indent=2)+'\n')
print(f'{len(rows)} catalogue entries; {len(matches)} original-plan identities reused.')
